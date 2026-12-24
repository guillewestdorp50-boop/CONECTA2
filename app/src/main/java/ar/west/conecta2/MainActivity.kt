package ar.west.conecta2

import android.Manifest
import android.animation.ObjectAnimator
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.*
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat

class MainActivity : AppCompatActivity() {
    private val signalingEndpoint = "wss://conecta2-signaling.onrender.com/room"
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
        window.statusBarColor = Color.rgb(5, 10, 27)
        window.navigationBarColor = Color.rgb(5, 10, 27)
        window.decorView.systemUiVisibility = 0

        val page = ScrollView(this).apply {
            isFillViewport = true
            setBackgroundColor(Color.rgb(5, 10, 27))
        }
        val layout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(24), dp(30), dp(24), dp(28))
            background = GradientDrawable(
                GradientDrawable.Orientation.TOP_BOTTOM,
                intArrayOf(Color.rgb(8, 20, 45), Color.rgb(5, 10, 27), Color.rgb(3, 8, 20))
            )
        }

        val eyebrow = label("CONEXIÓN DE VOZ · EN TIEMPO REAL", 10f, 0xFF65E8FF.toInt(), true).apply {
            letterSpacing = 0.18f
        }
        layout.addView(eyebrow)

        val brand = label("CONECTA2", 34f, Color.WHITE, true).apply {
            letterSpacing = 0.08f
            setPadding(0, dp(8), 0, 0)
        }
        layout.addView(brand)

        val subtitle = label("Tu grupo, en la misma frecuencia.", 15f, 0xFFB9CBE5.toInt(), false)
        layout.addView(subtitle)

        val signalCard = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(dp(18), dp(18), dp(18), dp(18))
            background = panelBackground(0xFF0B1B38.toInt(), 0xFF16466A.toInt(), 22)
        }
        val signalTitle = label("FRECUENCIA CONECTA2", 10f, 0xFF8BAACB.toInt(), true).apply {
            letterSpacing = 0.16f
        }
        signalCard.addView(signalTitle)
        val spectrum = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER or Gravity.BOTTOM
            setPadding(0, dp(18), 0, dp(10))
            minimumHeight = dp(62)
        }
        val heights = intArrayOf(14, 24, 18, 34, 25, 42, 30, 20, 38, 48, 28, 40, 22, 34, 16, 29, 43, 24, 36, 18, 30, 45, 25, 16)
        heights.forEachIndexed { index, height ->
            val bar = View(this).apply {
                background = GradientDrawable(
                    GradientDrawable.Orientation.TOP_BOTTOM,
                    intArrayOf(0xFF67F5FF.toInt(), 0xFF168DFF.toInt())
                ).also { it.cornerRadius = dp(4).toFloat() }
                pivotY = dp(height).toFloat()
                alpha = 0.72f + (index % 3) * 0.12f
            }
            val params = LinearLayout.LayoutParams(dp(4), dp(height)).apply {
                leftMargin = dp(3)
                rightMargin = dp(3)
            }
            spectrum.addView(bar, params)
            ObjectAnimator.ofFloat(bar, View.SCALE_Y, 0.42f, 1f).apply {
                duration = 520L + (index % 5) * 110L
                startDelay = index * 38L
                repeatMode = ObjectAnimator.REVERSE
                repeatCount = ObjectAnimator.INFINITE
                start()
            }
        }
        signalCard.addView(spectrum)
        signalCard.addView(label("●  RED LISTA PARA CONECTAR", 11f, 0xFF65E69A.toInt(), true))
        val signalParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
            topMargin = dp(26)
            bottomMargin = dp(22)
        }
        layout.addView(signalCard, signalParams)

        val roomCard = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(18), dp(20), dp(18), dp(18))
            background = panelBackground(0xFF0A1730.toInt(), 0xFF173653.toInt(), 20)
        }
        roomCard.addView(label("ENTRAR A UNA SALA", 13f, Color.WHITE, true))
        roomCard.addView(label("Compartí el código con hasta cuatro personas más.", 12f, 0xFF9CB2D0.toInt(), false).apply {
            setPadding(0, dp(5), 0, dp(14))
        })

        room = EditText(this).apply {
            hint = "Código de sala (5 a 12 caracteres)"
            setSingleLine(true)
            textSize = 15f
            setTextColor(Color.WHITE)
            setHintTextColor(0xFF7890B0.toInt())
            letterSpacing = 0.04f
            inputType = android.text.InputType.TYPE_CLASS_TEXT or android.text.InputType.TYPE_TEXT_FLAG_CAP_CHARACTERS
            filters = arrayOf(android.text.InputFilter.LengthFilter(12))
            setPadding(dp(16), dp(14), dp(16), dp(14))
            background = panelBackground(0xFF071225.toInt(), 0xFF245477.toInt(), 14)
        }
        roomCard.addView(room, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(54)))

        join = Button(this).apply {
            text = "ENTRAR A LA SALA  →"
            isAllCaps = false
            textSize = 14f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(0xFF03111F.toInt())
            background = GradientDrawable(
                GradientDrawable.Orientation.LEFT_RIGHT,
                intArrayOf(0xFF62F0F2.toInt(), 0xFF37B9FF.toInt())
            ).also { it.cornerRadius = dp(14).toFloat() }
            elevation = dp(2).toFloat()
            setOnClickListener { checkMicAndJoin() }
        }
        roomCard.addView(join, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(54)).apply {
            topMargin = dp(14)
        })
        layout.addView(roomCard)

        val controlsTitle = label("CONTROLES DE VOZ", 11f, 0xFF8BAACB.toInt(), true).apply {
            letterSpacing = 0.16f
            setPadding(dp(2), dp(24), 0, dp(10))
        }
        layout.addView(controlsTitle)

        val controls = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        mute = Button(this).apply {
            text = "SILENCIAR MICRÓFONO"
            isAllCaps = false
            textSize = 12f
            setTextColor(Color.WHITE)
            isEnabled = false
            background = panelBackground(0xFF102541.toInt(), 0xFF245477.toInt(), 14)
            setOnClickListener {
                muted = !muted
                client?.setMuted(muted)
                text = if (muted) "ACTIVAR MICRÓFONO" else "SILENCIAR MICRÓFONO"
            }
        }
        controls.addView(mute, LinearLayout.LayoutParams(0, dp(52), 1f).apply { rightMargin = dp(6) })

        val leave = Button(this).apply {
            text = "SALIR DE LA SALA"
            isAllCaps = false
            textSize = 12f
            setTextColor(0xFFFFA6B4.toInt())
            background = panelBackground(0xFF211626.toInt(), 0xFF684052.toInt(), 14)
            setOnClickListener { leaveRoom() }
        }
        controls.addView(leave, LinearLayout.LayoutParams(0, dp(52), 1f).apply { leftMargin = dp(6) })
        layout.addView(controls)

        val statusCard = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(14), dp(16), dp(14))
            background = panelBackground(0xFF09162B.toInt(), 0xFF183650.toInt(), 14)
        }
        statusCard.addView(label("ESTADO DEL SISTEMA", 9f, 0xFF6E91B7.toInt(), true).apply {
            letterSpacing = 0.15f
        })
        status = label("Hasta 5 participantes · audio directo entre teléfonos", 12f, 0xFFB9CBE5.toInt(), false).apply {
            setPadding(0, dp(7), 0, 0)
        }
        statusCard.addView(status)
        layout.addView(statusCard, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
            topMargin = dp(18)
        })

        layout.addView(label("CONECTA2  /  TU VOZ, TU GRUPO", 9f, 0xFF526C8B.toInt(), true).apply {
            gravity = Gravity.CENTER
            letterSpacing = 0.12f
            setPadding(0, dp(24), 0, 0)
        })

        page.addView(layout)
        setContentView(page)
    }

    private fun label(value: String, size: Float, color: Int, bold: Boolean): TextView =
        TextView(this).apply {
            text = value
            textSize = size
            setTextColor(color)
            typeface = if (bold) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
            setPadding(0, dp(3), 0, dp(3))
        }

    private fun panelBackground(fill: Int, stroke: Int, radius: Int): GradientDrawable =
        GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = dp(radius).toFloat()
            setColor(fill)
            setStroke(dp(1), stroke)
        }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()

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
