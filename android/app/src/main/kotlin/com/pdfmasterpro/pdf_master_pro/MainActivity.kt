package com.pdfmasterpro.pdf_master_pro

import io.flutter.embedding.android.FlutterActivity
import io.flutter.embedding.engine.FlutterEngine
import io.flutter.plugin.common.MethodChannel
import kotlinx.coroutines.*

class MainActivity : FlutterActivity() {
    private val CHANNEL = "com.pdfmasterpro/indra_ocr"
    private var ocrEngine: IndraOcrEngine? = null

    override fun configureFlutterEngine(flutterEngine: FlutterEngine) {
        super.configureFlutterEngine(flutterEngine)
        ocrEngine = IndraOcrEngine(this)

        MethodChannel(flutterEngine.dartExecutor.binaryMessenger, CHANNEL).setMethodCallHandler { call, result ->
            when (call.method) {
                "initialize" -> {
                    val detPath = call.argument<String>("detPath")
                    val recPath = call.argument<String>("recPath")
                    val metaPath = call.argument<String>("metaPath")

                    if (detPath == null || recPath == null || metaPath == null) {
                        result.error("INVALID_ARGS", "Missing model paths", null)
                        return@setMethodCallHandler
                    }

                    CoroutineScope(Dispatchers.IO).launch {
                        try {
                            ocrEngine?.initialize(detPath, recPath, metaPath)
                            withContext(Dispatchers.Main) { result.success(true) }
                        } catch (e: Exception) {
                            withContext(Dispatchers.Main) { result.error("INIT_FAILED", e.message, null) }
                        }
                    }
                }
                "extractText" -> {
                    val imagePath = call.argument<String>("imagePath")
                    if (imagePath == null) {
                        result.error("INVALID_ARGS", "Missing image path", null)
                        return@setMethodCallHandler
                    }

                    CoroutineScope(Dispatchers.Default).launch {
                        try {
                            val text = ocrEngine?.recognizeImage(imagePath) ?: ""
                            withContext(Dispatchers.Main) { result.success(text) }
                        } catch (e: Exception) {
                            withContext(Dispatchers.Main) { result.error("OCR_FAILED", e.message, null) }
                        }
                    }
                }
                else -> result.notImplemented()
            }
        }
    }
}
