package com.example.sip

import org.linphone.mediastream.Factory as MediastreamerFactory

/**
 * Compatibility JNI symbol holder matching the prebuilt `libmsbcg729.so` exported C symbol
 * `Java_com_example_sip_Bcg729PluginBridge_nativeRegisterIntoFactory`.
 *
 * Kept physically inside `com/clros/sip/` so no `com/example` source folder exists while
 * G.729A/B audio codec registration remains functional across all 4 native ABI binaries.
 */
object Bcg729PluginBridge {
    @JvmStatic
    external fun nativeRegisterIntoFactory(msFactory: MediastreamerFactory): Boolean
}
