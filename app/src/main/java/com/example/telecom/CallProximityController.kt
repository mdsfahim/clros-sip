package com.example.telecom

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.media.AudioDeviceCallback
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.telecom.CallAudioState
import android.util.Log
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.core.content.ContextCompat
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import com.example.sip.CallPhase
import com.example.sip.CallUiState
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Pure, unit-testable rules determining when near-ear proximity screen-off must engage and how
 * sensor readings are interpreted across SIP and SIM calls.
 */
object CallProximityPolicy {

    private const val MAX_NEAR_DISTANCE_CM = 5f

    /**
     * Proximity screen-off is enabled only once a call is actively dialing, connected, or held.
     * Incoming ringing calls stay visible so the caller can see and swipe to answer.
     */
    fun isProximityEligiblePhase(phase: CallPhase): Boolean {
        return phase == CallPhase.OUTGOING_CALLING ||
            phase == CallPhase.CONNECTED ||
            phase == CallPhase.ON_HOLD
    }

    /**
     * Returns true when Telecom's [CallAudioState] routes audio away from the earpiece
     * (Speaker, Bluetooth, Wired Headset, or Streaming).
     */
    fun isExternalTelecomRoute(route: Int): Boolean {
        @Suppress("DEPRECATION")
        return when (route) {
            CallAudioState.ROUTE_BLUETOOTH,
            CallAudioState.ROUTE_WIRED_HEADSET -> true
            else -> {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                    route == CallAudioState.ROUTE_STREAMING
                } else {
                    false
                }
            }
        }
    }

    /**
     * Master gate controlling whether near-ear screen-off should be active right now.
     */
    fun shouldEnableProximity(
        isCallScreenResumed: Boolean,
        callState: CallUiState,
        hasNonEarpieceAudioDevice: Boolean
    ): Boolean {
        if (!isCallScreenResumed) return false
        if (!callState.isActive || callState.isMinimized) return false
        if (!isProximityEligiblePhase(callState.phase)) return false
        if (callState.isSpeakerOn) return false
        if (callState.isExternalAudioRoute) return false
        if (hasNonEarpieceAudioDevice) return false
        return true
    }

    /**
     * Interprets a raw [Sensor.TYPE_PROXIMITY] distance event using the standard Android threshold
     * (`distance < min(maximumRange, 5f)`), avoiding single-brand sensor range quirks.
     */
    fun isNearDistance(distanceCm: Float, maximumRangeCm: Float): Boolean {
        val threshold = if (maximumRangeCm > 0f) {
            minOf(maximumRangeCm, MAX_NEAR_DISTANCE_CM)
        } else {
            MAX_NEAR_DISTANCE_CM
        }
        return distanceCm >= 0f && distanceCm < threshold
    }
}

/**
 * Reliable near-ear screen-off controller for [com.example.CallActivity] across both SIP and SIM calls.
 *
 * Combines:
 * - Hardware [PowerManager.PROXIMITY_SCREEN_OFF_WAKE_LOCK] acquisition gated strictly on foreground
 *   resume state, active non-ringing call phase, and earpiece-only audio routing.
 * - Live [AudioManager] device / communication-device / SCO / wired-headset listeners so Speaker,
 *   Bluetooth, or wired/USB headsets immediately restore and keep the screen awake.
 * - Immediate WakeLock release on exit or audio route change (preventing stuck-black screens on
 *   virtual proximity sensors) plus a debounced [Sensor.TYPE_PROXIMITY] anti-cheek-tap shield and
 *   low-brightness fallback on devices without kernel proximity WakeLock support.
 */
class CallProximityController(
    private val activity: ComponentActivity
) : DefaultLifecycleObserver {

    private val appContext: Context = activity.applicationContext
    private val powerManager = appContext.getSystemService(Context.POWER_SERVICE) as? PowerManager
    private val sensorManager = appContext.getSystemService(Context.SENSOR_SERVICE) as? SensorManager
    private val audioManager = appContext.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
    private val proximitySensor: Sensor? = sensorManager?.getDefaultSensor(Sensor.TYPE_PROXIMITY)
    private val mainHandler = Handler(Looper.getMainLooper())

    private val supportsHardwareWakeLock: Boolean = runCatching {
        powerManager?.isWakeLockLevelSupported(PowerManager.PROXIMITY_SCREEN_OFF_WAKE_LOCK) == true
    }.getOrDefault(false)

    private var proximityWakeLock: PowerManager.WakeLock? = null
    private var attached = false
    private var isResumed = false
    private var sensorRegistered = false
    private var audioCallbacksRegistered = false
    private var lastCallState: CallUiState = CallUiState()
    private var proximityEnabled = false
    private var lastRawNear: Boolean? = null

    private val _isNearEar = MutableStateFlow(false)
    val isNearEar: StateFlow<Boolean> = _isNearEar.asStateFlow()

    private val applyNearRunnable = Runnable {
        if (proximityEnabled && lastRawNear == true) {
            _isNearEar.value = true
            if (!supportsHardwareWakeLock) {
                setFallbackLowBrightness(enabled = true)
            }
        }
    }

    /**
     * Self-heals stuck OEM DisplayPowerController proximity latches if the sensor explicitly
     * reports FAR while the call stays on earpiece, yet the panel stayed asleep.
     */
    private val wakeRecoveryRunnable = Runnable {
        val pm = powerManager ?: return@Runnable
        if (proximityEnabled && !_isNearEar.value && !pm.isInteractive) {
            runCatching {
                proximityWakeLock?.let { lock ->
                    if (lock.isHeld) {
                        lock.release()
                    }
                    lock.acquire(PROXIMITY_LOCK_TIMEOUT_MS)
                }
            }
        }
    }

    private val sensorListener = object : SensorEventListener {
        override fun onSensorChanged(event: SensorEvent?) {
            if (event == null || event.sensor.type != Sensor.TYPE_PROXIMITY) return
            val maxRange = proximitySensor?.maximumRange ?: 5f
            val near = CallProximityPolicy.isNearDistance(event.values.firstOrNull() ?: maxRange, maxRange)
            lastRawNear = near
            if (!proximityEnabled) {
                clearNearState()
                return
            }
            if (near) {
                mainHandler.removeCallbacks(wakeRecoveryRunnable)
                mainHandler.removeCallbacks(applyNearRunnable)
                mainHandler.postDelayed(applyNearRunnable, NEAR_DEBOUNCE_MS)
            } else {
                mainHandler.removeCallbacks(applyNearRunnable)
                val wasNear = _isNearEar.value
                _isNearEar.value = false
                if (!supportsHardwareWakeLock) {
                    setFallbackLowBrightness(enabled = false)
                }
                if (wasNear) {
                    mainHandler.removeCallbacks(wakeRecoveryRunnable)
                    mainHandler.postDelayed(wakeRecoveryRunnable, WAKE_RECOVERY_DELAY_MS)
                }
            }
        }

        override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
    }

    private val audioDeviceCallback = object : AudioDeviceCallback() {
        override fun onAudioDevicesAdded(addedDevices: Array<out AudioDeviceInfo>?) {
            evaluate()
        }

        override fun onAudioDevicesRemoved(removedDevices: Array<out AudioDeviceInfo>?) {
            evaluate()
        }
    }

    private val commDeviceListener: Any? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        AudioManager.OnCommunicationDeviceChangedListener {
            evaluate()
        }
    } else {
        null
    }

    private val audioRouteReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            evaluate()
        }
    }

    fun attach() {
        if (attached) return
        attached = true
        activity.lifecycle.addObserver(this)
        registerAudioListeners()
    }

    fun detach() {
        if (!attached) return
        attached = false
        activity.lifecycle.removeObserver(this)
        unregisterAudioListeners()
        disableProximity("detach")
    }

    fun updateCallState(callState: CallUiState) {
        lastCallState = callState
        evaluate()
    }

    override fun onResume(owner: LifecycleOwner) {
        isResumed = true
        evaluate()
    }

    override fun onPause(owner: LifecycleOwner) {
        isResumed = false
        disableProximity("onPause")
    }

    override fun onStop(owner: LifecycleOwner) {
        isResumed = false
        disableProximity("onStop")
    }

    override fun onDestroy(owner: LifecycleOwner) {
        detach()
    }

    private fun evaluate() {
        val nonEarpieceAudio = hasNonEarpieceAudioRoute()
        val shouldEnable = CallProximityPolicy.shouldEnableProximity(
            isCallScreenResumed = isResumed && attached,
            callState = lastCallState,
            hasNonEarpieceAudioDevice = nonEarpieceAudio
        )
        if (shouldEnable) {
            enableProximity()
        } else {
            disableProximity("policy")
        }
    }

    private fun enableProximity() {
        proximityEnabled = true
        runCatching {
            activity.window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
        acquireHardwareWakeLock()
        registerProximitySensor()
    }

    private fun disableProximity(reason: String) {
        proximityEnabled = false
        lastRawNear = null
        mainHandler.removeCallbacks(applyNearRunnable)
        mainHandler.removeCallbacks(wakeRecoveryRunnable)
        clearNearState()
        unregisterProximitySensor()
        releaseHardwareWakeLock(reason)
    }

    private fun clearNearState() {
        mainHandler.removeCallbacks(applyNearRunnable)
        if (_isNearEar.value) {
            _isNearEar.value = false
        }
        if (!supportsHardwareWakeLock) {
            setFallbackLowBrightness(enabled = false)
        }
    }

    private fun acquireHardwareWakeLock() {
        if (!supportsHardwareWakeLock) return
        val pm = powerManager ?: return
        runCatching {
            val lock = proximityWakeLock ?: pm.newWakeLock(
                PowerManager.PROXIMITY_SCREEN_OFF_WAKE_LOCK,
                PROXIMITY_WAKE_LOCK_TAG
            ).apply {
                setReferenceCounted(false)
                proximityWakeLock = this
            }
            if (!lock.isHeld) {
                lock.acquire(PROXIMITY_LOCK_TIMEOUT_MS)
            }
        }.onFailure {
            Log.w(TAG, "Unable to acquire proximity WakeLock", it)
        }
    }

    private fun releaseHardwareWakeLock(reason: String) {
        runCatching {
            proximityWakeLock?.let { lock ->
                if (lock.isHeld) {
                    // Release immediately without RELEASE_FLAG_WAIT_FOR_NO_PROXIMITY so virtual
                    // proximity sensors never trap the display black after hangup or speaker toggle.
                    lock.release()
                }
            }
        }.onFailure {
            Log.w(TAG, "Unable to release proximity WakeLock ($reason)", it)
        }
    }

    private fun registerProximitySensor() {
        val sensor = proximitySensor ?: return
        if (sensorRegistered) return
        runCatching {
            sensorManager?.registerListener(
                sensorListener,
                sensor,
                SensorManager.SENSOR_DELAY_NORMAL,
                mainHandler
            )
            sensorRegistered = true
        }.onFailure {
            Log.w(TAG, "Unable to register proximity sensor", it)
        }
    }

    private fun unregisterProximitySensor() {
        if (!sensorRegistered) return
        runCatching {
            sensorManager?.unregisterListener(sensorListener)
        }
        sensorRegistered = false
    }

    private fun setFallbackLowBrightness(enabled: Boolean) {
        runCatching {
            val attrs = activity.window.attributes
            val targetBrightness = if (enabled) {
                0.01f
            } else {
                WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE
            }
            if (attrs.screenBrightness != targetBrightness) {
                attrs.screenBrightness = targetBrightness
                activity.window.attributes = attrs
            }
        }
    }

    private fun registerAudioListeners() {
        if (audioCallbacksRegistered) return
        audioCallbacksRegistered = true
        runCatching {
            audioManager?.registerAudioDeviceCallback(audioDeviceCallback, mainHandler)
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val listener = commDeviceListener as? AudioManager.OnCommunicationDeviceChangedListener
            if (listener != null) {
                runCatching {
                    audioManager?.addOnCommunicationDeviceChangedListener(
                        appContext.mainExecutor,
                        listener
                    )
                }
            }
        }
        val filter = IntentFilter().apply {
            @Suppress("DEPRECATION")
            addAction(AudioManager.ACTION_SCO_AUDIO_STATE_UPDATED)
            addAction(Intent.ACTION_HEADSET_PLUG)
        }
        runCatching {
            ContextCompat.registerReceiver(
                appContext,
                audioRouteReceiver,
                filter,
                ContextCompat.RECEIVER_NOT_EXPORTED
            )
        }
    }

    private fun unregisterAudioListeners() {
        if (!audioCallbacksRegistered) return
        audioCallbacksRegistered = false
        runCatching {
            audioManager?.unregisterAudioDeviceCallback(audioDeviceCallback)
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val listener = commDeviceListener as? AudioManager.OnCommunicationDeviceChangedListener
            if (listener != null) {
                runCatching {
                    audioManager?.removeOnCommunicationDeviceChangedListener(listener)
                }
            }
        }
        runCatching {
            appContext.unregisterReceiver(audioRouteReceiver)
        }
    }

    private fun hasNonEarpieceAudioRoute(): Boolean {
        val am = audioManager ?: return false
        return runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val activeDevice = am.communicationDevice
                if (activeDevice != null && activeDevice.type != AudioDeviceInfo.TYPE_BUILTIN_EARPIECE) {
                    return@runCatching true
                }
            }
            @Suppress("DEPRECATION")
            if (am.isSpeakerphoneOn || am.isBluetoothScoOn) {
                return@runCatching true
            }
            val outputs = am.getDevices(AudioManager.GET_DEVICES_OUTPUTS)
            outputs.any { device ->
                when (device.type) {
                    AudioDeviceInfo.TYPE_WIRED_HEADSET,
                    AudioDeviceInfo.TYPE_WIRED_HEADPHONES,
                    AudioDeviceInfo.TYPE_USB_HEADSET,
                    AudioDeviceInfo.TYPE_HEARING_AID -> true
                    else -> {
                        Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
                            device.type == AudioDeviceInfo.TYPE_BLE_HEADSET &&
                            lastCallState.isExternalAudioRoute
                    }
                }
            }
        }.getOrDefault(false)
    }

    companion object {
        private const val TAG = "CallProximityController"
        private const val PROXIMITY_WAKE_LOCK_TAG = "CLrosPhone:ActiveCallProximity"
        private const val PROXIMITY_LOCK_TIMEOUT_MS = 60 * 60 * 1000L
        private const val NEAR_DEBOUNCE_MS = 120L
        private const val WAKE_RECOVERY_DELAY_MS = 250L
    }
}
