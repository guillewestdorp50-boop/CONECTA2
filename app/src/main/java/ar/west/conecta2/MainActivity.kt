package ar.west.conecta2

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.view.ViewGroup
import android.widget.*
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat

class MainActivity : AppCompatActivity() {
    // Replace with the deployed Worker URL before producing a public test APK.
    private val signalingEndpoint = "wss://REEMPLAZAR-AL-DESPLEGAR/room"
    private lateinit var room: EditText
    private lateinit var status: TextView
    private lateinit var join: Button
    private lateinit var mute: Button
    private var client: WebRtcRoomClient? = null
    private var muted = false

    private val permission = registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) requestNotificationAndJoin() else status.text = "Conecta2 necesita permiso de micrófono para transmitir tu voz."
    }
    private val notificationPermission = registerForActivityResult(ActivityResultContracts.RequestPermission()) {
        joinRoom()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = android.graphics.Color.rgb(7, 18, 46)
        window.navigationBarColor = android.graphics.Color.rgb(7, 18, 46)
        val layout = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(28, 48, 28, 24); setBackgroundColor(0xFF07122E.toInt()) }
        fun text(value: String, size: Float, color: Int) = TextView(this).apply { text = value; textSize = size; setTextColor(color); setPadding(0, 8, 0, 8) }
        layout.addView(text("CONECTA2", 32f, 0xFF42D9FF.toInt()))
        layout.addView(text("La voz del grupo, estés donde estés.", 16f, 0xFFE6F3FF.toInt()))
        room = EditText(this).apply { hint = "Código de sala (5 a 12 letras/números)"; setSingleLine(true); setTextColor(-1); setHintTextColor(0xFF9AAAC4.toInt()); filters = arrayOf(android.text.InputFilter.LengthFilter(12)) }
        layout.addView(room, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        join = Button(this).apply { text = "ENTRAR A LA SALA"; setOnClickListener { checkMicAndJoin() } }
        layout.addView(join)
        mute = Button(this).apply { text = "SILENCIAR MICRÓFONO"; isEnabled = false; setOnClickListener { muted = !muted; client?.setMuted(muted); text = if (muted) "ACTIVAR MICRÓFONO" else "SILENCIAR MICRÓFONO" } }
        layout.addView(mute)
        val leave = Button(this).apply { text = "SALIR DE LA SALA"; setOnClickListener { leaveRoom() } }
        layout.addView(leave)
        status = text("Hasta 5 vecinos · audio directo entre teléfonos", 14f, 0xFFB8C9E5.toInt())
        layout.addView(status)
        setContentView(layout)
    }

    private fun checkMicAndJoin() {
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) requestNotificationAndJoin()
        else permission.launch(Manifest.permission.RECORD_AUDIO)
    }

    private fun requestNotificationAndJoin() {
        if (Build.VERSION.SDK_INT >= 33 && ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else joinRoom()
    }

    private fun joinRoom() {
        val code = room.text.toString().trim().uppercase()
        if (!code.matches(Regex("[A-Z0-9]{5,12}"))) { status.text = "El código debe tener entre 5 y 12 letras o números."; return }
        if (signalingEndpoint.contains("REEMPLAZAR-AL-DESPLEGAR")) { status.text = "La app está lista, pero falta publicar el servidor de salas y configurar su dirección."; return }
        val service = Intent(this, VoiceService::class.java)
        ContextCompat.startForegroundService(this, service)
        client?.disconnect()
        client = WebRtcRoomClient(this, code, signalingEndpoint) { message -> runOnUiThread { status.text = message } }
        client?.connect()
        join.isEnabled = false
        mute.isEnabled = true
    }

    private fun leaveRoom() {
        client?.disconnect(); client = null
        stopService(Intent(this, VoiceService::class.java))
        join.isEnabled = true; mute.isEnabled = false; muted = false; mute.text = "SILENCIAR MICRÓFONO"
    }

    override fun onDestroy() { leaveRoom(); super.onDestroy() }
}
