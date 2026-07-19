package com.example.deteccionobjetosapp

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.speech.tts.TextToSpeech
import android.view.View
import android.widget.TextView
import androidx.activity.OnBackPressedCallback
import androidx.appcompat.app.AppCompatActivity
import androidx.camera.core.*
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.lifecycleScope
import com.google.mlkit.common.model.DownloadConditions
import com.google.mlkit.nl.translate.TranslateLanguage
import com.google.mlkit.nl.translate.Translation
import com.google.mlkit.nl.translate.Translator
import com.google.mlkit.nl.translate.TranslatorOptions
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.label.ImageLabeler
import com.google.mlkit.vision.label.ImageLabeling
import com.google.mlkit.vision.label.defaults.ImageLabelerOptions
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.util.Locale

class CameraActivity : AppCompatActivity(), TextToSpeech.OnInitListener {

    private lateinit var previewView: PreviewView
    private lateinit var tvResult: TextView
    private var tts: TextToSpeech? = null
    private var ultimoObjeto = ""
    private lateinit var spanishTranslator: Translator

    private var ultimaVezQueHablo: Long = 0
    private val TIEMPO_ESPERA = 3000L

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_camera)

        previewView = findViewById(R.id.previewView)
        tvResult = findViewById(R.id.tvResult)

        tts = TextToSpeech(this, this)
        setupTranslator()

        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                regresarAlInicio()
            }
        })

        if (ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) {
            startCamera()
        } else {
            ActivityCompat.requestPermissions(this, arrayOf(Manifest.permission.CAMERA, Manifest.permission.RECORD_AUDIO), 10)
        }
    }

    override fun onResume() {
        super.onResume()
        // Usamos el VoiceManager centralizado para escuchar "finalizar"
        VoiceManager.startListening(this) { comando ->
            if (comando.contains("finalizar")) {
                regresarAlInicio()
            }
        }
    }

    override fun onPause() {
        super.onPause()
        VoiceManager.stopListening() // Liberamos micro al pausar
    }

    private fun regresarAlInicio() {
        tts?.speak("Finalizando, regresando al inicio", TextToSpeech.QUEUE_FLUSH, null, null)
        val intent = Intent(this, MainActivity::class.java)
        intent.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        startActivity(intent)
        finish()
    }

    private fun setupTranslator() {
        val options = TranslatorOptions.Builder()
            .setSourceLanguage(TranslateLanguage.ENGLISH)
            .setTargetLanguage(TranslateLanguage.SPANISH)
            .build()
        spanishTranslator = Translation.getClient(options)
        spanishTranslator.downloadModelIfNeeded(DownloadConditions.Builder().requireWifi().build())
    }

    override fun onInit(status: Int) {
        if (status == TextToSpeech.SUCCESS) {
            tts?.language = Locale.forLanguageTag("es-ES")
            tts?.setSpeechRate(1.2f)
        }
    }

    private fun startCamera() {
        val cameraProviderFuture = ProcessCameraProvider.getInstance(this)
        cameraProviderFuture.addListener({
            val cameraProvider = cameraProviderFuture.get()
            val preview = Preview.Builder().build().also {
                it.setSurfaceProvider(previewView.surfaceProvider)
            }
            val labeler = ImageLabeling.getClient(ImageLabelerOptions.DEFAULT_OPTIONS)
            val imageAnalysis = ImageAnalysis.Builder()
                .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                .build()

            imageAnalysis.setAnalyzer(ContextCompat.getMainExecutor(this)) { imageProxy ->
                lifecycleScope.launch(Dispatchers.IO) {
                    processImage(imageProxy, labeler)
                }
            }
            cameraProvider.bindToLifecycle(this, CameraSelector.DEFAULT_BACK_CAMERA, preview, imageAnalysis)
        }, ContextCompat.getMainExecutor(this))
    }

    @androidx.annotation.OptIn(ExperimentalGetImage::class)
    private fun processImage(imageProxy: ImageProxy, labeler: ImageLabeler) {
        val mediaImage = imageProxy.image ?: run { imageProxy.close(); return }
        val image = InputImage.fromMediaImage(mediaImage, imageProxy.imageInfo.rotationDegrees)

        val startTime = System.currentTimeMillis()

        labeler.process(image)
            .addOnSuccessListener { labels ->
                val endTime = System.currentTimeMillis()
                val latencia = endTime - startTime

                // Log para latencia (el que ya tienes)
                android.util.Log.d("MedicionLatencia", "Tiempo de inferencia: $latencia ms")

                val bestLabel = labels.filter { it.confidence > 0.8f }.maxByOrNull { it.confidence }

                if (bestLabel != null) {
                    // AQUÍ OBTENEMOS EL DATO PARA TU PRECISIÓN:
                    val confianza = bestLabel.confidence
                    val etiqueta = bestLabel.text

                    // Imprimimos en Logcat para que tú puedas anotar el dato real
                    android.util.Log.d("MedicionPrecision", "Objeto: $etiqueta, Confianza: $confianza")

                    traducirYHablar(etiqueta)
                }
            }
            .addOnCompleteListener { imageProxy.close() }
    }

    private fun traducirYHablar(textoIngles: String) {
        val tiempoActual = System.currentTimeMillis()
        if (tiempoActual - ultimaVezQueHablo < TIEMPO_ESPERA) return

        spanishTranslator.translate(textoIngles)
            .addOnSuccessListener { translatedText ->
                lifecycleScope.launch(Dispatchers.Main) {
                    if (translatedText != ultimoObjeto) {
                        tvResult.text = translatedText
                        tvResult.visibility = View.VISIBLE
                        tts?.speak("Se detectó: $translatedText", TextToSpeech.QUEUE_FLUSH, null, null)
                        ultimoObjeto = translatedText
                        ultimaVezQueHablo = tiempoActual
                    }
                }
            }
    }

    override fun onDestroy() {
        tts?.stop()
        tts?.shutdown()
        spanishTranslator.close()
        super.onDestroy()
    }
}