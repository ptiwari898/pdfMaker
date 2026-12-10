package com.pdfmasterpro.pdf_master_pro

import ai.onnxruntime.*
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Rect
import org.json.JSONObject
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import java.nio.LongBuffer
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

class IndraOcrEngine(private val context: Context) {
    private val ortEnv: OrtEnvironment = OrtEnvironment.getEnvironment()
    private var detSession: OrtSession? = null
    private var recSession: OrtSession? = null
    private var vocabChars: List<String> = emptyList()
    private var isInitialized = false

    fun initialize(detPath: String, recPath: String, metaPath: String) {
        if (isInitialized) return

        val opts = OrtSession.SessionOptions().apply {
            try {
                // Enable Android NNAPI for hardware acceleration (NPU/GPU)
                addNnapi()
            } catch (e: Exception) {
                // Fallback to CPU with 4 threads
                setIntraOpNumThreads(4)
            }
            setOptimizationLevel(OrtSession.SessionOptions.OptLevel.ALL_OPT)
        }

        detSession = ortEnv.createSession(detPath, opts)
        recSession = ortEnv.createSession(recPath, opts)

        // Parse vocabulary from meta.json
        val metaJsonStr = File(metaPath).readText()
        val metaJson = JSONObject(metaJsonStr)

        val charsList = mutableListOf<String>()
        if (metaJson.has("vocab_world")) {
            val vocabWorldObj = JSONObject(metaJson.getString("vocab_world"))
            val charsArray = vocabWorldObj.getJSONArray("chars")
            for (i in 0 until charsArray.length()) {
                charsList.add(charsArray.getString(i))
            }
        } else if (metaJson.has("tokens")) {
            val tokensArray = metaJson.getJSONArray("tokens")
            for (i in 0 until tokensArray.length()) {
                charsList.add(tokensArray.getString(i))
            }
        }
        vocabChars = charsList
        isInitialized = true
    }

    fun recognizeImage(imagePath: String): String {
        if (!isInitialized) throw IllegalStateException("Indra OCR Engine not initialized")

        val bitmap = BitmapFactory.decodeFile(imagePath) ?: return ""
        val origWidth = bitmap.width
        val origHeight = bitmap.height

        // 1. Downscale page for detection (long side max 1024px, multiple of 32)
        val maxDim = 1024.0
        val scale = min(1.0, maxDim / max(origWidth, origHeight))
        val targetW = ((origWidth * scale / 32).roundToInt() * 32).coerceAtLeast(32)
        val targetH = ((origHeight * scale / 32).roundToInt() * 32).coerceAtLeast(32)

        val scaledDetBitmap = Bitmap.createScaledBitmap(bitmap, targetW, targetH, true)

        // 2. Grayscale ink map [1, 1, targetH, targetW] (0.0 = paper/white, 1.0 = ink/dark)
        val detBuffer = createGrayscaleInkBuffer(scaledDetBitmap)
        val detTensor = OnnxTensor.createTensor(
            ortEnv,
            detBuffer,
            longArrayOf(1, 1, targetH.toLong(), targetW.toLong())
        )

        val lineRects: List<Rect>
        try {
            val detOutput = detSession?.run(mapOf("x" to detTensor)) ?: return ""
            try {
                // Output shape: [1, 3, targetH / 2, targetW / 2]
                val outTensor = detOutput.get(0).value as Array<Array<Array<FloatArray>>>
                val probMap = outTensor[0][0] // [targetH/2, targetW/2] logits
                val mapH = probMap.size
                val mapW = probMap[0].size

                val scaleX = origWidth.toFloat() / mapW
                val scaleY = origHeight.toFloat() / mapH

                lineRects = extractLineBoundingBoxes(probMap, mapW, mapH, scaleX, scaleY, origWidth, origHeight)
            } finally {
                detOutput.close()
            }
        } finally {
            detTensor.close()
        }

        // 3. Line Recognition using rec_world.onnx
        val extractedLines = mutableListOf<Pair<Rect, String>>()

        for (rect in lineRects) {
            val rectW = rect.width()
            val rectH = rect.height()
            if (rectW < 8 || rectH < 4) continue

            val safeLeft = rect.left.coerceIn(0, origWidth - 1)
            val safeTop = rect.top.coerceIn(0, origHeight - 1)
            val safeW = rectW.coerceAtMost(origWidth - safeLeft)
            val safeH = rectH.coerceAtMost(origHeight - safeTop)
            if (safeW <= 0 || safeH <= 0) continue

            val lineCrop = Bitmap.createBitmap(bitmap, safeLeft, safeTop, safeW, safeH)

            // Normalize line height to 32px (Indra standard), aspect-ratio width padded to multiple of 8
            val rawTargetW = (safeW * 32.0 / safeH).roundToInt()
            val targetLineW = (((rawTargetW / 8).coerceAtLeast(1)) * 8).coerceIn(8, 2048)

            val scaledLine = Bitmap.createScaledBitmap(lineCrop, targetLineW, 32, true)
            val lineBuffer = createGrayscaleInkBuffer(scaledLine)

            val lineTensor = OnnxTensor.createTensor(
                ortEnv,
                lineBuffer,
                longArrayOf(1, 1, 32, targetLineW.toLong())
            )

            val widthBuffer = ByteBuffer.allocateDirect(8).order(ByteOrder.nativeOrder()).asLongBuffer()
            widthBuffer.put(targetLineW.toLong())
            widthBuffer.rewind()
            val widthTensor = OnnxTensor.createTensor(
                ortEnv,
                widthBuffer,
                longArrayOf(1)
            )

            try {
                val recOutput = recSession?.run(mapOf(
                    "x" to lineTensor,
                    "widths" to widthTensor
                ))
                if (recOutput != null) {
                    try {
                        // ids is Output 0: shape [1, T], type Long
                        val idsArray = (recOutput.get(0).value as Array<LongArray>)[0]
                        val lineText = decodeIds(idsArray)
                        if (lineText.isNotBlank()) {
                            extractedLines.add(Pair(rect, lineText))
                        }
                    } finally {
                        recOutput.close()
                    }
                }
            } finally {
                lineTensor.close()
                widthTensor.close()
            }
        }

        // 4. Sort lines in reading order (Top to bottom, left to right)
        extractedLines.sortWith(Comparator { a, b ->
            val yDiff = a.first.top - b.first.top
            if (Math.abs(yDiff) > 16) yDiff else a.first.left - b.first.left
        })

        return extractedLines.joinToString("\n") { it.second }
    }

    private fun decodeIds(ids: LongArray): String {
        val sb = StringBuilder()
        var prevToken: Long = -1

        for (id in ids) {
            // 0 is CTC blank token; CTC collapse rule
            if (id != 0L && id != prevToken) {
                // Class i + 1 is tokens[i] -> token char is vocabChars[id - 1]
                val charIndex = (id - 1).toInt()
                if (charIndex >= 0 && charIndex < vocabChars.size) {
                    sb.append(vocabChars[charIndex])
                }
            }
            prevToken = id
        }
        return sb.toString()
    }

    private fun createGrayscaleInkBuffer(bmp: Bitmap): FloatBuffer {
        val w = bmp.width
        val h = bmp.height
        val buffer = ByteBuffer.allocateDirect(4 * w * h).order(ByteOrder.nativeOrder()).asFloatBuffer()

        val pixels = IntArray(w * h)
        bmp.getPixels(pixels, 0, w, 0, 0, w, h)

        for (p in pixels) {
            val r = (p shr 16) and 0xFF
            val g = (p shr 8) and 0xFF
            val b = p and 0xFF
            // Luminance grayscale
            val gray = 0.299f * r + 0.587f * g + 0.114f * b
            // Ink map: 0.0 = white paper, 1.0 = dark ink
            val ink = (1.0f - gray / 255.0f).coerceIn(0.0f, 1.0f)
            buffer.put(ink)
        }
        buffer.rewind()
        return buffer
    }

    private fun extractLineBoundingBoxes(
        logits: Array<FloatArray>,
        mapW: Int,
        mapH: Int,
        scaleX: Float,
        scaleY: Float,
        origW: Int,
        origH: Int
    ): List<Rect> {
        val boxes = mutableListOf<Rect>()
        val rowHasText = BooleanArray(mapH)

        for (y in 0 until mapH) {
            var textCount = 0
            for (x in 0 until mapW) {
                // Sigmoid activation
                val prob = 1.0f / (1.0f + exp(-logits[y][x]))
                if (prob > 0.4f) textCount++
            }
            rowHasText[y] = textCount >= 3
        }

        var inLine = false
        var startY = 0

        for (y in 0 until mapH) {
            if (rowHasText[y] && !inLine) {
                inLine = true
                startY = y
            } else if (!rowHasText[y] && inLine) {
                inLine = false
                val lineH = y - startY
                if (lineH >= 2) {
                    val pad = max(1, (lineH * 0.2f).roundToInt())
                    val top = ((startY - pad) * scaleY).toInt().coerceIn(0, origH - 1)
                    val bottom = ((y + pad) * scaleY).toInt().coerceIn(0, origH)
                    boxes.add(Rect(0, top, origW, bottom))
                }
            }
        }

        if (inLine) {
            val top = (startY * scaleY).toInt().coerceIn(0, origH - 1)
            val bottom = origH
            boxes.add(Rect(0, top, origW, bottom))
        }

        return boxes
    }
}
