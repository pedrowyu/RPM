# Game Bridge (experimental)

Local protocol for games that deliberately integrate RPM. Existing commercial games are not assumed to support it. Enable Deep Presence and Game Bridge, explicitly select the game, then start automatic detection.

Bind with BIND_AUTO_CREATE to package com.rpm.mobile, service com.pedrowyu.rpm.service.GamePresenceBridgeService, action com.rpm.mobile.GAME_PRESENCE_V1. Android 11+ clients should declare RPM in their manifest queries. Use Android Messenger with the returned binder.

Message.what: 1 = update, 2 = clear. Bundle:
- package: own applicationId (required)
- map, mode, phase: optional strings, 60 displayed characters each
- current, total: optional Int, 0 <= current <= total <= 1000000
- session: optional local match nonce, 1–64 letters/digits/_/-

Send real public data every 10 seconds while playing, clear on exit. Expires after 30 seconds. The session nonce resets the timer when changed. Never send chat, private IDs, credentials or personal data. The service verifies caller UID and selected package; no read API or account access.

Example after binding (variables represent actual game state):

```kotlin
val endpoint = android.os.Messenger(binder)
val msg = android.os.Message.obtain(null, 1).apply {
    data = android.os.Bundle().apply {
        putString("package", context.packageName)
        putString("map", currentMap)
        putString("mode", currentMode)
        putInt("current", completedRounds)
        putInt("total", totalRounds)
        putString("session", localMatchNonce)
    }
}
endpoint.send(msg)
```

Handle RemoteException and unbind on exit.
