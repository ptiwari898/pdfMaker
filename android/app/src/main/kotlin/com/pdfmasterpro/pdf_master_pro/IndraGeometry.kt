package com.pdfmasterpro.pdf_master_pro

import kotlin.math.max
import kotlin.math.min

/** Pure ports of Indra's det_post.decode (line boxes from the detector map) and its reading-order grouping. */
object IndraGeometry {
    private const val STRIDE = 2
    private const val CORE_X_SHRINK = 0.15f

    class Box(val x0: Float, val y0: Float, val x1: Float, val y1: Float)

    /** out: flat [3, h, w] (core logit, top distance, bottom distance). Boxes are in detector-input pixels. */
    fun decode(out: FloatArray, h: Int, w: Int, thresh: Float = 0.5f, minArea: Int = 2): List<Box> {
        val plane = h * w
        val label = IntArray(plane)
        val stack = IntArray(plane)
        val boxes = ArrayList<Box>()
        var next = 0
        for (start in 0 until plane) {
            if (label[start] != 0 || sigmoid(out[start]) <= thresh) continue
            next++
            var sp = 0
            stack[sp++] = start
            label[start] = next
            var count = 0
            var minX = w; var maxX = 0
            var sumTop = 0.0; var sumBot = 0.0
            while (sp > 0) {
                val p = stack[--sp]
                val y = p / w
                val x = p - y * w
                count++
                if (x < minX) minX = x
                if (x > maxX) maxX = x
                val cy = (y + 0.5f) * STRIDE
                sumTop += cy - out[plane + p]
                sumBot += cy + out[2 * plane + p]
                // 4-connectivity
                if (x > 0) sp = push(p - 1, label, out, next, stack, sp, thresh)
                if (x < w - 1) sp = push(p + 1, label, out, next, stack, sp, thresh)
                if (y > 0) sp = push(p - w, label, out, next, stack, sp, thresh)
                if (y < h - 1) sp = push(p + w, label, out, next, stack, sp, thresh)
            }
            if (count < minArea) continue
            val y0 = (sumTop / count).toFloat()
            val y1 = (sumBot / count).toFloat()
            val lh = max(1f, y1 - y0)
            val ex = min(CORE_X_SHRINK * lh, 0.5f * lh)
            boxes.add(Box(minX * STRIDE - ex, y0, (maxX + 1) * STRIDE + ex, y1))
        }
        return boxes
    }

    private fun push(q: Int, label: IntArray, out: FloatArray, id: Int, stack: IntArray, sp: Int, thresh: Float): Int {
        if (label[q] != 0 || sigmoid(out[q]) <= thresh) return sp
        label[q] = id
        stack[sp] = q
        return sp + 1
    }

    private fun sigmoid(v: Float) = 1f / (1f + kotlin.math.exp(-v))

    /** Indices in reading order: rows top to bottom, boxes left to right inside a row. */
    fun readingOrder(boxes: List<Box>): List<List<Int>> {
        val idx = boxes.indices.sortedBy { (boxes[it].y0 + boxes[it].y1) / 2 }
        val rows = ArrayList<MutableList<Int>>()
        for (i in idx) {
            val b = boxes[i]
            val last = rows.lastOrNull()?.firstOrNull()?.let { boxes[it] }
            val sameRow = last != null &&
                kotlin.math.abs((b.y0 + b.y1) / 2 - (last.y0 + last.y1) / 2) < 0.5f * min(b.y1 - b.y0, last.y1 - last.y0)
            if (sameRow) rows.last().add(i) else rows.add(mutableListOf(i))
        }
        return rows.map { r -> r.sortedBy { boxes[it].x0 } }
    }
}
