package com.example

import android.app.Application
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.ProcessLifecycleOwner
import com.example.sip.SipManager

/**
 * Application entry point wiring process-wide lifecycle observation so Bangla Call SIP
 * registration refreshes cleanly whenever the app resumes from background or device Doze.
 */
class CLrosSipApplication : Application() {

    override fun onCreate() {
        super.onCreate()
        ProcessLifecycleOwner.get().lifecycle.addObserver(
            object : DefaultLifecycleObserver {
                override fun onStart(owner: LifecycleOwner) {
                    SipManager.getInstance(applicationContext).refreshRegistrationIfLoggedIn()
                }
            }
        )
    }
}
