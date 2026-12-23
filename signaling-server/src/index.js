import http from "node:http";
import { WebSocketServer, WebSocket } from "ws";

const PORT = Number(process.env.PORT || 10000);
const rooms = new Map();
const server = http.createServer((req,res) => {
  if (req.url === "/health") {
    res.writeHead(200, {"content-type":"application/json"});
    return res.end(JSON.stringify({app:"Conecta2",status:"ok",audio:"peer-to-peer",maxParticipants:5}));
  }
  res.writeHead(200, {"content-type":"text/plain"});
  res.end("Conecta2 signaling server");
});
const wss = new WebSocketServer({noServer:true, maxPayload:96_000});
server.on("upgrade",(req,socket,head) => {
  const url = new URL(req.url,"http://localhost");
  if (url.pathname !== "/room") { socket.destroy(); return; }
  const code = (url.searchParams.get("code") || "").toUpperCase();
  const peer = url.searchParams.get("peer") || "";
  if (!/^[A-Z0-9]{5,12}$/.test(code) || !/^[A-Za-z0-9_-]{8,48}$/.test(peer)) {
    socket.write("HTTP/1.1 400 Bad Request\r\n\r\n"); socket.destroy(); return;
  }
  const room = rooms.get(code) || new Map();
  if (room.has(peer) || room.size >= 5) {
    socket.write("HTTP/1.1 409 Conflict\r\n\r\n"); socket.destroy(); return;
  }
  wss.handleUpgrade(req,socket,head,ws => {
    ws.roomCode=code; ws.peerId=peer; rooms.set(code,room); room.set(peer,ws);
    ws.send(JSON.stringify({type:"welcome",self:peer,peers:[...room.keys()].filter(id=>id!==peer),max:5}));
    broadcast(room,{type:"peer-joined",peer},ws);
    wss.emit("connection",ws,req);
  });
});
function broadcast(room,message,except=null) {
  const payload=JSON.stringify(message);
  for (const ws of room.values()) if (ws!==except && ws.readyState===WebSocket.OPEN) ws.send(payload);
}
wss.on("connection",ws => {
  ws.on("message",raw => {
    if (raw.length>96_000) return;
    let msg; try { msg=JSON.parse(raw.toString()); } catch { return; }
    if (!["offer","answer","candidate","leave"].includes(msg.type)) return;
    const room=rooms.get(ws.roomCode); if (!room) return;
    if (msg.type==="leave") { ws.close(1000,"left"); return; }
    if (typeof msg.to!=="string" || msg.to===ws.peerId) return;
    const target=room.get(msg.to);
    if (target?.readyState===WebSocket.OPEN) target.send(JSON.stringify({...msg,from:ws.peerId}));
  });
  ws.on("close",() => {
    const room=rooms.get(ws.roomCode); if (!room) return;
    room.delete(ws.peerId);
    broadcast(room,{type:"peer-left",peer:ws.peerId});
    if (!room.size) rooms.delete(ws.roomCode);
  });
});
server.listen(PORT,"0.0.0.0",()=>console.log(`Conecta2 signaling listening on ${PORT}`));
