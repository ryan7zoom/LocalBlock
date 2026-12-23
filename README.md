# LocalBlock

Created this for my personal use cause I was tired of seeing every app blocker app with billions of options and toggles when all I needed was a simple app-picker and a block toggle. Add to that every app trying to track my usage habit and steal my data didn't help.

This is a local-only Android app blocker for staying focused. No accounts, no internet access, and no tracking. Unlike most popular apps of similar category, you can enable strict mode without turning on the normal blocker first. Good luck!

## What it does
- **Block apps on a timer** — Pick the apps you want to pause, choose a duration (`30m`, `1h`, `2h`, `5h`, or custom), and start a session.
- **Strict Mode** — Start a locked session independently with no Stop button until the timer runs out.
- **Silence notifications** — Automatically clears notifications from blocked apps while a session is active.
- **Usage Today** — Logs foreground app usage locally on your device so you can see where your time goes.
- **Light & Dark themes** — Follows your Android system theme automatically.

## Permissions used
- **Accessibility Service** — Detects when a blocked app is opened and records local app usage. Window content reading is disabled (`canRetrieveWindowContent="false"`).
- **Notification Listener** — Dismisses notifications from blocked apps during active sessions.

## Notes
- Strict Mode locks controls inside the app until the timer ends, though on standard Android devices Accessibility can still be toggled manually in System Settings.
- All data stays on your device in local `SharedPreferences`.
