package ar.west.conecta2

import android.content.Context
import android.media.AudioManager
import okhttp3.*
import org.json.JSONObject
import org.webrtc.*
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

/** Mesh voice client: one WebRTC audio PeerConnection per other participant (maximum four). */
class WebRtcRoomClient(
    private val context: Context,
    private val roomCode: String,
    private val signalingBase: String,
    private val onStatus: (String) -> Unit
) {
    private val peerId = UUID.randomUUID().toString().replace("-", "").take(20)
    private val http = OkHttpClient()
    private val peers = ConcurrentHashMap<String, Peer>()
    private var socket: WebSocket? = null
    private var factory: PeerConnectionFactory? = null
    private var audioSource: AudioSource? = null
    private var audioTrack: AudioTrack? = null
    private var muted = false
    private var closed = false
    private val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager

    private data class Peer(val pc: PeerConnection, var remoteDescriptionSet: Boolean = false, val pendingIce: MutableList<IceCandidate> = mutableListOf())

    fun connect() {
        if (closed) return
        initializeWebRtc()
        audioManager.mode = AudioManager.MODE_IN_COMMUNICATION
        audioManager.isSpeakerphoneOn = true
        val url = "${signalingBase.trimEnd('/')}?code=$roomCode&peer=$peerId"
        socket = http.newWebSocket(Request.Builder().url(url).build(), object : WebSocketListener() {
            override fun onOpen(webSocket: WebSocket, response: Response) { onStatus("Conectado al servidor. Entrando a $roomCode…") }
            override fun onMessage(webSocket: WebSocket, text: String) { handleSignal(JSONObject(text)) }
            override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) { onStatus("No se pudo conectar: ${t.localizedMessage ?: "red"}") }
            override fun onClosed(webSocket: WebSocket, code: Int, reason: String) { onStatus("Sala desconectada") }
        })
    }

    private fun initializeWebRtc() {
        if (factory != null) return
        PeerConnectionFactory.initialize(PeerConnectionFactory.InitializationOptions.builder(context).createInitializationOptions())
        val egl = EglBase.create()
        val encoder = DefaultVideoEncoderFactory(egl.eglBaseContext, true, true)
        val decoder = DefaultVideoDecoderFactory(egl.eglBaseContext)
        factory = PeerConnectionFactory.builder().setVideoEncoderFactory(encoder).setVideoDecoderFactory(decoder).createPeerConnectionFactory()
        val constraints = MediaConstraints().apply {
            mandatory.add(MediaConstraints.KeyValuePair("googEchoCancellation", "true"))
            mandatory.add(MediaConstraints.KeyValuePair("googNoiseSuppression", "true"))
            mandatory.add(MediaConstraints.KeyValuePair("googAutoGainControl", "true"))
        }
        audioSource = factory!!.createAudioSource(constraints)
        audioTrack = factory!!.createAudioTrack("conecta2-mic", audioSource)
        audioTrack?.setEnabled(true)
    }

    private fun handleSignal(message: JSONObject) {
        when (message.optString("type")) {
            "welcome" -> {
                val list = message.optJSONArray("peers") ?: return
                for (i in 0 until list.length()) {
                    val remote = list.optString(i)
                    if (peerId < remote) createPeer(remote, true)
                }
                onStatus("En sala $roomCode · ${list.length() + 1}/5 participantes")
            }
            "peer-joined" -> {
                val remote = message.optString("peer")
                if (remote.isNotBlank() && peerId < remote) createPeer(remote, true)
                onStatus("Un vecino se sumó a la sala")
            }
            "offer" -> {
                val remote = message.optString("from")
                val peer = createPeer(remote, false) ?: return
                val sdp = SessionDescription(SessionDescription.Type.OFFER, message.optString("sdp"))
                peer.pc.setRemoteDescription(SdpObserverAdapter(onSet = {
                    peer.remoteDescriptionSet = true
                    flushIce(peer)
                    peer.pc.createAnswer(object : SdpObserverAdapter(onCreate = { answer ->
                        peer.pc.setLocalDescription(SdpObserverAdapter(onSet = { send(JSONObject().put("type", "answer").put("to", remote).put("sdp", answer.description)) }), answer)
                    }), MediaConstraints())
                }), sdp)
            }
            "answer" -> {
                val peer = peers[message.optString("from")] ?: return
                val sdp = SessionDescription(SessionDescription.Type.ANSWER, message.optString("sdp"))
                peer.pc.setRemoteDescription(SdpObserverAdapter(onSet = { peer.remoteDescriptionSet = true; flushIce(peer) }), sdp)
            }
            "candidate" -> {
                val remote = message.optString("from")
                val peer = peers[remote] ?: createPeer(remote, false) ?: return
                val candidate = IceCandidate(message.optString("mid"), message.optInt("line"), message.optString("candidate"))
                if (peer.remoteDescriptionSet) peer.pc.addIceCandidate(candidate) else peer.pendingIce.add(candidate)
            }
            "peer-left" -> {
                val remote = message.optString("peer")
                peers.remove(remote)?.pc?.close()
                onStatus("Un vecino salió · ${peers.size + 1}/5")
            }
            "error" -> onStatus(message.optString("message", "Error de sala"))
        }
    }

    private fun createPeer(remote: String, makeOffer: Boolean): Peer? {
        peers[remote]?.let { return it }
        if (peers.size >= 4) return null
        val iceServers = listOf(PeerConnection.IceServer.builder("stun:stun.l.google.com:19302").createIceServer())
        val config = PeerConnection.RTCConfiguration(iceServers).apply {
            sdpSemantics = PeerConnection.SdpSemantics.UNIFIED_PLAN
            continualGatheringPolicy = PeerConnection.ContinualGatheringPolicy.GATHER_CONTINUALLY
        }
        val observer = object : PeerConnection.Observer {
            override fun onSignalingChange(state: PeerConnection.SignalingState) {}
            override fun onIceConnectionChange(state: PeerConnection.IceConnectionState) {
                if (state == PeerConnection.IceConnectionState.CONNECTED || state == PeerConnection.IceConnectionState.COMPLETED) onStatus("Audio conectado · ${peers.size + 1}/5")
                if (state == PeerConnection.IceConnectionState.FAILED) onStatus("La red no permitió conexión directa con un vecino")
            }
            override fun onIceConnectionReceivingChange(receiving: Boolean) {}
            override fun onIceGatheringChange(state: PeerConnection.IceGatheringState) {}
            override fun onIceCandidate(candidate: IceCandidate) {
                send(JSONObject().put("type", "candidate").put("to", remote).put("mid", candidate.sdpMid).put("line", candidate.sdpMLineIndex).put("candidate", candidate.sdp))
            }
            override fun onIceCandidatesRemoved(candidates: Array<out IceCandidate>) {}
            override fun onAddStream(stream: MediaStream) {}
            override fun onRemoveStream(stream: MediaStream) {}
            override fun onDataChannel(channel: DataChannel) {}
            override fun onRenegotiationNeeded() {}
            override fun onAddTrack(receiver: RtpReceiver, streams: Array<out MediaStream>) {}
            override fun onConnectionChange(state: PeerConnection.PeerConnectionState) {}
            override fun onTrack(transceiver: RtpTransceiver) {}
        }
        val pc = factory?.createPeerConnection(config, observer) ?: return null
        audioTrack?.let { pc.addTrack(it, listOf("conecta2-audio")) }
        val peer = Peer(pc)
        peers[remote] = peer
        if (makeOffer) {
            pc.createOffer(object : SdpObserverAdapter(onCreate = { offer ->
                pc.setLocalDescription(SdpObserverAdapter(onSet = { send(JSONObject().put("type", "offer").put("to", remote).put("sdp", offer.description)) }), offer)
            }), MediaConstraints())
        }
        return peer
    }

    private fun flushIce(peer: Peer) {
        synchronized(peer.pendingIce) {
            peer.pendingIce.forEach { peer.pc.addIceCandidate(it) }
            peer.pendingIce.clear()
        }
    }

    private fun send(json: JSONObject) { socket?.send(json.toString()) }

    fun setMuted(value: Boolean) {
        muted = value
        audioTrack?.setEnabled(!muted)
        onStatus(if (muted) "Micrófono silenciado" else "Micrófono activo")
    }

    fun disconnect() {
        closed = true
        send(JSONObject().put("type", "leave"))
        socket?.close(1000, "leave")
        peers.values.forEach { it.pc.close() }
        peers.clear()
        audioTrack?.dispose(); audioSource?.dispose(); factory?.dispose()
        audioTrack = null; audioSource = null; factory = null
        audioManager.mode = AudioManager.MODE_NORMAL
        audioManager.isSpeakerphoneOn = false
        onStatus("Desconectado")
    }
}

private open class SdpObserverAdapter(
    private val onCreate: (SessionDescription) -> Unit = {},
    private val onSet: () -> Unit = {}
) : SdpObserver {
    override fun onCreateSuccess(desc: SessionDescription) = onCreate(desc)
    override fun onSetSuccess() = onSet()
    override fun onCreateFailure(error: String) {}
    override fun onSetFailure(error: String) {}
}
