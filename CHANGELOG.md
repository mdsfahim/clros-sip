# Changelog

All notable changes to **CLros Sip** are documented in this file.
The GitHub Release workflow automatically pulls the matching version section below as Release Highlights and appends the git commit changelog.

## [1.0.5]

### Highlights
- **Default Dialer + Multi-Account SIP UDP Calling:** Full Android Default Phone Dialer integration with dual SIM + up to 3 SIP UDP accounts, plus an in-app Calling Mode switcher in Settings.
- **Room-Backed Recent Calls Tab:** Reactive call history with resolved contact names, timestamps, outgoing/incoming/missed direction icons, filter tabs (`All`, `Missed`, `Incoming`, `Outgoing`), and date section headers.
- **SIP Contact Management UI:** Save, edit, favorite, and delete SIP contacts stored in Room, with a one-tap **Quick Call** button and card overflow menu plus edit/delete controls in Contact Details.
- **Dialpad Swipe-Up SIP Call Pill & 3-Account Dial Popup:** Smooth vertical swipe-up on the dialpad call button showing **Add Account** (0 accounts), 1 block (1 account), 2 side-by-side blocks (2 accounts), or 1 unified block opening a centered **3-Account Dial Popup** with Cancel.
- **Horizontal Tab Swipe Navigation:** Swipe left/right smoothly between **Recent Calls** and **Contacts** tabs.
- **T9 Smart Keypad Search:** Instant live contact and recent-call suggestions with highlighted matches as you type on the dialpad.
- **Enhanced Active Call Experience:** Real-time `MM:SS` call duration pill in the top header, color-coded Mute & Hold controls with top status pills, Speaker toggle, in-call recording & playback, and live VoIP network quality signal indicator with tap-for-details diagnostics.
- **Automated GitHub Releases:** Automatic Release APK builds, SHA-256 checksums, and changelog publishing on `v*` tags or manual workflow dispatch.
- **Security & Permission Hardening:** Stripped 9 unused and third-party SDK-injected permissions from the merged manifest, made the Floating Call Overlay explicitly opt-in and tap-safe (no status-bar overlap, obscured-touch filtering, strict active-call-only lifecycle), enforced complete SIM feature isolation in Only SIP mode, sanitized incoming `tel:` links, and enabled R8 release code and resource shrinking.
