package com.example.sip

import com.example.security.SecureLogger
import org.linphone.core.Core
import org.linphone.mediastream.Factory as MediastreamerFactory
import java.io.File

/**
 * Registers the bundled native G.729A/B (`libmsbcg729.so`) Mediastreamer2 plugin directly into
 * Linphone Core's [MediastreamerFactory] via JNI.
 *
 * Why this bridge is required on Android:
 * In `linphone-sdk-android` 5.5.x, `ms_factory_init_plugins()` queries the hardcoded static array
 * `org.linphone.core.BuildConfig.PLUGINS_ARRAY` (`["libmsaaudio.so", "libmswebrtc.so"]`). When
 * that list is non-empty, Mediastreamer2 loads only those two libraries and returns immediately
 * without scanning `nativeLibraryDir`, so extra plugins like `libmsbcg729.so` are never loaded
 * by `Factory.setMspluginsDir()` or `Core.reloadMsPlugins()` alone.
 *
 * Loading `libmsbcg729.so`, registering its encoder/decoder filters into `MSFactory`, and calling
 * `Core.reloadMsPlugins(null)` triggers `linphone_core_setup_codecs()`, which discovers `G729`
 * via `ms_factory_codec_supported(f, "G729")` and exposes payload type 18 (`G729/8000`) in
 * `Core.audioPayloadTypes`.
 */
object Bcg729PluginBridge {
    private const val TAG = "Bcg729Bridge"

    @Volatile
    private var libraryLoaded = false

    @JvmStatic
    private external fun nativeRegisterIntoFactory(msFactory: MediastreamerFactory): Boolean

    fun ensureG729Registered(core: Core, nativeLibDir: String?): Boolean {
        val alreadyPresent = runCatching {
            core.audioPayloadTypes.any { it.mimeType.equals("G729", ignoreCase = true) }
        }.getOrDefault(false)
        if (alreadyPresent) return true

        if (!ensureLibraryLoaded(nativeLibDir)) {
            SecureLogger.w(TAG, "Failed to load native library libmsbcg729.so")
            return false
        }

        val msFactory = runCatching { core.mediastreamerFactory }.getOrNull()
        if (msFactory == null) {
            SecureLogger.w(TAG, "Linphone Core mediastreamerFactory was null")
            return false
        }

        val registered = runCatching { nativeRegisterIntoFactory(msFactory) }
            .onFailure { err ->
                SecureLogger.w(TAG, "nativeRegisterIntoFactory failed: ${err.message}")
            }
            .getOrDefault(false)
        if (!registered) {
            SecureLogger.w(TAG, "MSFactory did not confirm G729 codec support after registration")
            return false
        }

        // Rebuild Core's audio payload types list from MSFactory now that G729 filters are registered.
        runCatching { core.reloadMsPlugins(null) }
            .onFailure { err ->
                SecureLogger.w(TAG, "Core.reloadMsPlugins(null) failed: ${err.message}")
            }

        return runCatching {
            core.audioPayloadTypes.any { it.mimeType.equals("G729", ignoreCase = true) }
        }.getOrDefault(false)
    }

    private fun ensureLibraryLoaded(nativeLibDir: String?): Boolean {
        if (libraryLoaded) return true
        return synchronized(this) {
            if (libraryLoaded) return@synchronized true
            val loadedByName = runCatching {
                System.loadLibrary("msbcg729")
                true
            }.getOrDefault(false)
            if (loadedByName) {
                libraryLoaded = true
                return@synchronized true
            }
            if (!nativeLibDir.isNullOrBlank()) {
                val explicitFile = File(nativeLibDir, "libmsbcg729.so")
                if (explicitFile.exists()) {
                    val loadedByPath = runCatching {
                        System.load(explicitFile.absolutePath)
                        true
                    }.getOrDefault(false)
                    if (loadedByPath) {
                        libraryLoaded = true
                        return@synchronized true
                    }
                }
            }
            false
        }
    }
}
