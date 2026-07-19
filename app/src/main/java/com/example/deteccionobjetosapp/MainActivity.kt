package com.example.deteccionobjetosapp

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.widget.Button
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityCompat
import java.util.Locale

class MainActivity : AppCompatActivity(), TextToSpeech.OnInitListener {

    private var tts: TextToSpeech? = null
    private var isFirstRun = true

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        // 1. Solicitar permisos (Cámara y Audio necesarios)
        if (ActivityCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            ActivityCompat.requestPermissions(this, arrayOf(Manifest.permission.RECORD_AUDIO, Manifest.permission.CAMERA), 1)
        }

        // 2. Inicializar TTS
        tts = TextToSpeech(this, this)

        findViewById<Button>(R.id.btnAbrirCamara).setOnClickListener {
            abrirCamara()
        }
    }

    override fun onResume() {
        super.onResume()

        // Iniciamos la escucha centralizada al volver a esta pantalla
        VoiceManager.startListening(this) { comando ->
            if (comando.contains("abrir cámara", ignoreCase = true)) {
                abrirCamara()
            }
        }

        if (!isFirstRun) {
            tts?.speak("Se encuentra nuevamente en la pantalla de inicio. Puede presionar el botón o decir: abrir cámara.",
                TextToSpeech.QUEUE_FLUSH, null, null)
        }
        isFirstRun = false
    }

    override fun onPause() {
        super.onPause()
        // Liberamos el micrófono al salir de la actividad
        VoiceManager.stopListening()
    }

    private fun abrirCamara() {
        VoiceManager.stopListening() // Detenemos voz antes de abrir la otra pantalla
        tts?.stop()
        startActivity(Intent(this, CameraActivity::class.java))
    }

    override fun onInit(status: Int) {
        if (status == TextToSpeech.SUCCESS) {
            tts?.language = Locale.forLanguageTag("es-ES")
            tts?.speak("Bienvenido. Presione el botón o diga: abrir cámara.", TextToSpeech.QUEUE_FLUSH, null, null)
        }
    }

    override fun onDestroy() {
        tts?.stop()
        tts?.shutdown()
        super.onDestroy()
    }
}