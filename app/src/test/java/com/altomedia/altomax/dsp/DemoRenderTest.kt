package com.altomedia.altomax.dsp

import com.altomedia.altomax.model.ChainConfig
import com.altomedia.altomax.model.FactoryPresets
import com.altomedia.altomax.model.SlotConfig
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.io.RandomAccessFile
import kotlin.math.abs

/**
 * Renders the factory presets through the real chain and writes a 48 kHz
 * stereo WAV. This is a functional check of the whole signal path and gives
 * a file that can be auditioned on any player.
 */
class DemoRenderTest {

    private val fs = 48000

    @Test
    fun renderFactoryPresetDemo() {
        val presets = listOf("factory-clean", "factory-blues", "factory-crunch", "factory-metal", "factory-ambient")
        val chunks = ArrayList<FloatArray>()
        val levels = LinkedHashMap<String, Pair<Double, Float>>()

        for (id in presets) {
            val preset = FactoryPresets.all.first { it.id == id }
            val cfg = ChainConfig(
                preset.slots.map { SlotConfig(it.type, it.enabled, it.params.copyOf()) },
                0.75f, 6f, ChainConfig.HUM_50, 1f, true, true, true
            )
            val chain = EffectChain(fs.toFloat())
            val input = DspTest.guitarRiff(fs.toFloat(), 6f)
            val l = input.copyOf()
            val r = input.copyOf()
            var pos = 0
            while (pos < l.size) {
                val n = minOf(128, l.size - pos)
                val bl = l.copyOfRange(pos, pos + n)
                val br = r.copyOfRange(pos, pos + n)
                chain.process(bl, br, n, cfg)
                System.arraycopy(bl, 0, l, pos, n)
                System.arraycopy(br, 0, r, pos, n)
                pos += n
            }
            var peak = 0f
            var sum = 0.0
            for (v in l) {
                if (abs(v) > peak) peak = abs(v)
                sum += v.toDouble() * v
            }
            levels[preset.name] = (Math.sqrt(sum / l.size)) to peak
            assertTrue("${preset.name} finite", l.all { it.isFinite() })
            assertTrue("${preset.name} bounded", peak <= 0.99f)
            assertTrue("${preset.name} audible rms=${levels[preset.name]}", levels[preset.name]!!.first > 0.003)
            chunks.add(l)
            chunks.add(FloatArray((0.25f * fs).toInt()))
        }

        val out = File("build/dsp-demo.wav")
        out.parentFile?.mkdirs()
        writeWav(out, chunks, fs)
        println("DEMO_LEVELS=$levels")
        assertTrue("wav written", out.length() > 100_000)
    }

    private fun writeWav(file: File, chunks: List<FloatArray>, sampleRate: Int) {
        val total = chunks.sumOf { it.size }
        RandomAccessFile(file, "rw").use { raf ->
            raf.setLength(0)
            val dataBytes = total * 4
            raf.writeBytes("RIFF")
            raf.writeIntLe(36 + dataBytes)
            raf.writeBytes("WAVE")
            raf.writeBytes("fmt ")
            raf.writeIntLe(16)
            raf.writeShortLe(1)
            raf.writeShortLe(2)
            raf.writeIntLe(sampleRate)
            raf.writeIntLe(sampleRate * 4)
            raf.writeShortLe(4)
            raf.writeShortLe(16)
            raf.writeBytes("data")
            raf.writeIntLe(dataBytes)
            val bytes = ByteArray(total * 4)
            var p = 0
            for (chunk in chunks) {
                for (v in chunk) {
                    val s = (v.coerceIn(-1f, 1f) * 32767f).toInt()
                    bytes[p++] = (s and 0xFF).toByte()
                    bytes[p++] = ((s shr 8) and 0xFF).toByte()
                    bytes[p++] = (s and 0xFF).toByte()
                    bytes[p++] = ((s shr 8) and 0xFF).toByte()
                }
            }
            raf.write(bytes)
        }
    }

    private fun RandomAccessFile.writeIntLe(v: Int) {
        write(byteArrayOf((v and 0xFF).toByte(), ((v shr 8) and 0xFF).toByte(), ((v shr 16) and 0xFF).toByte(), ((v shr 24) and 0xFF).toByte()))
    }

    private fun RandomAccessFile.writeShortLe(v: Int) {
        write(byteArrayOf((v and 0xFF).toByte(), ((v shr 8) and 0xFF).toByte()))
    }
}
