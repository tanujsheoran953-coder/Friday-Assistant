package com.friday.assistant

import android.Manifest
import android.animation.ObjectAnimator
import android.animation.PropertyValuesHolder
import android.animation.ValueAnimator
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.provider.Settings
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.view.View
import android.view.inputmethod.EditorInfo
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import android.widget.ToggleButton
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.widget.AppCompatButton
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import java.util.Locale

class MainActivity : AppCompatActivity(), TextToSpeech.OnInitListener {

    private lateinit var tvTelemetry: TextView
    private lateinit var tvStatus: TextView
    private lateinit var tvOrbIcon: TextView
    private lateinit var arcOuterRing: View
    private lateinit var arcInnerCore: View
    private lateinit var arcContainer: FrameLayout
    private lateinit var toggleWakeMode: ToggleButton
    private lateinit var toggleFloating: ToggleButton
    private lateinit var btnLang: AppCompatButton
    private lateinit var btnPermissions: AppCompatButton
    private lateinit var chipContainer: LinearLayout
    private lateinit var rvChat: RecyclerView
    private lateinit var etCommand: EditText
    private lateinit var btnSend: AppCompatButton

    private lateinit var chatAdapter: ChatAdapter
    private lateinit var localMemory: LocalMemory
    private lateinit var deviceActions: DeviceActions
    private lateinit var commandProcessor: CommandProcessor

    private var tts: TextToSpeech? = null
    private var speechRecognizer: SpeechRecognizer? = null
    private var pulseAnimator: ObjectAnimator? = null
    private val mainHandler = Handler(Looper.getMainLooper())

    private var isListening = false
    private var isSpeaking = false
    private var isWakeModeEnabled = false
    private var waitingForFollowUpCommand = false
    private var currentLang = "en-IN"

    private val telemetryRunnable = object : Runnable {
        override fun run() {
            tvTelemetry.text = deviceActions.getTelemetryLine()
            mainHandler.postDelayed(this, 4000L)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        bindViews()
        localMemory = LocalMemory(this)
        deviceActions = DeviceActions(this)
        commandProcessor = CommandProcessor(this, deviceActions, localMemory)

        setupRecyclerView()
        setupDemoChips()
        setupListeners()
        initTts()
        initSpeechRecognizer()
        startIdlePulse()

        requestCorePermissionsIfNeeded()

        addFridayMessage(
            "F.R.I.D.A.Y. v1.0 Online. 100% Independent Offline Core ready hai, ${localMemory.getBossName()}! Core par tap karo ya WAKE MODE on karke 'Friday' bolo.",
            "SYSTEM"
        )

        handleAutoListenIntent(intent)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleAutoListenIntent(intent)
    }

    private fun handleAutoListenIntent(intent: Intent?) {
        if (intent?.getBooleanExtra("auto_listen", false) == true) {
            mainHandler.postDelayed({ startListening(manualTrigger = true) }, 300L)
        }
    }

    private fun bindViews() {
        tvTelemetry = findViewById(R.id.tvTelemetry)
        tvStatus = findViewById(R.id.tvStatus)
        tvOrbIcon = findViewById(R.id.tvOrbIcon)
        arcOuterRing = findViewById(R.id.arcOuterRing)
        arcInnerCore = findViewById(R.id.arcInnerCore)
        arcContainer = findViewById(R.id.arcReactorContainer)
        toggleWakeMode = findViewById(R.id.toggleWakeMode)
        toggleFloating = findViewById(R.id.toggleFloating)
        btnLang = findViewById(R.id.btnLang)
        btnPermissions = findViewById(R.id.btnPermissions)
        chipContainer = findViewById(R.id.chipContainer)
        rvChat = findViewById(R.id.rvChat)
        etCommand = findViewById(R.id.etCommand)
        btnSend = findViewById(R.id.btnSend)
    }

    private fun setupRecyclerView() {
        chatAdapter = ChatAdapter(mutableListOf())
        rvChat.layoutManager = LinearLayoutManager(this).apply { stackFromEnd = true }
        rvChat.adapter = chatAdapter
    }

    private fun setupDemoChips() {
        val demos = listOf(
            "Intro do",
            "System status",
            "Torch on karo",
            "Torch band karo",
            "Time kya hai",
            "Volume 50%",
            "Joke sunao",
            "Shayari sunao",
            "YouTube kholo"
        )
        for (cmd in demos) {
            val btn = AppCompatButton(this).apply {
                text = cmd
                isAllCaps = false
                textSize = 12f
                setTextColor(ContextCompat.getColor(this@MainActivity, R.color.cyan_glow))
                setBackgroundResource(R.drawable.bg_chip)
                setPadding(28, 8, 28, 8)
                val lp = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                    92
                ).apply { marginEnd = 14 }
                layoutParams = lp
                setOnClickListener { executeUserCommand(cmd) }
            }
            chipContainer.addView(btn)
        }
    }

    private fun setupListeners() {
        arcContainer.setOnClickListener {
            if (isSpeaking) {
                tts?.stop()
                isSpeaking = false
            }
            if (isListening) {
                stopListening()
            } else {
                startListening(manualTrigger = true)
            }
        }

        btnSend.setOnClickListener { submitTypedCommand() }
        etCommand.setOnEditorActionListener { _, actionId, _ ->
            if (actionId == EditorInfo.IME_ACTION_SEND) {
                submitTypedCommand()
                true
            } else {
                false
            }
        }

        toggleWakeMode.setOnCheckedChangeListener { _, isChecked ->
            isWakeModeEnabled = isChecked
            waitingForFollowUpCommand = false
            if (isChecked) {
                tvStatus.text = "WAKE MODE ACTIVE — SAY 'FRIDAY ...'"
                startListening(manualTrigger = false)
            } else {
                stopListening()
                tvStatus.text = "STANDBY — TAP CORE TO SPEAK"
            }
        }

        toggleFloating.isChecked = FloatingOverlayService.isRunning
        toggleFloating.setOnCheckedChangeListener { _, isChecked ->
            if (isChecked) {
                if (!Settings.canDrawOverlays(this)) {
                    toggleFloating.isChecked = false
                    val intent = Intent(
                        Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                        Uri.parse("package:$packageName")
                    )
                    startActivity(intent)
                    Toast.makeText(this, "Display over other apps allow karo", Toast.LENGTH_LONG).show()
                } else {
                    startService(Intent(this, FloatingOverlayService::class.java))
                    Toast.makeText(this, "Floating F.R.I.D.A.Y. Orb active!", Toast.LENGTH_SHORT).show()
                }
            } else {
                stopService(Intent(this, FloatingOverlayService::class.java))
            }
        }

        btnLang.setOnClickListener {
            currentLang = if (currentLang == "en-IN") "hi-IN" else "en-IN"
            btnLang.text = currentLang.uppercase(Locale.US)
            Toast.makeText(
                this,
                if (currentLang == "en-IN") "Mode: Hinglish / Indian English" else "Mode: Pure Hindi",
                Toast.LENGTH_SHORT
            ).show()
        }

        btnPermissions.setOnClickListener { showPermissionsCenter() }
    }

    private fun submitTypedCommand() {
        val txt = etCommand.text.toString().trim()
        if (txt.isEmpty()) return
        etCommand.text.clear()
        executeUserCommand(txt)
    }

    private fun showPermissionsCenter() {
        val accStatus = if (FridayAccessibilityService.isConnected()) "ON" else "OFF"
        val ovStatus = if (Settings.canDrawOverlays(this)) "ON" else "OFF"
        val wsStatus = if (Settings.System.canWrite(this)) "ON" else "OFF"

        val items = arrayOf(
            "1. Grant Mic, Contacts, Call & Camera Permissions",
            "2. Screen Control Accessibility [$accStatus]",
            "3. Floating Orb Overlay Permission [$ovStatus]",
            "4. Brightness / Write Settings [$wsStatus]"
        )

        AlertDialog.Builder(this)
            .setTitle("F.R.I.D.A.Y. Access Control")
            .setItems(items) { _, which ->
                when (which) {
                    0 -> requestCorePermissionsIfNeeded(forceAsk = true)
                    1 -> startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
                    2 -> startActivity(
                        Intent(
                            Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                            Uri.parse("package:$packageName")
                        )
                    )
                    3 -> startActivity(
                        Intent(
                            Settings.ACTION_MANAGE_WRITE_SETTINGS,
                            Uri.parse("package:$packageName")
                        )
                    )
                }
            }
            .setPositiveButton("Close", null)
            .show()
    }

    private fun requestCorePermissionsIfNeeded(forceAsk: Boolean = false) {
        val perms = mutableListOf(
            Manifest.permission.RECORD_AUDIO,
            Manifest.permission.CALL_PHONE,
            Manifest.permission.READ_CONTACTS,
            Manifest.permission.CAMERA
        )
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            perms.add(Manifest.permission.POST_NOTIFICATIONS)
        }
        val missing = perms.filter {
            ContextCompat.checkSelfPermission(this, it) != PackageManager.PERMISSION_GRANTED
        }
        if (missing.isNotEmpty()) {
            ActivityCompat.requestPermissions(this, missing.toTypedArray(), 200)
        } else if (forceAsk) {
            Toast.makeText(this, "Saari basic permissions already granted hain!", Toast.LENGTH_SHORT).show()
        }
    }

    private fun initTts() {
        tts = TextToSpeech(this, this)
    }

    override fun onInit(status: Int) {
        if (status == TextToSpeech.SUCCESS) {
            val res = tts?.setLanguage(Locale("en", "IN"))
            if (res == TextToSpeech.LANG_MISSING_DATA || res == TextToSpeech.LANG_NOT_SUPPORTED) {
                tts?.setLanguage(Locale.US)
            }
            tts?.setPitch(1.05f)
            tts?.setSpeechRate(1.12f)
            tts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                override fun onStart(utteranceId: String?) {
                    isSpeaking = true
                }

                override fun onDone(utteranceId: String?) {
                    isSpeaking = false
                    mainHandler.post {
                        if (isWakeModeEnabled || waitingForFollowUpCommand) {
                            startListening(manualTrigger = waitingForFollowUpCommand)
                        } else {
                            tvStatus.text = "STANDBY — TAP CORE TO SPEAK"
                            tvOrbIcon.text = "TAP"
                            startIdlePulse()
                        }
                    }
                }

                @Deprecated("Deprecated in Java")
                override fun onError(utteranceId: String?) {
                    isSpeaking = false
                }
            })
        }
    }

    private fun speak(text: String) {
        isSpeaking = true
        tvStatus.text = "F.R.I.D.A.Y. SPEAKING..."
        tvOrbIcon.text = "AI"
        tts?.speak(text, TextToSpeech.QUEUE_FLUSH, null, "friday_${System.currentTimeMillis()}")
    }

    private fun initSpeechRecognizer() {
        if (!SpeechRecognizer.isRecognitionAvailable(this)) {
            tvStatus.text = "VOICE ENGINE UNAVAILABLE — USE TEXT INPUT"
            return
        }
        speechRecognizer = SpeechRecognizer.createSpeechRecognizer(this)
        speechRecognizer?.setRecognitionListener(object : RecognitionListener {
            override fun onReadyForSpeech(params: Bundle?) {
                isListening = true
                tvOrbIcon.text = "MIC"
                tvStatus.text = if (isWakeModeEnabled && !waitingForFollowUpCommand) {
                    "LISTENING FOR 'FRIDAY'..."
                } else {
                    "LISTENING — BOLIYE BOSS..."
                }
                startActivePulse()
            }

            override fun onBeginningOfSpeech() {}
            override fun onRmsChanged(rmsdB: Float) {}
            override fun onBufferReceived(buffer: ByteArray?) {}
            override fun onEndOfSpeech() {
                isListening = false
            }

            override fun onError(error: Int) {
                isListening = false
                if (isWakeModeEnabled && !isSpeaking) {
                    mainHandler.postDelayed({
                        if (isWakeModeEnabled && !isSpeaking) {
                            startListening(manualTrigger = false)
                        }
                    }, 450L)
                } else {
                    tvOrbIcon.text = "TAP"
                    tvStatus.text = "STANDBY — TAP CORE TO SPEAK"
                    startIdlePulse()
                }
            }

            override fun onResults(results: Bundle?) {
                isListening = false
                val matches = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                val spoken = matches?.firstOrNull()?.trim() ?: ""

                if (spoken.isEmpty()) {
                    if (isWakeModeEnabled && !isSpeaking) {
                        mainHandler.postDelayed({ startListening(manualTrigger = false) }, 350L)
                    }
                    return
                }

                if (isWakeModeEnabled && !waitingForFollowUpCommand) {
                    val lower = spoken.lowercase(Locale.ROOT)
                    val hasWake = lower.contains("friday") || lower.contains("फ्राइडे") || lower.contains("फ्राईडे") || lower.contains("फ़्राइडे")
                    if (!hasWake) {
                        mainHandler.postDelayed({
                            if (isWakeModeEnabled && !isSpeaking) startListening(manualTrigger = false)
                        }, 300L)
                        return
                    }
                    val stripped = spoken
                        .replace(Regex("(?i)(hey|ok|hello)?\\s*(friday|फ्राइडे|फ्राईडे|फ़्राइडे)"), "")
                        .trim()
                    if (stripped.isEmpty()) {
                        waitingForFollowUpCommand = true
                        addUserMessage(spoken)
                        val ack = "Yes ${localMemory.getBossName()}, boliye?"
                        addFridayMessage(ack, "WAKE")
                        speak(ack)
                        return
                    } else {
                        executeUserCommand(stripped)
                        return
                    }
                }

                waitingForFollowUpCommand = false
                executeUserCommand(spoken)
            }

            override fun onPartialResults(partialResults: Bundle?) {}
            override fun onEvent(eventType: Int, params: Bundle?) {}
        })
    }

    private fun startListening(manualTrigger: Boolean) {
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            requestCorePermissionsIfNeeded()
            return
        }
        if (isSpeaking) return

        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, currentLang)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, currentLang)
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, false)
            putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, true)
        }
        try {
            speechRecognizer?.cancel()
            speechRecognizer?.startListening(intent)
        } catch (_: Exception) {
            if (manualTrigger) {
                Toast.makeText(this, "Mic start nahi ho paya, dobara tap karo.", Toast.LENGTH_SHORT).show()
            }
        }
    }

    private fun stopListening() {
        isListening = false
        try {
            speechRecognizer?.stopListening()
            speechRecognizer?.cancel()
        } catch (_: Exception) {
        }
        tvOrbIcon.text = "TAP"
        startIdlePulse()
    }

    private fun executeUserCommand(command: String) {
        addUserMessage(command)
        val t0 = SystemClock.elapsedRealtime()
        val reply = commandProcessor.process(command)
        val elapsedMs = (SystemClock.elapsedRealtime() - t0).coerceAtLeast(1L)
        addFridayMessage(reply, "${elapsedMs}ms")
        speak(reply)
    }

    private fun addUserMessage(text: String) {
        chatAdapter.addMessage(ChatMessage(text = text, isUser = true))
        rvChat.scrollToPosition(chatAdapter.itemCount - 1)
    }

    private fun addFridayMessage(text: String, meta: String) {
        chatAdapter.addMessage(ChatMessage(text = text, isUser = false, meta = meta))
        rvChat.scrollToPosition(chatAdapter.itemCount - 1)
    }

    private fun startIdlePulse() {
        pulseAnimator?.cancel()
        pulseAnimator = ObjectAnimator.ofPropertyValuesHolder(
            arcOuterRing,
            PropertyValuesHolder.ofFloat("scaleX", 1.0f, 1.06f),
            PropertyValuesHolder.ofFloat("scaleY", 1.0f, 1.06f),
            PropertyValuesHolder.ofFloat("alpha", 0.7f, 1.0f)
        ).apply {
            duration = 1600L
            repeatCount = ValueAnimator.INFINITE
            repeatMode = ValueAnimator.REVERSE
            start()
        }
    }

    private fun startActivePulse() {
        pulseAnimator?.cancel()
        pulseAnimator = ObjectAnimator.ofPropertyValuesHolder(
            arcOuterRing,
            PropertyValuesHolder.ofFloat("scaleX", 0.96f, 1.14f),
            PropertyValuesHolder.ofFloat("scaleY", 0.96f, 1.14f),
            PropertyValuesHolder.ofFloat("alpha", 0.55f, 1.0f)
        ).apply {
            duration = 420L
            repeatCount = ValueAnimator.INFINITE
            repeatMode = ValueAnimator.REVERSE
            start()
        }
    }

    override fun onResume() {
        super.onResume()
        mainHandler.post(telemetryRunnable)
        toggleFloating.isChecked = FloatingOverlayService.isRunning
    }

    override fun onPause() {
        super.onPause()
        mainHandler.removeCallbacks(telemetryRunnable)
    }

    override fun onDestroy() {
        super.onDestroy()
        pulseAnimator?.cancel()
        speechRecognizer?.destroy()
        tts?.stop()
        tts?.shutdown()
    }
}
