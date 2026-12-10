package com.pdfmasterpro.pdf_master_pro

import ai.onnxruntime.*
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import org.json.JSONObject
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Indra OCR (datalab-to/indra-ocr) detector + world recognizer, following indra_ocr's det_post.py and
 * rec_preproc.py. shortcut: no orientation fix, no light-on-dark lines, no reading-order model, no
 * language model; upgrade by porting pipeline.py / order.onnx.
 */
class IndraOcrEngine(private val context: Context) {
    private val ortEnv: OrtEnvironment = OrtEnvironment.getEnvironment()
    private var detSession: OrtSession? = null
    private var recSession: OrtSession? = null
    private var vocabChars: List<String> = emptyList()
    private var detLongSide = 1024
    private var isInitialized = false

    fun initialize(detPath: String, recPath: String, metaPath: String) {
        if (isInitialized) return

        // CPU only: the INT8 models are verified on CPU, NNAPI can change the numbers.
        val opts = OrtSession.SessionOptions().apply {
            setIntraOpNumThreads(4)
            setOptimizationLevel(OrtSession.SessionOptions.OptLevel.ALL_OPT)
        }
        detSession = ortEnv.createSession(detPath, opts)
        recSession = ortEnv.createSession(recPath, opts)

        val meta = JSONObject(File(metaPath).readText())
        detLongSide = meta.optInt("det_long_side", 1024)
        val vocab = meta.get("vocab_world").let { if (it is String) JSONObject(it) else it as JSONObject }
        val chars = vocab.getJSONArray("chars")
        vocabChars = List(chars.length()) { chars.getString(it) }
        isInitialized = true
    }

    fun recognizeImage(imagePath: String): String {
        if (!isInitialized) throw IllegalStateException("Indra OCR Engine not initialized")
        val bitmap = BitmapFactory.decodeFile(imagePath) ?: return ""
        try {
            val boxes = detectLines(bitmap)
            val texts = boxes.map { readLine(bitmap, it) }
            return IndraGeometry.readingOrder(boxes)
                .joinToString("\n") { row -> row.map { texts[it] }.filter { it.isNotBlank() }.joinToString("  ") }
                .trim()
        } finally {
            bitmap.recycle()
        }
    }

    /** det_post.page_to_input + decode; boxes come back in image pixels. */
    private fun detectLines(bitmap: Bitmap): List<IndraGeometry.Box> {
        val scale = detLongSide.toDouble() / max(bitmap.width, bitmap.height)
        val nw = max(1, (bitmap.width * scale).roundToInt())
        val nh = max(1, (bitmap.height * scale).roundToInt())
        val pw = ceil(nw / 32.0).toInt() * 32
        val ph = ceil(nh / 32.0).toInt() * 32
        val scaled = Bitmap.createScaledBitmap(bitmap, nw, nh, true)
        val pixels = IntArray(nw * nh)
        scaled.getPixels(pixels, 0, nw, 0, 0, nw, nh)
        if (scaled !== bitmap) scaled.recycle()

        val buf = ByteBuffer.allocateDirect(4 * pw * ph).order(ByteOrder.nativeOrder()).asFloatBuffer() // zeros = white padding
        for (y in 0 until nh) for (x in 0 until nw) buf.put(y * pw + x, ink(pixels[y * nw + x]))

        OnnxTensor.createTensor(ortEnv, buf, longArrayOf(1, 1, ph.toLong(), pw.toLong())).use { input ->
            detSession!!.run(mapOf("x" to input)).use { res ->
                @Suppress("UNCHECKED_CAST")
                val out = res.get(0).value as Array<Array<Array<FloatArray>>>
                val h = out[0][0].size
                val w = out[0][0][0].size
                val flat = FloatArray(3 * h * w)
                for (c in 0 until 3) for (y in 0 until h) System.arraycopy(out[0][c][y], 0, flat, (c * h + y) * w, w)
                return IndraGeometry.decode(flat, h, w).map {
                    IndraGeometry.Box((it.x0 / scale).toFloat(), (it.y0 / scale).toFloat(), (it.x1 / scale).toFloat(), (it.y1 / scale).toFloat())
                }
            }
        }
    }

    /** rec_preproc.crop_line (pad 0.2 / 0.3 of the line height, 32 px high) + CTC greedy decode. */
    private fun readLine(page: Bitmap, box: IndraGeometry.Box): String {
        val h = max(1f, box.y1 - box.y0)
        val ix0 = floor(box.x0 - 0.3f * h).toInt()
        val iy0 = floor(box.y0 - 0.2f * h).toInt()
        val ix1 = ceil(box.x1 + 0.3f * h).toInt()
        val iy1 = ceil(box.y1 + 0.2f * h).toInt()
        val cw = max(1, ix1 - ix0)
        val ch = max(1, iy1 - iy0)
        val sx0 = max(0, ix0); val sy0 = max(0, iy0)
        val sx1 = min(page.width, ix1); val sy1 = min(page.height, iy1)
        if (sx1 <= sx0 || sy1 <= sy0) return ""

        val crop = Bitmap.createBitmap(cw, ch, Bitmap.Config.ARGB_8888)
        crop.eraseColor(0xFFFFFFFF.toInt()) // white outside the page
        val part = Bitmap.createBitmap(page, sx0, sy0, sx1 - sx0, sy1 - sy0)
        Canvas(crop).drawBitmap(part, (sx0 - ix0).toFloat(), (sy0 - iy0).toFloat(), null)
        part.recycle()

        val lineW = max(8, min(4096, (cw * 32.0 / ch).roundToInt()))
        val line = Bitmap.createScaledBitmap(crop, lineW, 32, true)
        crop.recycle()
        val px = IntArray(lineW * 32)
        line.getPixels(px, 0, lineW, 0, 0, lineW, 32)
        line.recycle()

        val padW = ceil(max(lineW, 32) / 8.0).toInt() * 8 // pad_batch: multiple of 8, at least 32
        val buf: FloatBuffer = ByteBuffer.allocateDirect(4 * padW * 32).order(ByteOrder.nativeOrder()).asFloatBuffer()
        for (y in 0 until 32) for (x in 0 until lineW) buf.put(y * padW + x, ink(px[y * lineW + x]))
        val widths = ByteBuffer.allocateDirect(8).order(ByteOrder.nativeOrder()).asLongBuffer().apply { put(lineW.toLong()); rewind() }

        OnnxTensor.createTensor(ortEnv, buf, longArrayOf(1, 1, 32, padW.toLong())).use { x ->
            OnnxTensor.createTensor(ortEnv, widths, longArrayOf(1)).use { w ->
                recSession!!.run(mapOf("x" to x, "widths" to w)).use { res ->
                    @Suppress("UNCHECKED_CAST")
                    return decodeIds((res.get(0).value as Array<LongArray>)[0])
                }
            }
        }
    }

    private fun decodeIds(ids: LongArray): String {
        val sb = StringBuilder()
        var prev = -1L
        for (id in ids) {
            if (id != 0L && id != prev) vocabChars.getOrNull((id - 1).toInt())?.let { sb.append(it) }
            prev = id
        }
        return sb.toString()
    }

    /** 0 = white paper, 1 = ink. */
    private fun ink(p: Int): Float {
        val g = 0.299f * ((p shr 16) and 0xFF) + 0.587f * ((p shr 8) and 0xFF) + 0.114f * (p and 0xFF)
        return (1f - g / 255f).coerceIn(0f, 1f)
    }
}
