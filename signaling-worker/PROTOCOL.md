# Signaling protocol

WebSocket: `/room?code=ROOMCODE&peer=PEERID`

Server messages:
- `welcome { self, peers, max }`
- `peer-joined { peer }`
- `peer-left { peer }`

Client messages (forwarded only to `to` peer):
- `offer { to, sdp }`
- `answer { to, sdp }`
- `candidate { to, mid, line, candidate }`
- `leave`

The server injects `from` on forwarded messages. Audio is exclusively exchanged by WebRTC peer connections; no audio payload is accepted by the signaling protocol.
