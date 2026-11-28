package com.localtg.ui

import android.content.Context
import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.BaseAudioProcessor
import androidx.media3.common.util.UnstableApi
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.abs
import kotlin.math.log10
import kotlin.math.pow
import kotlin.math.sign
import kotlin.math.tan
import kotlin.math.tanh

/**
 * 自动音量均衡(5.3.1 重做):不同视频的响度不一样(有的录得很小声,有的很吵),播放时在应用内部给声音乘一个**固定**的系数 ×g。
 * **不改系统音量**:音量条、音量键、手势调的音量都和它无关。
 *
 * 以前的做法是边放边测、系数一直跟着内容慢慢变(约 10 秒的时间常数),一个视频里安静的段落会被慢慢拉响、吵的段落慢慢压低 ——
 * 用户一边调音量,菜单里的倍率一边在变,听起来像在和自己调的音量"对着干"。现在照 ReplayGain / 各家音乐 App 的"响度标准化":
 *  - **一个视频一个系数**:按 ITU-R BS.1770 / EBU R128 测"整段响度"(K 计权、400ms 块、-70 LUFS 绝对门限、-10 LU 相对门限),
 *    系数 = 目标响度(-18 LUFS)- 实测响度,限制在 ±12dB;
 *  - **只在开头定一次**:开头约 1 秒有声内容后开始平滑地靠过去,约 3 秒有声内容后**固定**,之后整个视频不再变;
 *  - 播放过程中继续在后台测整段响度,退出时把更准的系数记下来([LoudnessMemory]),下次打开同一个视频从第一帧起就用它,一点都不变;
 *  - 防爆音:乘完系数后超过 -1dBFS 的部分软限幅(tanh 压缩),放大后也不会削波。
 * 只处理 16 位整数和浮点 PCM;其它格式(直通给功放的杜比 / DTS 等)原样通过。
 */
@UnstableApi
class LoudnessNormalizer(startGainDb: Float?) : BaseAudioProcessor() {
    /** 关掉时系数平滑地回到 ×1,再打开回到固定的系数。 */
    @Volatile var enabled = true
    /** 当前实际使用的系数(dB)。 */
    @Volatile var gainDb = if (startGainDb != null) startGainDb.coerceIn(-MAX_DB, MAX_DB) else 0f; private set
    /** 固定下来的系数(dB);null = 还在测(开头几秒)。 */
    @Volatile var lockedDb: Float? = startGainDb?.coerceIn(-MAX_DB, MAX_DB); private set
    /** 系数是记住的(打开时就固定了),不是这次测的。 */
    val remembered = startGainDb != null
    /** 系数已经固定,可以记下来了。 */
    val converged get() = lockedDb != null

    /** 记下来给下次用的系数:后台测到足够长(10 秒有声内容)用整段的结果,否则用固定的那个。 */
    fun memoryDb(): Float? {
        val m = meter ?: return lockedDb
        if (m.contentBlocks < 100) return lockedDb
        val l = m.integrated()
        return if (l.isNaN()) lockedDb else (TARGET_LUFS - l).coerceIn(-MAX_DB, MAX_DB)
    }

    private var meter: LoudnessMeter? = null
    private var desiredDb = gainDb
    private var channels = 0
    private var sampleRate = 0
    private var float = false

    override fun onConfigure(inputAudioFormat: AudioProcessor.AudioFormat): AudioProcessor.AudioFormat {
        if (inputAudioFormat.encoding != C.ENCODING_PCM_16BIT && inputAudioFormat.encoding != C.ENCODING_PCM_FLOAT) {
            return AudioProcessor.AudioFormat.NOT_SET // 不认识的格式:不处理(原样通过)
        }
        channels = inputAudioFormat.channelCount
        sampleRate = inputAudioFormat.sampleRate
        float = inputAudioFormat.encoding == C.ENCODING_PCM_FLOAT
        // 换音轨 / 采样率变了:响度表重建(同一个视频,已经固定的系数不动)
        if (meter?.let { it.sampleRate != sampleRate || it.channels != channels } != false) meter = LoudnessMeter(sampleRate, channels)
        return inputAudioFormat
    }

    override fun queueInput(inputBuffer: ByteBuffer) {
        val bytesPerSample = if (float) 4 else 2
        val frameBytes = bytesPerSample * channels
        val frames = inputBuffer.remaining() / frameBytes
        if (frames == 0) return
        val out = replaceOutputBuffer(frames * frameBytes)
        val inp = inputBuffer.order(ByteOrder.nativeOrder())
        val m = meter

        // 系数从 g0 线性过渡到 g1(这一段的末尾),避免一段内突变出现咔嗒声
        val g0 = dbToLin(gainDb)
        updateGain(frames)
        val g1 = dbToLin(gainDb)
        val step = (g1 - g0) / frames
        var g = g0
        val start = inp.position()
        for (f in 0 until frames) {
            for (ch in 0 until channels) {
                val idx = start + (f * channels + ch) * bytesPerSample
                val x = if (float) inp.getFloat(idx) else inp.getShort(idx) / 32768f
                m?.add(ch, x) // 测的是放大之前的声音:系数怎么变都不影响测量
                val y = limit(x * g)
                if (float) out.putFloat(y) else out.putShort((y * 32767f).toInt().coerceIn(-32768, 32767).toShort())
            }
            m?.endFrame()
            g += step
        }
        inp.position(start + frames * frameBytes)
        out.flip()
        if (m != null && lockedDb == null) decide(m)
    }

    /** 还没固定时:有声内容够 1 秒开始靠过去,够 3 秒固定。 */
    private fun decide(m: LoudnessMeter) {
        if (m.contentBlocks < START_BLOCKS) return
        val l = m.integrated()
        if (l.isNaN()) return
        desiredDb = (TARGET_LUFS - l).coerceIn(-MAX_DB, MAX_DB)
        if (m.contentBlocks >= LOCK_BLOCKS) {
            lockedDb = desiredDb
            runCatching { com.localtg.AppLog.i("player", "音量均衡固定为 ×%.2f(%.1f dB,开头响度 %.1f LUFS)".format(dbToLin(desiredDb), desiredDb, l)) }
        }
    }

    private fun updateGain(frames: Int) {
        val target = if (!enabled) 0f else lockedDb ?: if ((meter?.contentBlocks ?: 0) >= START_BLOCKS) desiredDb else gainDb
        val secs = frames.toFloat() / sampleRate.coerceAtLeast(1)
        // 开头靠过去 / 开关切换:每秒最多 6dB,听起来是"渐变"而不是"跳一下";固定以后 target 不再变,这里也就不动了
        val d = target - gainDb
        gainDb += if (d > 0) minOf(d, RAMP_DB_PER_S * secs) else maxOf(d, -RAMP_DB_PER_S * secs)
    }

    override fun onFlush() {
        // 拖动进度条:滤波器状态清零,响度统计和系数保留(还是同一个视频)
        meter?.resetFilters()
    }

    override fun onReset() { onFlush() }

    companion object {
        const val TARGET_LUFS = -18f
        const val MAX_DB = 12f
        /** 有声的 400ms 块数(每 100ms 一块):10 ≈ 1 秒开始靠过去,30 ≈ 3 秒固定 */
        private const val START_BLOCKS = 10
        private const val LOCK_BLOCKS = 30
        private const val RAMP_DB_PER_S = 6f
        private const val KNEE = 0.89f // -1 dBFS

        fun dbToLin(db: Float): Float = 10f.pow(db / 20f)

        /** 软限幅:-1dBFS 以下原样,以上用 tanh 平滑压到 1.0 以内。 */
        private fun limit(x: Float): Float {
            val a = abs(x)
            if (a <= KNEE) return x
            return sign(x) * (KNEE + (1f - KNEE) * tanh((a - KNEE) / (1f - KNEE)))
        }
    }
}

/**
 * ITU-R BS.1770-4 响度表:每个声道先过 K 计权(高频搁架 + RLB 高通,两个二阶滤波器),
 * 每 100ms 一个子块,4 个子块(400ms,75% 重叠)算一块的响度;-70 LUFS 以下的块不计(绝对门限),
 * 整段响度再去掉比平均低 10 LU 以上的块(相对门限)。块的响度放进 0.1 LU 一格的直方图,内存固定,测多久都一样。
 * 系数公式和 libebur128 一样(任意采样率)。声道权重:左右中 1.0、环绕 1.41、LFE 0。
 */
class LoudnessMeter(val sampleRate: Int, val channels: Int) {
    private val weight = DoubleArray(channels) { ch ->
        when {
            channels >= 6 && ch == 3 -> 0.0            // 5.1 / 7.1 的 LFE
            channels >= 5 && ch >= 4 -> 1.41           // 环绕声道
            else -> 1.0
        }
    }
    // 两级二阶滤波器的系数
    private val pb0: Double; private val pb1: Double; private val pb2: Double; private val pa1: Double; private val pa2: Double
    private val ha1: Double; private val ha2: Double
    // 每个声道的滤波器状态(直接 I 型)
    private val s = Array(channels) { DoubleArray(8) }
    private val sum = DoubleArray(channels)
    private var subFrames = 0
    private val subLen = (sampleRate / 10).coerceAtLeast(1)
    private val sub = DoubleArray(4)
    private var subCount = 0
    private val hist = LongArray(BINS)
    /** 过了绝对门限(-70 LUFS)的块数,每块 100ms 一个 */
    var contentBlocks = 0; private set

    init {
        val fs = sampleRate.toDouble()
        var f0 = 1681.974450955533; val g = 3.999843853973347; var q = 0.7071752369554196
        var k = tan(Math.PI * f0 / fs)
        val vh = 10.0.pow(g / 20.0)
        val vb = vh.pow(0.4996667741545416)
        val a0 = 1.0 + k / q + k * k
        pb0 = (vh + vb * k / q + k * k) / a0
        pb1 = 2.0 * (k * k - vh) / a0
        pb2 = (vh - vb * k / q + k * k) / a0
        pa1 = 2.0 * (k * k - 1.0) / a0
        pa2 = (1.0 - k / q + k * k) / a0
        f0 = 38.13547087602444; q = 0.5003270373238773
        k = tan(Math.PI * f0 / fs)
        val h0 = 1.0 + k / q + k * k
        ha1 = 2.0 * (k * k - 1.0) / h0
        ha2 = (1.0 - k / q + k * k) / h0
    }

    fun add(ch: Int, x: Float) {
        if (weight[ch] == 0.0) return
        val st = s[ch]
        val xd = x.toDouble()
        // 高频搁架
        val y1 = pb0 * xd + pb1 * st[0] + pb2 * st[1] - pa1 * st[2] - pa2 * st[3]
        st[1] = st[0]; st[0] = xd; st[3] = st[2]; st[2] = y1
        // RLB 高通(分子 1, -2, 1)
        val y2 = y1 - 2.0 * st[4] + st[5] - ha1 * st[6] - ha2 * st[7]
        st[5] = st[4]; st[4] = y1; st[7] = st[6]; st[6] = y2
        sum[ch] += y2 * y2
    }

    fun endFrame() {
        if (++subFrames < subLen) return
        var e = 0.0
        for (ch in 0 until channels) { e += weight[ch] * sum[ch] / subFrames; sum[ch] = 0.0 }
        subFrames = 0
        sub[subCount % 4] = e
        subCount++
        if (subCount < 4) return
        val block = (sub[0] + sub[1] + sub[2] + sub[3]) / 4.0
        val l = -0.691 + 10.0 * log10(block + 1e-20)
        if (l < ABS_GATE) return
        hist[((l - ABS_GATE) * 10.0).toInt().coerceIn(0, BINS - 1)]++
        contentBlocks++
    }

    fun resetFilters() { s.forEach { it.fill(0.0) }; sum.fill(0.0); subFrames = 0; subCount = 0 }

    /** 整段响度(LUFS);还没有过门限的块时为 NaN。 */
    fun integrated(): Float {
        var n = 0L; var e = 0.0
        for (i in 0 until BINS) if (hist[i] > 0) { n += hist[i]; e += hist[i] * binEnergy(i) }
        if (n == 0L) return Float.NaN
        val rel = -0.691 + 10.0 * log10(e / n) - 10.0
        n = 0L; e = 0.0
        for (i in 0 until BINS) if (hist[i] > 0 && binLoudness(i) >= rel) { n += hist[i]; e += hist[i] * binEnergy(i) }
        if (n == 0L) return Float.NaN
        return (-0.691 + 10.0 * log10(e / n)).toFloat()
    }

    private fun binLoudness(i: Int) = ABS_GATE + (i + 0.5) / 10.0
    private fun binEnergy(i: Int) = 10.0.pow((binLoudness(i) + 0.691) / 10.0)

    companion object {
        private const val ABS_GATE = -70.0
        private const val BINS = 800 // -70 ~ +10 LUFS,每格 0.1
    }
}

/** 每个视频的音量均衡系数(dB),下次打开同一个视频直接用。最多记 500 个,存在应用私有的 SharedPreferences 里。 */
object LoudnessMemory {
    private const val MAX = 500
    // 5.3.1 起按 BS.1770 测、目标 -18 LUFS:和以前(均方根、-20dBFS、会随内容变化)的系数不是一回事,换一个文件重新记
    @Volatile private var cleaned = false
    private fun prefs(ctx: Context): android.content.SharedPreferences {
        if (!cleaned) { cleaned = true; runCatching { ctx.deleteSharedPreferences("loudness") } } // 旧算法的系数不再用
        return ctx.getSharedPreferences("loudness_r128", Context.MODE_PRIVATE)
    }

    fun get(ctx: Context, itemId: String): Float? = prefs(ctx).takeIf { it.contains(itemId) }?.getFloat(itemId, 0f)

    fun put(ctx: Context, itemId: String, gainDb: Float) {
        val p = prefs(ctx)
        val e = p.edit().putFloat(itemId, gainDb)
        // 超过上限清掉一半(SharedPreferences 不记写入顺序,删的是任意一半;被删的视频下次再测一次即可)
        if (p.all.size > MAX) p.all.keys.take(MAX / 2).forEach { if (it != itemId) e.remove(it) }
        e.apply()
    }
}
