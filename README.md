# Conecta2 — Android voice mesh

Independent Android project for a small voice room (target: 5 participants).

## Included in this repository
- Kotlin Android app shell with room-code entry, join/leave, mute control and microphone permission request.
- WebRTC mesh client source: one audio PeerConnection per remote participant (maximum four), Opus/WebRTC audio path, STUN discovery, SDP/ICE exchange.
- Cloudflare Durable Object signaling Worker source: room presence, 5-user cap, peer join/leave and targeted SDP/ICE forwarding. The Worker does not handle audio.
- Android foreground microphone service and launcher icon assets.

## Status: source published; service not deployed; APK not built
The Worker endpoint remains a placeholder in `MainActivity.kt` until the signaling Worker is deployed. This environment has no Android SDK/Gradle build environment, so no APK has been compiled or tested. Real-device tests across separate Wi-Fi networks, background/game audio coexistence, and restrictive NATs remain pending.

Direct P2P cannot be guaranteed on every network. This MVP has no paid TURN fallback and will not create paid relay charges.

Before public distribution, add expiring invite tokens, abuse controls, a privacy notice, and verify Android 14+ foreground-service behavior on target phones.

## Build
Open this folder in Android Studio (SDK 35), sync Gradle, then assemble the `app` debug variant. WebRTC Android dependency: `io.getstream:stream-webrtc-android:1.3.10`.

## Signaling Worker
See `signaling-worker/README.md`. Run `npm install`, `npm run typecheck`, then deploy with Wrangler after logging in to Cloudflare. Replace `wss://REEMPLAZAR-AL-DESPLEGAR/room` in `MainActivity.kt` with the deployed URL.

## Important Android audio limitation
Android may prioritize another app that captures the microphone (for example, in-game voice chat). Simultaneous capture by Conecta2 and a game is device/game dependent and is not promised by this MVP.
