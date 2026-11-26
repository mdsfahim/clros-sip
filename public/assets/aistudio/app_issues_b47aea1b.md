# CLros Sip — Issues

## 1. Install / Compatibility
- **Android 15 / ColorOS 15:** app not installed.
- Check this issue on **Android 10–17** and other OSs: **ColorOS, realme UI, One UI, MIUI, HyperOS**, etc.
- **Android 11 & 13:** install successful.
- Installing an update over a previous version shows **“App not installed”**; must uninstall first, then install. Is this expected?

## 2. SIP Account Notification
- On SIP registration, show account name + status icon.
- **1 account:** `CLros Sip • <account name> (<status>)`  
  `Account username • server address`
- **Multiple accounts:** header `CLros Sip • <N> account(s) • <server>` only if all accounts use the same server; body `(<name+icon>)•(<name+icon>)...`
- If servers differ, **do not show server address**.
- Status icons (**no emoji**):
  - Green dot = online
  - Red no-internet sign = offline
  - Red single cut = registration failed
  - Yellow pause = paused
- Fit compactly in notification; shrink long names to fit properly.

## 3. Incoming Call
- Show banner/popup if enabled.
- **Swipe up must NOT silence ringtone**; silence only via volume/power buttons as system supports.
- Add a **silent/mute button** on full-screen incoming-call screen, centered above **Decline / Receive / Message**.
- **Ringtone bug:** when a notification arrives, ringtone volume reduces/ducks. Calls are primary; notification sounds must not interrupt the ringtone.

## 4. Background / Battery
- SIP account goes offline when app is closed, but notification still shows registered. fix it.
- Use optimized background SIP registration without unnecessary battery/network use.

## 5. active call screen
- open the dialpad
- speaker, call end, dialpad button hides from the screen
- i can't close the dialpad. they should shink , small size not totaly remove.
- when open the dialpad , the call timer move to right side of the status pill .it create more space for dialpad.
- close , return back.
- make the screen ui compact.

**bump version '1.1.2.1-test'**