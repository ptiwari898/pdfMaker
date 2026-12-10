package com.pdfmasterpro.pdf_master_pro

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Test
import java.nio.ByteBuffer
import java.nio.ByteOrder

class IndraGeometryTest {
    private fun res(n: String) = javaClass.classLoader!!.getResourceAsStream(n)!!.readBytes()

    @Test
    fun decodeMatchesIndraPython() {
        val exp = JSONObject(String(res("det_expected.json")))
        val h = exp.getInt("h"); val w = exp.getInt("w")
        val out = FloatArray(3 * h * w)
        ByteBuffer.wrap(res("det_out.bin")).order(ByteOrder.LITTLE_ENDIAN).asFloatBuffer().get(out)

        val got = IndraGeometry.decode(out, h, w).sortedWith(compareBy({ it.y0 }, { it.x0 }))
        val want = exp.getJSONArray("boxes")
        assertEquals(want.length(), got.size)
        for (i in got.indices) {
            val e = want.getJSONArray(i)
            assertEquals(e.getDouble(0), got[i].x0.toDouble(), 0.5)
            assertEquals(e.getDouble(1), got[i].y0.toDouble(), 0.5)
            assertEquals(e.getDouble(2), got[i].x1.toDouble(), 0.5)
            assertEquals(e.getDouble(3), got[i].y1.toDouble(), 0.5)
        }
    }

    @Test
    fun columnsStayInOneRowLeftToRight() {
        val boxes = listOf(
            IndraGeometry.Box(340f, 100f, 500f, 130f),
            IndraGeometry.Box(30f, 100f, 200f, 130f),
            IndraGeometry.Box(30f, 30f, 300f, 60f),
        )
        assertEquals(listOf(listOf(2), listOf(1, 0)), IndraGeometry.readingOrder(boxes))
    }
}
