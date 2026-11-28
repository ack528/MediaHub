package com.localtg.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.sin

class LoudnessMeterTest {
    private fun feed(m: LoudnessMeter, amp: Double, seconds: Double, freq: Double = 997.0, startFrame: Long = 0L): Long {
        val n = (m.sampleRate * seconds).toLong()
        for (i in 0 until n) {
            val x = (amp * sin(2 * PI * freq * (startFrame + i) / m.sampleRate)).toFloat()
            for (ch in 0 until m.channels) m.add(ch, x)
            m.endFrame()
        }
        return startFrame + n
    }

    /** BS.1770:单声道 0dBFS 的 1kHz 正弦读数是 -3.01 LKFS。 */
    @Test fun fullScaleSineReadsMinus3() {
        val m = LoudnessMeter(48000, 1)
        feed(m, 1.0, 5.0)
        assertEquals(-3.01f, m.integrated(), 0.15f)
    }

    /** 立体声两个声道相同、-20dB 的正弦:两个声道能量相加 +3dB → -20 LUFS。44.1kHz 也一样。 */
    @Test fun stereoSineAt44k() {
        val m = LoudnessMeter(44100, 2)
        feed(m, 0.1, 5.0)
        assertEquals(-20.0f, m.integrated(), 0.15f)
        assertTrue(m.contentBlocks > 40)
    }

    /** 静音(低于 -70 LUFS)和比平均低 10 LU 以上的安静段都不计入整段响度。 */
    @Test fun gatesIgnoreSilenceAndQuietParts() {
        val m = LoudnessMeter(48000, 2)
        var t = feed(m, 0.1, 4.0)
        t = feed(m, 0.00001, 3.0, startFrame = t)
        feed(m, 0.01, 4.0, startFrame = t) // -40 LUFS:低于相对门限(-30)
        assertEquals(-20.0f, m.integrated(), 0.3f)
    }
}
