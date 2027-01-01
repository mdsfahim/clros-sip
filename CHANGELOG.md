# Changelog

All notable changes to **CLros Phone** are documented in this file.
The GitHub Release workflow automatically pulls the matching version section below for minimal release notes.

## [1.2.17.10.2beta]

### Highlights
- **Instant Contact Names in Call Logs:** Saving or renaming a contact now immediately updates Recents, the saved call-log cache, and active screens (including matching Bangladesh `01…`/`096…` and `+880`/`880`/`00880` formats). Contact change detection now tracks last-updated timestamps so renames are picked up right away.
- **Faster Launch & Resume:** Added a thread-safe in-memory cache for saved SIP accounts and reused shared session stores in the background service to eliminate repeated encrypted JSON reads, alongside tighter launch/resume refresh deduplication.
- **Smooth Device-Tier Auto-Tuning:** Low-end devices now automatically skip GPU blur, window blur, and heavy shadows with snappier lightweight screen transitions while keeping surfaces crisp and legible; mid-range devices use tuned caps; and high-end devices retain full visual polish and motion.

## [1.2.17.10.2]

### Highlights
- **Read-Only Balance Pills in Account Picker:** Balance badges inside the **Select calling account** popup and SIP dial dialog remain visible without opening balance popups on tap, preventing accidental mis-taps while placing a call.
- **Bangladesh Contact Matching:** Incoming calls and contact lookups now match complete Bangladesh **`+880` / `880` / `00880`** numbers with saved local **`01…`** and **`096…`** contacts while keeping strict exact matching for other numbers.
- **Hide SIP Username Option:** Added a **Hide SIP username** toggle inside **Balance settings → SIP notification detail** (off by default) to remove masked SIP usernames from the status notification while preserving optional provider name, balance, and status details.

## [1.2.17.10.1]

### Highlights
- **Hide Notification When SIP Is Off:** The persistent status notification now hides immediately and stays hidden whenever master SIP is turned off or all saved SIP accounts are paused (including when **SIM balance on notification** is enabled), while staying active during live SIP calls.

## [1.2.17.10beta]

### Highlights
- **System Default Ringtone:** Incoming **SIP** and **SIM** calls now use Android's native system default ringtone directly, following phone ringer and volume settings.

## [1.2.17.7]

### Highlights
- **Redesigned 5-Account SIP Pill Indicator:** Replaced the crossed tally mark for 5 configured SIP accounts with a clockwise pentagon ring of 5 individual status dots (leaving 1–4 account indicators unchanged).
- **Centered Direction Arrow:** Added a clockwise circular arrow inside the 5-dot ring that highlights to match the pill's active green, partial-green, orange, or red status color and spins gently only while an account is connecting (respecting reduced-motion settings).
- **Connecting Account Numbers (1–5):** While connecting, all 5 dots smoothly expand and fade in high-contrast **1**–**5** numerals inside each dot with zero pill width jitter, then return to clean solid dots once settled.

## [1.2.17.6]

### Highlights (All changes since 1.2.17.2)
- **Instant Startup Cache for Contacts & Call Logs:** Saved device contacts and SIM call logs in a fast, unencrypted on-device database cache (never logged in error/diagnostic logs) so startup and resuming show your last saved lists immediately with zero reload flash.
- **Instant Prewarm & No Empty-State Flash on Launch:** Prewarms your saved call logs on a background thread immediately at app open (without waiting for full contacts parsing or search indexing), briefly holds the launch splash (up to `350 ms`) on returning non-urgent launches until saved logs are ready, and suppresses the false **No recent calls** message during initial cache loading.
- **Smart Change Detection & Real-Time Observers:** Replaced blind full reloads on every launch/resume with a lightweight metadata fingerprint check that detects additions, edits, and deletions, paired with live Contacts and Call Log observers. Full SIP-to-SIM backfill now runs only on mode switches or backup restores.
- **Immediate Call-Arrival Saving:** Incoming, outgoing, and missed SIM calls now write to the local cache the moment they finish or miss, then reconcile cleanly with Android's committed call log with zero duplicates.
- **Privacy-First Cache Clearing & On-Demand Permissions:** Switching to **Only SIP** mode or revoking Contacts/Call Log permission immediately clears the saved device cache, and automatic permission popups on Contacts tab open / **Only SIP** login are removed so permissions are requested only when you tap to trigger them.
- **Faster Launch & Shared Memoized Repository:** Switched to a single shared database repository with memoized decrypted rows and duplicate-emission filtering, and deferred non-critical background sync checks so cached Recents and Contacts render immediately without lag.
- **Latest 300 Call Logs at Startup + Load Older Calls:** Capped startup call log syncing and fingerprinting to the latest **300** entries for fast cold open, with an on-demand **Load older calls** button at the bottom of Recents to page in older history in batches of 300.
- **Smoother Scrolling & Navigation on Budget Hardware:** Improved hardware tier detection using CPU max clock speed and entry-level SoC signals (including Helio P35 / Oppo A54 class devices), added list item `contentType` recycling and cached row shapes, skipped extra fade transitions on low-tier devices, and replaced heavy JSON parsing per contact with compact delimiter encoding (with full fallback for existing cached entries).
- **Lighter Contact Photo Decoding:** Switched Incoming Call, Active Call, and Contact Details screens to use the downsampled shared photo cache instead of full-resolution image decoding to cut memory churn and screen-open stutter.

## [1.2.17.5beta]

### Highlights
- **Faster Launch & Responsive Startup:** Switched to a single shared database repository with memoized decrypted rows and duplicate-emission filtering, and deferred background sync checks so your cached Recents and Contacts render immediately without lag.
- **Latest 300 Call Logs at Startup + Load Older Calls:** Capped startup call log syncing and fingerprinting to the latest **300** entries for fast cold open, with an on-demand **Load older calls** button at the bottom of Recents to page in older history in batches of 300.
- **Smoother Scrolling & Navigation on Budget Hardware:** Improved hardware tier detection using CPU max clock speed and entry-level SoC signals (including Helio P35 / Oppo A54 class devices), added list item `contentType` recycling and cached row shapes, skipped extra fade transitions on low-tier devices, and replaced heavy JSON parsing per contact with compact delimiter encoding (with full fallback for existing cached entries).
- **Lighter Contact Photo Decoding:** Switched Incoming Call, Active Call, and Contact Details screens to use the downsampled shared photo cache instead of full-resolution image decoding to cut memory churn and screen-open stutter.

## [1.2.17.4beta]

### Highlights
- **Instant Startup Cache for Contacts & Call Logs:** Saved device contacts and SIM call logs in a fast, unencrypted on-device database cache (never logged in error/diagnostic logs) so startup and resuming show your last saved lists immediately with zero reload flash.
- **Smart Change Detection & Real-Time Observers:** Replaced blind full reloads on every launch/resume with a lightweight metadata fingerprint check that detects additions, edits, and deletions, paired with live Contacts and Call Log observers. Full SIP-to-SIM backfill now runs only on mode switches or backup restores.
- **Immediate Call-Arrival Saving:** Incoming, outgoing, and missed SIM calls now write to the local cache the moment they finish or miss, then reconcile cleanly with Android's committed call log with zero duplicates.
- **Privacy-First Cache Clearing & On-Demand Permissions:** Switching to **Only SIP** mode or revoking Contacts/Call Log permission immediately clears the saved device cache, and automatic permission popups on Contacts tab open / **Only SIP** login are removed so permissions are requested only when you tap to trigger them.

## [1.2.17.2]

### Highlights
- **No Notification Banner Over Full-Screen Incoming Calls:** Fixed incoming SIP and SIM call heads-up banner previews showing on top of the full-screen call screen (including after tapping the notification or expanding from the floating call overlay). The notification now immediately switches to the quiet shade channel with Answer/Decline controls and stays quiet in the shade for that call even if minimized.
- **Natural Incoming Call Swipe Physics:** Rebuilt the full-screen **Answer**, **Decline**, and **Message** swipe-up controls with 1:1 direct finger tracking, upward flick velocity detection, rubber-band resistance, damped spring snap-back, smooth follow-through completion, live halo/chevron/ring progress cues, and two-stage haptic feedback.

## [1.2.17.1beta]

### Highlights
- **First-Launch Logo Animation:** Restored the full `2.2 s` animated CLros Phone logo splash exclusively on fresh launch before calling mode selection; subsequent app opens skip it completely for instant startup.
- **Low-Network & Crowded Wi-Fi SIP Mode:** Added an **Auto / Standard / Low-net** selector in **Calling accounts → Audio codecs** to keep SIP calls steady on 2G cellular and congested shared Wi-Fi (20–30 users on one router). Enables WMM Voice QoS (`DSCP CS3/EF`), adaptive rate control, deeper jitter buffering (`220 ms`), faster NAT keep-alives (`15 s`), and automatic recovery hysteresis.
- **Low-Bandwidth Codec Prioritization:** When low-network mode is active (automatically or manually), enabled codecs dynamically prefer **G.729**, **GSM**, and low-bitrate **Opus** (with in-band FEC, DTX, and `40 ms` packets) without overwriting your saved priority order or enabling disabled codecs.
- **Universal Build Label:** Updated **App Info** and release cards to display **`Build: 64/32bit (u)`** on universal APKs (`u` = universal).

## [1.2.17]

### Highlights
- **Microphone Boost (Sound Settings):** Added an adjustable **Microphone boost** control (**Off / +3 / +6 / +9 / +12 dB**) in **Settings → Sound and notifications** that applies live to active SIP calls and relaxes aggressive noise gating when enabled so callers hear quiet voices clearly (including on Realme 8 devices).
- **SIP Call Stability & Audio Drop Fixes:** Held a low-latency Wi-Fi lock alongside the wake lock during active SIP calls, tightened NAT keep-alive (`25 s`), enabled symmetric RTP with a `60 s` RTP timeout and `100 ms` adaptive jitter buffer, disabled competing engine network state monitoring, added a `4 s` active-call offline grace window against brief handovers, and added automatic audio focus recovery so mid-call sound no longer cuts out.
- **Faster App Open:** Deferred non-essential startup tasks (notification channels, update scheduler, diagnostic logger init, and background SIP sync) off the main thread while keeping theme and privacy settings immediate, and shortened the launch splash animation to `0.85 s` (tap to skip still supported).
- **Surface Theme Presets (Frosted Glass & Clay):** Added selectable surface themes under **Theme and customization → Themes** (**Default**, **Frosted Glass**, and **Clay**) with matching ambient backdrops, refined card styling, rounder corners, active navigation pills, themed floating call overlays, and an opt-in **Real theme effects** toggle (Off by default) with Battery Saver and reduced-transparency fallbacks. Removed **Liquid Glass** completely.
- **Removed Call Pulse Animation:** Completely removed the **Call pulse animation** feature, including its customization screen, settings option, active call and call bar status dots, and floating overlay pulse dot. Unrelated cues such as incoming call animations remain unchanged.
- **Landscape Layouts & Dialpad Improvements:** Added the single-row landscape main header, vertical navigation rail along the bottom edge, split-pane landscape dialpad (with permanently open empty typing area, no top contact suggestion, carrier badge preserved, and non-scrolling evenly scaled 4×3 keypad), big-screen split-pane Settings, and two-column landscape active call screen.

## [1.2.16]

### Highlights
- **Crash Fix for Text Fields & Dialpad:** Fixed a recurring crash when typing, editing, or closing text fields on newer Android devices, and moved the dialpad number display to a modern text input system while keeping cursor editing intact.
- **Skitto & Ryze Balance Checking (Accessibility Build):** Added experimental offline balance checking for Skitto and Ryze SIMs exclusively in the Accessibility build, keeping standard builds unchanged and free of Accessibility permissions. Ryze reads your balance, validity, remaining minutes, and data directly from the carrier balance prompt and closes it automatically.
- **SIP Missed Calls Controls & Notices:** Added a dedicated **Missed calls** page under **Calling accounts → ⋮** with a global on/off switch (default **On**), a combined **5 / 10 / 20 minute** offline wait and check cooldown selector (default **10 min**), plain-language guidance noting support for **AmarIP / BanglaCall** and **Weblink** only with **Balance check** required, a formal **Contact support** option, and live account status rows with **Resume** recovery.
- **Customizable Call Pulse Animations:** Added subtle, scene-aware pulsing indicators across the in-app call bar, all 8 floating call overlays, and the active call screen, respecting system reduced-motion settings and customizable under **Theme & Customize → Call pulse animation**.
- **Improved Caller ID Compatibility & Compact Notice:** Refreshed Caller ID defaults with automatic compatibility fallback and redesigned the version-update notice into a compact banner.
- **Improved Balance Portal Compatibility:** Expanded online balance portal detection to stay more resilient against provider site updates while keeping all existing security protections intact.

## [1.2.15]

### Highlights
- **Airtel / Cirkle Online Login & Dual-Mode Defaults:** Enabled **MyAirtel / Cirkle** online login and dual **Online / USSD (`*1#`)** mode in both builds—defaulting to **Online** in standard `1.2.15` (with zero Accessibility permissions and manual-only `*1#` dialing) and **USSD** in `1.2.15WithAccessability`.
- **Upgraded Cirkle, MyGP & MyBL Clients:** Added dynamic Next.js chunk Server Action discovery, `1:E{...}` error parsing, and HTTP 409 conflict handling for Cirkle; pooled OkHttp transport, account fallback balance, and null-balance retry for Grameenphone; and automatic MyBL access-token refresh with single 401 retry.
- **Enhanced SIP CDR Offline Missed-Call Sync:** Kept all existing CDR call-log import and offline missed-call notifications intact while tightening missed-call status/SIP-code matching and adding `sip.amarip.net` fallback with `/api/cdr` sync when `/api/clients/me` omits CDRs.
- **Caller ID Cancellation Safety:** Guaranteed in-flight Caller ID lookups complete cleanly on cancellation or unexpected errors so awaiting screens never stall, while keeping all `1.2.14` HTTP 426 and stable-device-ID protections intact.

## [1.2.14]

### Highlights
- **Caller ID HTTP 426 Fix & Client Compatibility Override:** Updated Caller ID client version headers to aligned modern defaults (`26.50.6` on Android `14`) and added an expandable **Client compatibility** drawer in **Caller ID & Spam** to adjust or reset reported Search, Onboarding, and Android OS versions without waiting for a new APK.
- **Safer Caller ID Re-Login & Manual Session Token Sign-In:** Preserved active sessions on HTTP 426 behind a clear upgrade notice with **Update version** and **Retry** actions, switched to a stable device ID with single-shot OTP requests and cooldown protection to prevent number blocks, and added an optional encrypted **Use existing session token** sign-in flow for OTP-blocked numbers.
- **GitHub-Only Release Flow (`1.2.14` & `1.2.14WithAccessability`):** Returned to GitHub-only releases (version code `77`) with active F-Droid code and in-app links removed while keeping **Check for updates**, **GitHub**, **Download**, and **Open in Files**, G.729 codec support, and archived Fastlane/F-Droid files intact.

## [1.2.10.3]

### Highlights
- **Dialpad T9 Top-Anchored Search & Layout Fix:** Synchronized saved-contact and recent-call T9 search results and anchored the list cleanly to the top of the visible area so matching saved contacts always appear first directly below the tab area and any active banners, cleanly bounded above the dialpad without extra tab divider lines.

## [1.2.10.2]

### Highlights
- **Encrypted Backup & Restore in Settings:** Added password-protected `.backup` archives (`PBKDF2-HMAC-SHA256` + `AES-256-GCM`) with selective Call Logs, SIP Accounts, and App Settings checkboxes, `{name}_{date}_{time}.backup` naming, default `Documents/CLros Phone/Backup` or custom folder storage, previous backup management, external file import, and Merge/Replace restore.
- **Live & Launch SIM Change Detector:** Automatically detects newly inserted or swapped SIM cards on the main screen and displays a top **Yes / No** banner highlighting the detected SIM name and its available balance options.
- **Banglalink & Airtel Offline & Online Balance Checkers:** Added manual-refresh offline balance checking for Banglalink alongside its MyBL online balance checker (with online balance checker remaining the default), together with manual-refresh offline balance checking for Airtel inside `WithAccessability` builds, while keeping standard builds completely free of Accessibility permissions.
- **6-APK GitHub Release & Matching Accessibility Updates:** Ships all 6 signed APKs (`arm64-v8a`, `armeabi-v7a`, and `Universal` in both `1.2.10.2` and `1.2.10.2WithAccessability`) with SHA-256 checksums, enables architecture-matched in-app updates for Accessibility installs, trims in-app What's New cards to concise feature titles, and keeps Today's call logs anchored at the top on launch and new calls.

## [1.2.9.4]

### Highlights
- **Fixed Expanded Status Notification Crash:** Replaced a non-`@RemoteView` `<View>` divider element inside the expanded SIP & SIM status notification layout with an `@RemoteView`-compatible `ImageView` divider, resolving the startup and account-addition crash (`RemoteServiceException` / `InflateException`) when active SIP accounts are present.
- **4-APK Release Build (`1.2.9.4` & `1.2.9.4WithAccessability`):** Standard `arm64-v8a`, `armeabi-v7a`, and `Universal` APKs ship cleanly as stable `1.2.9.4`, alongside the 4th `1.2.9.4WithAccessability` Universal Beta APK.

## [1.2.9.3]

### Highlights
- **SIM Balances in Expanded Status Notification:** Expanding the persistent status notification now displays cached active SIM balances underneath your SIP accounts (e.g., `Banglalink • ৳24.70`), while keeping the collapsed view strictly focused on SIP connection status.
- **Unified Notification Controls in Balance Settings:** Moved the SIP notification detail selector (**Off** / **Provider name** / **Balance**) into **Balance → Settings**, alongside new **Show SIM balance on notification** and **Include minutes and data packs** toggles.
- **4-APK Release Build (`1.2.9.3` & `1.2.9.3WithAccessability`):** Standard `arm64-v8a`, `armeabi-v7a`, and `Universal` builds ship as stable `1.2.9.3` with zero Accessibility permissions, while the 4th Universal Beta APK ships as `1.2.9.3WithAccessability` for Airtel manual-refresh offline balance checks.

## [1.2.9beta]

### Highlights
- **4-APK Release Split & Accessibility Isolation:** Standard `64-bit`, `32-bit`, and `Universal` release builds now contain zero Accessibility declarations or permissions (keeping Airtel marked Unavailable so normal users do not encounter Play Protect blocks), while a dedicated 4th Universal Beta APK (`1.2.9WithAccessability`) enables Airtel manual-refresh offline balance checking. Both `beta` and `WithAccessability` builds remain ignored by the in-app updater, which triggers only for stable numeric versions.
- **SIP Status Notification Privacy & Balance:** SIP status notifications now mask usernames while preserving the provider prefix and last two digits (e.g., `09649****69`), and Calling Accounts replaces the binary provider-name toggle with **Off**, **Provider name**, and **Balance** options.
- **Separate SIP Connection & Call Notifications:** Placing or receiving a SIP call now keeps the SIP connection status notification visible separately instead of closing it when the active call notification appears.

## [1.2.8.1beta]

### Highlights
- **Airtel Offline Balance Checker:** Added manual-refresh offline balance checking for Airtel via a tightly scoped, armed-only Accessibility helper that reads Balance, Expiry, Total Minutes, Total SMS, and Total Data from Airtel's interactive balance prompt and immediately cancels it, with prominent consent and Android 13+ Restricted Settings guidance.
- **Dual Airtel SIM & Live SIM Swap Support:** Added strict per-SIM handle routing and one-at-a-time session locking when two Airtel SIMs are active, plus a live subscription observer that immediately updates carriers, cards, and dialpad SIMs when SIMs are swapped or toggled while the app is running.

## [1.2.8]

### Highlights
- **Rate-Limit-Free App Update Checker:** Upgraded the in-app GitHub updater to check public non-API release endpoints first and pull release highlights directly from `CHANGELOG.md`, preventing shared-IP GitHub API rate-limit errors while keeping conditional ETag API fallback only when needed.
- **Airtel (Cirkle) SIM Balance Marked Unavailable:** Temporarily marked Airtel (Cirkle) SIM balance checking as **Unavailable** in SIM setup and Balance screens while preserving automatic Airtel SIM network detection.

## [1.2.7.4]

### Highlights
- **Long Caller ID Names in Recents:** Updated the Recent calls layout so long unsaved Caller ID names and saved-contact Caller ID subtitles wrap cleanly up to 2 lines with a compact shield icon instead of clipping awkwardly.
- **Call Stability & Safe SIM ↔ SIP Switching:** Hardened incoming, outgoing, conference, foreground-service, and network-callback paths across SIM and SIP calls, and added a coordinated cross-call banner to safely answer, hold, or switch between concurrent SIM and SIP calls without audio or overlay conflicts.
- **Error & Crash Logs in Settings:** Added a problem-only **Error & crash logs** section in Settings (enabled by default, toggleable) that records only warnings, errors, and crashes with automatic masking of phone numbers, SIP usernames, tokens, and secrets, plus one-tap `.txt` file sharing.

## [1.2.7.3]

### Highlights
- **Universal Caller ID for Saved & Unsaved Calls:** Identifies both saved Contacts and unsaved numbers across incoming and outgoing SIM and SIP calls—showing the Caller ID name cleanly underneath saved contact names on the call screen, floating call popup, Recents, and Call Details, backed by a local 7-day auto-refresh cache.
- **Reliable Caller ID Sessions & Same-Number OTP Re-Login:** Fixed session expiration and re-authentication loops by rotating device identifiers on sign-out and expired sessions, validating tokens before saving, and pacing background lookups so signing back in with the same number always sends a fresh OTP cleanly.
- **Balance Refresh Protection:** Added per-card 60-second cooldown and rolling 6-refreshes-per-hour protection across all SIP and SIM balance cards with a subtle live countdown state and wait-time toast feedback to safeguard carrier and SIP accounts.

## [1.2.7.2]

### Highlights
- **Secure Caller ID & Spam Filter:** Improved Caller ID onboarding reliability and hardened spam filter protection for smoother caller identification and safer call screening.

## [1.2.7]

### Highlights
- **Redesigned Caller ID & Spam Protection Hub:** Rebuilt **Settings → Caller ID & Spam** with a status hero banner, inline auto-lookup toggle, compact 3-tile spam mode switcher (**Warn**, **Silence**, **Auto-block**), expandable saved lookups drawer, and top-bar sign-out.
- **Keyboard-Safe Instant Number Search:** Promoted manual number lookup directly below the protection banner when signed in with proper keyboard lift, auto-scroll on focus, and automatic keyboard dismissal on submit so results appear immediately.
- **Reliable SIM & SIP DTMF Dialing:** Serialized rapid in-call DTMF tones with proper duration and inter-digit pauses so carrier and VoIP IVR menus register every digit cleanly, kept SIP `telephone-event` permanently enabled with automatic SIP INFO fallback, and routed local keypad feedback through active call audio with haptic feedback.

## [1.2.6.1]

### Highlights
- **Redesigned Balance Section:** Combined live **SIM balances** and **SIP balances** into a unified **Balance** overview screen with a dedicated top-right **Settings** shortcut for Universal SIP Balance, SIM Balance, and SIM setup controls.
- **Faster Balance Access from the Dialer:** Added a **Balance** shortcut directly inside the SIP status pill popup right beneath **Account settings** for one-tap balance checks.
- **Caller ID & Spam Protection:** Added **Settings → Caller ID & Spam** with default Caller ID & Spam app setup (Android 10+), OTP sign-in, local caching, saved-contact skipping, unknown caller lookup, manual search, and **Warn only**, **Silence spam**, and **Auto-block spam** options.

## [1.2.6]

### Highlights
- **Automatic SIM Balance Setup:** Automatically detects each inserted SIM network from device telephony metadata across Android 8.0 through the latest Android release—removing manual operator selection to prevent mislabeled SIMs, showing unsupported SIMs clearly as Unsupported, and keeping Offline (USSD) and Online mode selection fast and effortless.
- **Smarter Update Alerts & Icon:** Remembers dismissed Update Available popups across app restarts until a newer release arrives, and displays the custom CLros Phone update glyph on Update Available notifications and update cards.

## [1.2.5]

### Highlights
- **Conference Calls:** Added multi-party conference calling for both SIM and SIP calls (kept strictly separate) with merge, swap, participant list, and per-participant disconnect controls.
- **Missed Call Alert:** Added automatic missed call alerts with built-in account safety protection against rapid checks and login lockouts.

## [1.2.4]

### Highlights
- **Online Carrier Balance:** Added online SIM balance modules with OTP sign-in (and password fallback) displaying Main Balance, Internet, Minutes, SMS, and Expiry details.
- **Dual-Mode SIM Balance:** Added inline **Offline (USSD)** / **Online** balance mode switching for supported carriers with OTP sign-in and encrypted auto-refresh login.
- **Offline USSD Balance Fallback:** Keeps silent USSD balance checks running cleanly when online carrier login is unavailable.
- **Offline One-Tap USSD Fallback:** When an Online balance refresh runs without internet, the last known balance stays visible alongside a one-tap **Check via USSD** button without changing your saved Online mode.
- **Internal Package Cleanup (`com.clros`):** Renamed the internal source package and Android namespace from `com.example` to `com.clros` while preserving full in-place upgrade compatibility.

## [1.2.1]

### Highlights
- **Floating Call Overlay Outgoing Status:** Replaced the `00:00` timer on unanswered dialed calls with dynamic **Calling… / Ringing…** status across Avatar Pill, Neo Brutalist, Terminal CLI, all other floating overlay styles, and the in-app return bar, showing the live timer only after pickup.

## [1.2.0]

### Highlights
- **In-App GitHub Update Checker & Downloader:** Automatically detects newer stable GitHub releases on launch and every 24 hours in the background, showing an Update Available notification and in-app update popup.
- **Top Update Indicator & Settings App Info Controls:** Switches the top Settings icon to an Update icon when a release is available, highlights an update card in Settings, and adds Check, Download, Install, and Open in Files controls inside **Settings → App Info**.
- **Architecture-Matched Verified APK Downloads:** Downloads the exact APK variant matching your installed build (`64-bit`, `32-bit`, or `Universal`) into `Download/Clros` with SHA-256 verification before install.

## [1.1.9.2]

### Highlights
- **Scheduled Call Reminders & Quick Access:** Added scheduled call reminders with customizable alerts and Call Now action, plus a fixed Recents filter-bar Schedule button with an active count badge.
- **Call Notes Fixes:** Fixed session tracking so call notes attach strictly to the exact call, and tightened Note pill row spacing.
- **Cleaner Account Picker Labels:** Replaced "Call with" labels in the Select calling account popup with `SIM1`, `SIM2`, `SIP1`, `SIP2` prefixes.

## [1.1.8.9]

### Highlights
- **Reliable Near-Ear Screen-Off (SIP & SIM):** Added a unified `CallProximityController` combining `PROXIMITY_SCREEN_OFF_WAKE_LOCK`, debounced `TYPE_PROXIMITY` anti-cheek-tap protection, and immediate release on call end or pause so the screen reliably turns off near the ear and wakes back up without getting stuck dark.
- **Smart Audio-Route & Lock-Screen Handling:** Keeps the screen awake whenever Speakerphone, Bluetooth, or wired/USB headsets are active, preserves lock-screen visibility across new call intents, and avoids falsely minimizing the call screen when the display powers off.
- **Website 404 Page:** Added a Mint Emerald Light/Dark theme-matched `404.html` page at the repository root with direct **Back to Home** and **Download APK** actions.

## [1.1.8.8a8]

### Highlights
- **Android 8.0+ (API 26) Compatibility:** Lowered minimum SDK to Android 8.0 (API 26) with safe API-level fallbacks for default dialer requests, lock-screen call display, overlay permission checks, and app-managed call recording storage on Android 8–9.
- **Device-Aware Feature Availability:** Greyed out features unsupported by the installed Android version or device hardware—such as System Dynamic Colors (Android 12+), System dark theme and public recording folder (Android 10+), floating overlay on restricted Android Go devices, and SIM/dialer options on non-telephony devices—with clear explanations.
- **Unified Balance Settings:** Grouped Universal SIP Balance and SIM Card Balance controls into a dedicated **Balance** section inside **Settings**.

## [1.1.8.6]

### Highlights
- **Play Protect & Sideload Compatibility Fix:** Removed SMS permissions and listeners from the SIM balance feature so APK updates install cleanly without extra permission blocks.
- **Select Calling Account Popup Balance Display:** Added live SIM balance badges, operator labels, and expiry details right inside the **Select calling account** popup alongside SIP account balances.
- **Updated Carrier Status Badges:** Marked carriers pending balance support with the circular "Under development" status badge across the dialer popup, calling account picker, and **Calling Accounts**, while keeping supported carriers checking via direct silent USSD.

## [1.1.8.5]

### Highlights
- **SIM Card Balance Checker (Default Dialer + SIP Mode):** Added built-in SIM card balance checking via direct silent USSD requests without extra SMS permissions, along with an "Under development" status badge for carriers pending full support.
- **Guided Setup & Per-SIM Carrier Selection:** Prompts in **Default Dialer + SIP** mode whether to show SIM balances and lets you choose the carrier for each active SIM slot (`SIM 1`–`SIM 3`) to match the proper balance USSD code.
- **Dialer, Calling Account Selector & Smart Refresh:** Displays SIM balances in the dialer header quick popup, the **Select calling account** popup, **Calling Accounts**, and **Settings**, supporting manual refresh and cooldown-protected automatic updates after SIM calls.

## [1.1.8.3]

### Highlights
- **SIP Server Auto-Suggestion:** Entering matching SIP account usernames in the login or add-account screen now automatically suggests the corresponding server configuration for one-tap setup.
- **Expanded SIP Balance Parsing:** Improved the Universal SIP Balance parser to recognize `Credit-Limit=` / `Total-Limit=` / `Currency=` registration messages, `Server` headers, quoted SIP `From`/`To` display names, and currency-prefixed numeric balance tokens, with better multi-account matching and live refresh.
- **Smooth Outgoing SIP Ringback Audio:** Fixed choppy outgoing ringback tone glitches by guarding local ringback against early media, using a continuous native ringback tone, and caching noise-cancellation DSP configuration so mid-call audio stays clean.

## [1.1.8.2]

### Highlights
- **Universal SIP Balance Support:** Added an isolated Universal SIP Balance module for standard SIP providers while keeping existing billing separate. Displays account balances in the dialer quick popup and Calling Accounts, with an on/off toggle in **Settings**.
- **Automatic SIP Balance Detection (`REGISTER`, `MESSAGE`, `NOTIFY`, `INFO`, Calls):** Enabled incoming server-pushed SIP `MESSAGE` handling and silent in-memory SIP packet inspection (with Android logcat disabled so credentials and packets are never logged) to automatically detect balance headers, `200 OK` reason phrases, `Warning`/`Contact` fields, and text/JSON/XML balance pushes without requiring a manual URL.
- **Optional HTTPS Balance API URL & Instant SIP Refresh:** Supports optional `https://` Balance API URLs with automatic `USERNAME`, `PASSWORD`, `AUTHUSER`, `DOMAIN`, and `MD5CHECKSUM` placeholder expansion, strict private-network protection, encrypted caching, and an always-available **Refresh** button to trigger a live balance check anytime.
- **Landscape Floating Call Overlay Sizing (55% Width):** Refined the floating call overlay window so landscape orientation uses a compact `55%` screen width instead of spanning full width, while portrait orientation remains full width.

## [1.1.6.3]

### Highlights
- **Missed Call Status Bar Icon & Launcher Badge Fix:** Upgraded the missed-call notification channel to high visibility with badges enabled, rebuilt the missed-call status bar icon on a crisp standard `24×24` monochrome silhouette grid, and added Android 11+ `<queries>` visibility for ColorOS/OPPO and Huawei/Honor launcher badge providers.
- **Unified Unread Tracking & Recent Calls Auto-Clear:** Included offline SIP missed calls in the combined launcher badge count alongside SIM and live SIP calls, and synchronized clearing so both the launcher badge number and missed-call shade notification clear together only when viewing Recent Calls or the Missed tab.

## [1.1.6.2]

### Highlights
- **Removed AccessibilityService & Unreliable SIM Recording Workarounds:** Removed the Android Accessibility Call Recording Helper, microphone foreground recording service, Speaker Assist, and OEM folder import workarounds for a cleaner, policy-compliant dialer while keeping native two-way **SIP call recording** (manual & auto-record) and the saved Recordings player 100% intact.
- **Policy-Aware SIM Record Button with Automatic Privileged Unlock:** On standard Android devices, the **Record** button appears muted/disabled during SIM calls and explains that SIM call recording is unavailable due to Android & Google policies when tapped, alongside a clear notice in **Settings → Call Recording**. On rooted or custom-ROM devices where Android grants `CAPTURE_AUDIO_OUTPUT`, SIM call recording unlocks automatically via direct `VOICE_CALL` capture.

## [1.1.6.1]

### Highlights
- **Fixed Native G.729 Plugin Registration After SIP Sign-In:** Added a direct JNI registration bridge (`Bcg729PluginBridge`) inside `libmsbcg729.so` across all ABIs (`arm64-v8a`, `armeabi-v7a`, `x86_64`, `x86`) and wired it into Linphone Core initialization so **G.729 (8 kHz)** is reliably loaded into `MSFactory` and stays visible and active in **Audio Codecs** after adding a SIP account.
- **GitHub README & GPL-3.0 Licensing:** Added the project `README.md` with multi-ABI APK downloads, SHA-256 verification steps, collapsible Audio Codec/SIP guides, and the matching `GPL-3.0` license.

## [1.1.6]

### Highlights
- **Native G.729 (8 kHz) Audio Codec Support:** Bundled Belledonne's open-source `bcg729` (ITU-T G.729 Annex A/B) native Mediastreamer2 plugin (`libmsbcg729.so`, 16 KB page-aligned) so G.729 is now natively available, configurable, and reorderable in **Calling Accounts → ⋮ → Audio codecs** for low-bandwidth SIP/IPTSP calls.
- **Unified CLros Phone Release:** Streamlined releases back to the single unified **CLros Phone** app (`mdsfahim.app.clrosphone`) supporting both **Default Dialer + SIP** and **Only SIP** calling modes inside one APK.

## [1.1.5.7]

### Highlights
- **Compact Calling Account Cards:** Tightened spacing and padding across SIP account cards in Calling Accounts and removed stacked Up/Down arrow buttons while keeping smooth drag-to-reorder and quick expand/collapse call options.
- **One-Time Clipboard Paste Auto-Detect:** Dialpad clipboard number detection now remembers the last detected phone number across app launches—showing the paste option once per unique number and only reappearing when a new phone number is copied.
- **Slimmer Recent Calls Hold Popup:** Reduced the horizontal width and side padding of the Recent Calls long-press spotlight menu for a cleaner, tighter action list.

## [1.1.2.5]

### Highlights
- **Android 10–17 SIM Call Recording Helper & Telephony Audio Pipeline:** Added an optional, privacy-locked Call Recording Helper (Accessibility Service with screen reading disabled) with one-tap Android 13–17 Restricted Settings App Info shortcut, dual-context attribution fallback, `16 kHz` / `8 kHz` telephony-native capture, `VOICE_RECOGNITION` prioritization, dynamic voice gain leveling, and stabilized `16 kHz` AAC fallback.
- **Swipeable Add SIP Account Sheet & Full-Screen Form:** Adding a SIP account now opens a clean bottom sheet (Username, Password, Server) that expands smoothly to full height on swipe-up, with a dedicated full-screen page for all advanced options.
- **Dialpad Polish & Exact-Length Carrier Badges:** Bangladesh (`01`/`096`) and international carrier/country badges now appear only once a complete valid number length is entered, and the split dual-call button divides into two strictly equal 50/50 halves.
- **Touch-Anchored Recent Calls Long-Press Menu:** Holding any Recent Calls entry opens the context popup right where your finger presses, staying neatly clamped inside screen edges.
- **Launcher Missed-Call Badge & Custom Missed-Call Notification Icon:** Added a launcher app icon badge counting unread SIM and SIP missed calls (auto-clearing when Recent Calls is opened or notifications are dismissed), paired with the custom CLros missed-call vector glyph and `#E53935` red notification shade accent.
- **Rounded Translucent Bottom Messages & Duplicate Suppression:** Updated all in-app snackbars and the Undo delete contact bar to a unified `16dp` rounded-corner, subtly translucent (`82%` opacity) floating style that prevents duplicate message queuing and immediately replaces active banners when a different message arrives.
- **Theme Default, Compact Launch Animation & Cleaner Contact Labels:** Set fresh installs to the App Default color style (keeping Light/Dark appearance on System), reduced the launch animation logo size by 30% for mobile screens, and simplified contact actions to `Add` / `Edit` / `Delete contact`.

## [1.1.2.2-test]

### Highlights
- **ColorOS 15 & Android 10–17 Multi-ABI Release APKs (Snapdragon & MediaTek):** Replaced the combined APK with three verified Release APKs—16 KB page-aligned `arm64-v8a` (recommended primary APK for modern Snapdragon and MediaTek phones), 32-bit `armeabi-v7a`, and `universal`—protected by safe R8 resource shrinking keep rules to prevent Android 15 package-validity errors.
- **Full-Clarity Incoming SIP Ringtone & Zero Double-Sound Glitch:** Switched incoming SIP ringing to Android's system `Ringtone` engine in normal audio mode so ringtones match system volume clearly without `MODE_RINGTONE` compression or overlapping playback glitches when the floating call popup opens.
- **Floating Overlay ON/OFF Banner Fix & System-Matched Status Bar Icon:** Ensured incoming calls show the floating popup when Floating Call Overlay is ON and always slide down Android's high-priority heads-up banner when OFF, with crisp `24dp` monochrome status bar icons matching native system sizing.
- **Incoming Call Mute/Muted Pill Refinement:** Repositioned the Mute toggle higher into the mid-lower gap away from the Receive button with distinct neutral **Mute** and amber **Muted** states.
- **Full-History Default Dialer Call Logs:** Removed the 120-entry limit on system call log queries and added indexed contact lookup so months and years of older call history load fast alongside SIP logs.

## [1.1.2.1-test]

### Highlights
- **Android 10–17 & ColorOS 15 Install Fix (16 KB ELF Page Alignment):** Upgraded Linphone SDK to `5.5.42`, enabled uncompressed 16 KB-aligned `.so` packaging, and added CI `zipalign -c -P 16` + `apksigner` checks for clean installations across Android 15/ColorOS 15, realme UI, One UI, MIUI, and HyperOS.
- **Multi-Account SIP Status Notification & Top Pill Indicator:** Replaced emoji status markers with crisp vector status icons (`Online`, `Offline`, `Failed`, `Paused`) and compact multi-account formatting in the persistent notification, plus an in-app SIP pill indicator (1 dot / 2 small dots / 3 lines) with pure-green, yellow-green partial, and red offline pill states.
- **Incoming Call Audio Focus, Mute Button & Popup Swipe Stability:** Unified incoming SIP ringtone + vibration under `AUDIOFOCUS_GAIN_TRANSIENT_EXCLUSIVE` so notifications never duck ringtone audio, kept ringing uninterrupted when swiping up the floating popup, and added a centered **Mute** button above **Decline / Receive / Message**.
- **Network-Aware Background SIP Registration:** Added instant `ConnectivityManager` offline/reconnect detection with 60s UDP keep-alive and 900s registration intervals so background SIP registration and notifications stay accurate with minimal battery use.
- **Compact Active Call Dialpad Mode:** Opening the in-call dialpad now moves the call timer onto the right side of the network status pill and smoothly shrinks the **Speaker**, **End Call**, and **Keypad** buttons so they always stay visible to toggle back.

## [1.1.2]

### Highlights
- **Synchronized SIM Call Recording & Auto-Fallback:** Waits for the microphone foreground service to enter active foreground state and passes its attributed `Context` into `AudioRecord` / `MediaRecorder`, preventing ColorOS and Android 11–16 from silently zeroing SIM call audio.
- **Universal OS-Silence Detection & MediaRecorder Fallback:** Monitors Android's live `isClientSilenced` state and PCM voice energy across every candidate audio source (including new `Unprocessed (Raw)` and ColorOS-tuned priority order), automatically switching sources and falling back to `MediaRecorder` AAC when needed.
- **Live Voice Level Meter & Capture Status Strip:** Added a real-time 5-bar animated audio level meter, active capture source badge, and instant OS-silence warning indicator directly on the Active Call screen.
- **Accurate Mid-Call Recording Duration (SIP & SIM):** Fixed recording duration saving and playback scrubbers in Contact Details and Call Recordings so clips always show their true recorded audio length instead of the full call timer, with automatic duration correction when playing older clips.

## [1.1.1]

### Highlights
- **Compressed ARM Release APK (~22–28 MB):** Enabled native library compression, ARM-only (`arm64-v8a` + `armeabi-v7a`) release packaging, unused icon/locale trimming, and metadata cleanup — shrinking release APK size by ~75–80% with all features intact.
- **Recent Calls Long-Press Quick Menu:** Press and hold any call log entry for Copy number, Send SMS, Edit before calling, New/Existing contact (unsaved) or Add/Remove star contact (saved), Add to blocklist, and Delete call log (SIM & SIP).
- **Contact Details Enhancements:** Long-press on contact name or phone numbers to copy; expanded three-dot menu with Edit (native editor for device contacts), Share as plain text, Add/Remove star contact, Add to blocklist, and Delete with a 5-second bottom Undo bar.
- **System Blocklist & SIP Call Filtering:** Added Blocklist shortcut in Settings opening Android's native blocked numbers manager, plus automatic incoming SIP call rejection for blocked numbers.
- **Missed Call Notifications & Default Dialer Detector:** Native missed call notifications with Call Back / Message quick actions, plus a Default Phone App restore bar below the Recents/Contacts tabs when Default mode loses the system dialer role.
- **SIP User-Agent & Top-Centered SIP Popup:** Sends `CLros Sip 1.1.1` as the SIP `User-Agent` header and anchors the SIP status popup top-center over a light dim backdrop.
- **Resilient GitHub Release Pipeline:** Two-stage release publishing with automatic retries and exponential backoff to recover from transient GitHub API `HTTP 5xx` errors.

## [1.0.5]

### Highlights
- **Default Dialer + Multi-Account SIP UDP Calling:** Full Android Default Phone Dialer integration with dual SIM + up to 3 SIP UDP accounts, plus an in-app Calling Mode switcher in Settings.
- **Room-Backed Recent Calls Tab:** Reactive call history with resolved contact names, timestamps, outgoing/incoming/missed direction icons, filter tabs (`All`, `Missed`, `Incoming`, `Outgoing`), and date section headers.
- **SIP Contact Management UI:** Save, edit, favorite, and delete SIP contacts stored in Room, with a one-tap **Quick Call** button and card overflow menu plus edit/delete controls in Contact Details.
- **Dialpad Swipe-Up SIP Call Pill & 3-Account Dial Popup:** Smooth vertical swipe-up on the dialpad call button showing **Add Account** (0 accounts), 1 block (1 account), 2 side-by-side blocks (2 accounts), or 1 unified block opening a centered **3-Account Dial Popup** with Cancel.
- **Horizontal Tab Swipe Navigation:** Swipe left/right smoothly between **Recent Calls** and **Contacts** tabs.
- **T9 Smart Keypad Search:** Instant live contact and recent-call suggestions with highlighted matches as you type on the dialpad.
- **Enhanced Active Call Experience:** Real-time `MM:SS` call duration pill in the top header, color-coded Mute & Hold controls with top status pills, Speaker toggle, in-call recording & playback, and live VoIP network quality signal indicator with tap-for-details diagnostics.
- **Standalone Full-Screen Call Window:** Incoming and active call notifications and floating popups open an isolated full-screen call screen so pressing Back or Minimize returns directly to your previous app without opening the main dialer.
- **Reliable Floating Call Overlay Sync:** Fixed Draw Over Other Apps permission dialog loops and ColorOS toggle synchronization using real-time AppOps observation and strict OS-backed permission enforcement.
- **Automated GitHub Releases:** Automatic Release APK builds, SHA-256 checksums, and changelog publishing on pushes to `main`, `v*` tags, and manual workflow dispatch.
- **Security & Trust Hardening:** Stripped unused SDK permissions and exported receivers from the merged manifest, moved lock-screen call flags onto the non-exported call screen, enforced complete SIM feature isolation in Only SIP mode, and enabled R8 dead-code/resource shrinking without name obfuscation for transparent sideloaded builds.
