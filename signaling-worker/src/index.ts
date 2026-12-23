import { DurableObject } from "cloudflare:workers";

interface Env { ROOMS: DurableObjectNamespace<Room> }
type Signal = { type: string; from?: string; to?: string; sdp?: RTCSessionDescriptionInit; candidate?: RTCIceCandidateInit };

export default {
  async fetch(request: Request, env: Env): Promise<Response> {
    const url = new URL(request.url);
    if (url.pathname === "/health") return Response.json({ app: "Conecta2", status: "ok", audio: "peer-to-peer" });
    if (url.pathname !== "/room" || request.headers.get("Upgrade")?.toLowerCase() !== "websocket") {
      return new Response("Conecta2 signaling. Use /room?code=ROOM&peer=ID", { status: 426 });
    }
    const code = (url.searchParams.get("code") ?? "").toUpperCase();
    const peer = url.searchParams.get("peer") ?? "";
    if (!/^[A-Z0-9]{5,12}$/.test(code) || !/^[A-Za-z0-9_-]{8,48}$/.test(peer)) {
      return new Response("Invalid room or peer", { status: 400 });
    }
    const id = env.ROOMS.idFromName(code);
    return env.ROOMS.get(id).fetch(request);
  }
};

export class Room extends DurableObject<Env> {
  async fetch(request: Request): Promise<Response> {
    const url = new URL(request.url);
    const code = (url.searchParams.get("code") ?? "").toUpperCase();
    const peer = url.searchParams.get("peer") ?? "";
    if (request.headers.get("Upgrade")?.toLowerCase() !== "websocket") return new Response("WebSocket required", { status: 426 });
    const sockets = this.ctx.getWebSockets();
    const current = sockets.map(ws => ws.deserializeAttachment() as { peer: string; room: string } | null).filter(Boolean) as { peer: string; room: string }[];
    if (current.some(x => x.peer === peer)) return new Response("Peer already connected", { status: 409 });
    if (current.length >= 5) return new Response("Room full (5 participants maximum)", { status: 409 });
    const pair = new WebSocketPair();
    const [client, server] = Object.values(pair);
    this.ctx.acceptWebSocket(server, [code]);
    server.serializeAttachment({ peer, room: code });
    server.send(JSON.stringify({ type: "welcome", self: peer, peers: current.map(x => x.peer), max: 5 }));
    this.broadcast({ type: "peer-joined", peer }, server);
    return new Response(null, { status: 101, webSocket: client });
  }

  webSocketMessage(ws: WebSocket, raw: string | ArrayBuffer): void {
    if (typeof raw !== "string" || raw.length > 96_000) return;
    let msg: Signal;
    try { msg = JSON.parse(raw) as Signal; } catch { return; }
    const own = ws.deserializeAttachment() as { peer: string; room: string } | null;
    if (!own || !["offer", "answer", "candidate", "leave"].includes(msg.type)) return;
    if (msg.type === "leave") { ws.close(1000, "left"); return; }
    if (!msg.to || msg.to === own.peer) return;
    const target = this.ctx.getWebSockets().find(sock => {
      const data = sock.deserializeAttachment() as { peer: string } | null;
      return data?.peer === msg.to;
    });
    if (!target) return;
    target.send(JSON.stringify({ ...msg, from: own.peer }));
  }

  webSocketClose(ws: WebSocket): void {
    const own = ws.deserializeAttachment() as { peer: string } | null;
    if (own) this.broadcast({ type: "peer-left", peer: own.peer }, ws);
  }

  webSocketError(ws: WebSocket): void {
    const own = ws.deserializeAttachment() as { peer: string } | null;
    if (own) this.broadcast({ type: "peer-left", peer: own.peer }, ws);
  }

  private broadcast(message: object, except?: WebSocket): void {
    const payload = JSON.stringify(message);
    for (const socket of this.ctx.getWebSockets()) {
      if (socket !== except && socket.readyState === WebSocket.OPEN) socket.send(payload);
    }
  }
}
