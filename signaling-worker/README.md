# Conecta2 signaling worker

This Worker coordinates room presence and forwards WebRTC SDP/ICE signaling only. It never receives or relays audio. Durable Object WebSocket hibernation is used for room sockets.

## Deploy

1. `npm install`
2. `npx wrangler login`
3. `npm run typecheck`
4. `npm run dev`
5. `npm run deploy`

After deploy, set the resulting `wss://.../room?code=ROOM&peer=RANDOM_ID` endpoint in the Android app configuration.

Room code: 5-12 uppercase alphanumeric characters. Peer ID: 8-48 URL-safe characters. Hard cap: 5 participants. Anyone who knows the room code can join; use randomly generated codes and do not publish them. Add expiring invite tokens before public release.
