<div align="center">

<img src="app/src/main/res/mipmap-xxxhdpi/ic_launcher.png" alt="CLros Phone Logo" width="96" height="96">

<h1>CLros Phone</h1>

<p><strong>Unified Android Phone Dialer &amp; Multi-Account SIP Softphone</strong></p>

<p>
  <a href="#download--verification">Download</a> &nbsp;&bull;&nbsp;
  <a href="#capabilities">Capabilities</a> &nbsp;&bull;&nbsp;
  <a href="#audio-codecs--sip-guides">Codecs &amp; SIP</a> &nbsp;&bull;&nbsp;
  <a href="#architecture--tech-stack">Tech Stack</a> &nbsp;&bull;&nbsp;
  <a href="#maintainer--support">Support</a>
</p>

[![Latest Release](https://img.shields.io/github/v/release/mdsfahim/clros-sip?style=flat&color=25C16F&labelColor=0F172A&logo=github&label=release&cacheSeconds=3600)](https://github.com/mdsfahim/clros-sip/releases/latest)
[![Total Downloads](https://img.shields.io/github/downloads/mdsfahim/clros-sip/total?style=flat&color=25C16F&labelColor=0F172A&logo=android&label=downloads&cacheSeconds=3600)](https://github.com/mdsfahim/clros-sip/releases)
[![GitHub Stars](https://img.shields.io/github/stars/mdsfahim/clros-sip?style=flat&color=0EA5E9&labelColor=0F172A&label=stars&cacheSeconds=3600)](https://github.com/mdsfahim/clros-sip/stargazers)
[![Open Issues](https://img.shields.io/github/issues/mdsfahim/clros-sip?style=flat&color=F59E0B&labelColor=0F172A&label=issues&cacheSeconds=3600)](https://github.com/mdsfahim/clros-sip/issues)
[![GPL-3.0 License](https://img.shields.io/badge/license-GPL--3.0-25C16F?style=flat&labelColor=0F172A)](LICENSE)

<p>
  <img src="https://img.shields.io/badge/Android-10%20%E2%80%93%2017%20(API%2029%2B)-0F172A?style=flat&logo=android&logoColor=25C16F" alt="Android 10 to 17">
  <img src="https://img.shields.io/badge/Kotlin-2.x-0F172A?style=flat&logo=kotlin&logoColor=7F52FF" alt="Kotlin">
  <img src="https://img.shields.io/badge/Jetpack%20Compose-Material%203-0F172A?style=flat&logo=jetpackcompose&logoColor=4285F4" alt="Jetpack Compose">
  <img src="https://img.shields.io/badge/SIP%20Engine-Linphone%205.5%20%2B%20bcg729-0F172A?style=flat&logoColor=white" alt="Linphone SDK and G.729">
  <img src="https://img.shields.io/badge/16%20KB%20Page%20Size-Verified-25C16F?style=flat&labelColor=0F172A" alt="16 KB Page Size Verified">
</p>

</div>

---

**CLros Phone** (`mdsfahim.app.clrosphone`) brings everyday SIM calling and multi-account SIP VoIP together inside a single Material 3 Android dialer. Powered by **Linphone SDK 5.5** with a bundled native **G.729 (`bcg729`)** audio plugin, it works seamlessly either as your **Default Phone Dialer + SIP** or in **Only SIP** mode — keeping all call history, recordings, and encrypted SIP credentials strictly on your device.

> [!NOTE]
> **Privacy by Design:** SIP passwords, account profiles, and session data stay local and are encrypted at rest with Android Keystore (AES-256 via `EncryptedSharedPreferences`). There are no ads, analytics trackers, or third-party cloud relays.

---

## Download & Verification

<div align="left">
  <a href="https://github.com/mdsfahim/clros-sip/releases/latest">
    <img src="https://img.shields.io/badge/GET_LATEST_RELEASE-CLros_Phone-25C16F?style=for-the-badge&labelColor=0F172A&logo=android&logoColor=25C16F" alt="Download Latest CLros Phone APK">
  </a>
  &nbsp;
  <a href="CHANGELOG.md">
    <img src="https://img.shields.io/badge/VIEW_CHANGELOG-What's_New-0F172A?style=for-the-badge&logo=keepachangelog&logoColor=25C16F" alt="View Changelog">
  </a>
</div>

<br>

- **Package ID:** `mdsfahim.app.clrosphone`
- **Minimum Requirements:** Android 10+ (`minSdk 29`, `targetSdk 36`, tested for Android 10–17 on Snapdragon & MediaTek devices)
- **All Builds & Checksums:** [GitHub Releases](https://github.com/mdsfahim/clros-sip/releases) · Latest Downloads: [![Latest downloads](https://img.shields.io/github/downloads/mdsfahim/clros-sip/latest/total?style=flat&color=25C16F&labelColor=0F172A&label=&cacheSeconds=3600)](https://github.com/mdsfahim/clros-sip/releases/latest)

### Choose the Right APK

Every release is automatically built, 16 KB zip-aligned, signed, and checksummed by GitHub Actions:

| Release Asset | Architecture | Recommended For | Integrity File |
| :--- | :--- | :--- | :--- |
| `CLros-Phone-v*-arm64-v8a-release.apk` | **64-bit ARM** | **Primary** — Modern Snapdragon & MediaTek phones (16 KB ELF aligned) | `SHA256-*.sha256` |
| `CLros-Phone-v*-armeabi-v7a-release.apk` | **32-bit ARM** | Older 32-bit Android devices | `SHA256-*.sha256` |
| `CLros-Phone-v*-universal-release.apk` | **Universal** | Combined fallback when unsure of device ABI | `SHA256-*.sha256` |

> [!TIP]
> When sideloading for the first time, allow **Install unknown apps** for your browser or file manager. Always download APKs directly from the [official Releases page](https://github.com/mdsfahim/clros-sip/releases).

<details>
<summary><strong>Verify APK integrity with SHA-256</strong></summary>

<br>

Download both the `.apk` and its matching `SHA256-*.sha256` file from the release assets, then verify:

```bash
# Linux / macOS / Termux (Android)
sha256sum -c SHA256-CLros-Phone-v1.1.6.3-arm64-v8a-release.apk.sha256
```

```powershell
# Windows (PowerShell)
Get-FileHash .\CLros-Phone-v1.1.6.3-arm64-v8a-release.apk -Algorithm SHA256
```

Compare the output hash against the checksum published in the GitHub Release notes.

</details>

---

## Capabilities

<table>
  <tr>
    <td width="50%" valign="top">
      <h3>📱 Dual-Mode Dialer &amp; Multi-SIP</h3>
      <ul>
        <li>Switch effortlessly between <strong>Default Phone Dialer + SIP</strong> and <strong>Only SIP</strong> calling modes.</li>
        <li>Manage up to <strong>5 simultaneous SIP accounts</strong> over <code>UDP</code>, <code>TCP</code>, or <code>TLS</code> with drag-to-reorder default priority.</li>
        <li>Native Android <strong>Telecom</strong> integration (<code>InCallService</code> + self-managed <code>ConnectionService</code>) for smooth Bluetooth, speaker, hold, mute, and DTMF handling.</li>
      </ul>
    </td>
    <td width="50%" valign="top">
      <h3>🎙️ Studio Audio &amp; Native G.729</h3>
      <ul>
        <li>Bundled native <strong>G.729 (<code>bcg729</code>)</strong> Mediastreamer2 plugin across all ABIs for ultra-low-bandwidth (~8 kbps) VoIP calls.</li>
        <li>Full <strong>Audio Codec Manager</strong> to toggle and prioritize <code>Opus</code>, <code>G.729</code>, <code>G.722</code>, <code>PCMU</code>, <code>PCMA</code>, <code>GSM</code>, <code>Speex</code>, and more.</li>
        <li>Hardware-assisted echo cancellation and clean audio routing across earpiece, speakerphone, and Bluetooth headsets.</li>
      </ul>
    </td>
  </tr>
  <tr>
    <td width="50%" valign="top">
      <h3>🔎 Smart Calling &amp; Carrier Insights</h3>
      <ul>
        <li>Fast <strong>T9 dialpad search</strong> across contacts and history with one-time smart clipboard number paste.</li>
        <li>Automatic <strong>Bangladesh (<code>01</code> / <code>096</code>) &amp; international carrier badges</strong> for instant caller identification.</li>
        <li>Built-in <strong>SIP balance check</strong> and <strong>CDR call log import</strong> for supported VoIP providers.</li>
      </ul>
    </td>
    <td width="50%" valign="top">
      <h3>🛡️ Recording, Privacy &amp; Customization</h3>
      <ul>
        <li><strong>Native SIP Call Recording</strong> with an in-app audio player and automatic SIM call recording unlock on rooted/custom-ROM devices granting system voice-line access.</li>
        <li><strong>Floating dark call overlay</strong>, detailed usage statistics, and date-grouped call history with quick filters.</li>
        <li>Custom <strong>Material 3 themes</strong> (Light, Dark, AMOLED, dynamic accents) and optional <strong>privacy screen lock</strong>.</li>
      </ul>
    </td>
  </tr>
</table>

---

## Audio Codecs & SIP Guides

<details>
<summary><strong>Supported Audio Codecs &amp; Native G.729 Configuration</strong></summary>

<br>

CLros Phone ships with Belledonne's open-source **`bcg729`** plugin (`libmsbcg729.so`, 16 KB ELF aligned) loaded automatically by Linphone Core alongside standard wideband and narrowband codecs:

| Codec | Clock Rate | Typical Bitrate | Best Used For |
| :--- | :--- | :--- | :--- |
| **Opus** | 48 kHz | Adaptive (6–64 kbps) | Modern HD voice over Wi-Fi and 4G/5G |
| **G.729** | 8 kHz | ~8 kbps | **Low-bandwidth mobile data & VoIP carriers** |
| **G.722** | 16 kHz | 64 kbps | Wideband HD PBX / office VoIP |
| **PCMU / PCMA** | 8 kHz | 64 kbps | Maximum PSTN & legacy gateway compatibility |
| **GSM / Speex** | 8–32 kHz | 8–24 kbps | Lightweight fallback on older SIP servers |
| **L16 / BV16** | 8–44.1 kHz | Variable | Specialized SIP endpoints (visible after SIP engine init) |

**How to customize priority:**
1. Open **CLros Phone** → **Settings** → **Calling Accounts** → **Audio Codecs**.
2. Toggle individual codecs on or off and reorder them so your preferred codec (for example, `G.729` on cellular or `Opus` on Wi-Fi) is negotiated first.
3. Changes apply immediately to your active Linphone `Core` configuration and persist across restarts.

</details>

<details>
<summary><strong>Adding &amp; Tuning SIP Accounts (UDP / TCP / TLS)</strong></summary>

<br>

1. Go to **Settings** → **Calling Accounts** → **Add Account**.
2. Enter your **SIP Username**, **Password**, **Domain / Server**, and optional custom **Port** (default `5060` for UDP/TCP or `5061` for TLS).
3. Choose the **Transport** supported by your provider:
   - **UDP** — Lowest latency; standard default for most SIP trunks.
   - **TCP** — Better reliability on strict mobile networks or CGNAT where UDP bindings drop quickly.
   - **TLS** — Encrypted SIP signaling for providers supporting SIPS.
4. Drag account cards in **Calling Accounts** to set your preferred default outbound SIP line (up to 5 accounts supported simultaneously).

> [!TIP]
> If calls drop or lose registration in the background, disable aggressive battery optimization for **CLros Phone** in Android's **App Info → Battery** settings so SIP keep-alive packets stay active.

</details>

<details>
<summary><strong>SIP Account Balance &amp; CDR Call Log Import</strong></summary>

<br>

CLros Phone includes built-in support for checking account balance and importing remote call detail records (CDRs) on supported VoIP providers:

- Balance refreshes cleanly from your active SIP header without leaving the dialer.
- Open **Call Log Importer** in Settings to fetch and merge historical SIP records into your local history.
- If your SIP provider uses a different billing portal, regular SIP calling still works without balance sync.

</details>

---

## Architecture & Tech Stack

| Layer | Implementation |
| :--- | :--- |
| **Language** | Kotlin 2.x with Coroutines & `StateFlow` |
| **UI & Theming** | Jetpack Compose + Material 3 (Edge-to-Edge, adaptive layouts, SplashScreen API) — layout &amp; theme inspired by the **OPPO ColorOS Phone** dialer |
| **SIP & Media Engine** | Linphone SDK `5.5.42` (`org.linphone.no-video`) + native `bcg729` (`libmsbcg729.so`) |
| **Android Calling** | Android Telecom (`InCallService` + self-managed `ConnectionService`) |
| **Local Storage & Security** | Room `2.7` (KSP) + `EncryptedSharedPreferences` (Android Keystore AES-256) |
| **CI / Release Pipeline** | GitHub Actions — automated multi-ABI APKs, 16 KB ELF alignment checks & SHA-256 checksums |

> [!NOTE]
> **Design Inspiration:** The dialer layout and visual theme of CLros Phone are inspired by the **OPPO ColorOS Phone** experience, recreated independently from scratch in Jetpack Compose out of appreciation for its clean, minimalist design. CLros Phone is an independent open-source project and is not affiliated with, sponsored by, or endorsed by OPPO or ColorOS. All trademarks belong to their respective owners.

---

## Maintainer & Support

Developed and maintained by **MD SHAMSUZZAMAN FAHIM**.

<p>
  <a href="https://t.me/Fahim_Dev">
    <img src="https://img.shields.io/badge/Telegram-Support_%26_Updates-2CA5E0?style=for-the-badge&logo=telegram&logoColor=white" alt="Telegram Support">
  </a>
  &nbsp;
  <a href="https://github.com/mdsfahim">
    <img src="https://img.shields.io/badge/GitHub-@mdsfahim-0F172A?style=for-the-badge&logo=github&logoColor=white" alt="GitHub Profile">
  </a>
</p>

### Contribute & Feedback

- ⭐ **Star the repo** on [GitHub](https://github.com/mdsfahim/clros-sip/stargazers) if CLros Phone helps your daily calling workflow.
- 🐛 **Found a bug or carrier issue?** Open an [issue](https://github.com/mdsfahim/clros-sip/issues/new) with your Android version, device model, and SIP transport.
- 📝 **Release history:** Check [CHANGELOG.md](CHANGELOG.md) for detailed version-by-version updates.

---

## License

CLros Phone is open-source software licensed under the **GNU General Public License v3.0 (GPL-3.0)**, ensuring full compatibility with Belledonne Communications' **Linphone SDK** and **`bcg729`** libraries.

See [LICENSE](LICENSE) for the full license text.
