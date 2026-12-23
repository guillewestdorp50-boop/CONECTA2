# Conecta2 signaling (Render)

Free Render web service. It only exchanges room presence and WebRTC SDP/ICE messages; audio remains peer-to-peer between Android devices.

- Health: GET /health
- WebSocket: /room?code=ABCDE&peer=uniquePeerId
- Room limit: 5 peers
- No database, no Cloudflare, no Supabase, no paid relay.
- Free Render instances may sleep when idle; the first connection after sleep can be delayed.
- Direct P2P can fail on restrictive NATs because this build has no TURN relay.

Deploy this repository on Render using the root render.yaml Blueprint. The generated host is then inserted into the Android app's signaling endpoint.
