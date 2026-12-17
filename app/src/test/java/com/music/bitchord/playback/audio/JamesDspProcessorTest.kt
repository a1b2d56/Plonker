package com.music.bitchord.playback.audio

import com.music.bitchord.dsp.JamesDspSettings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.pow

class JamesDspProcessorTest {

    @Test
    fun `immersive audio bypasses tone and space stages but keeps gain`() {
        val processor = JamesDspProcessor()
        processor.configure(48_000, 6)
        processor.update(
            JamesDspSettings(
                enabled = true,
                bass = JamesDspSettings.Bass(enabled = true, maxGain = 15f),
                stereoWide = JamesDspSettings.StereoWide(enabled = true, level = 75f),
                tube = JamesDspSettings.VacuumTube(enabled = true, drive = 12f),
                reverb = JamesDspSettings.Reverb(enabled = true, preset = 3),
                output = JamesDspSettings.OutputControl(postGain = 6f),
            ),
            nextRevision = 1L,
        )

        val block = AudioBlock(channelCount = 6, capacityFrames = 4)
        for (frame in 0 until 4) {
            for (channel in 0 until 6) {
                block.samples[frame * 6 + channel] = if (channel % 2 == 0) 0.25f else -0.25f
            }
        }
        block.reset(4)

        processor.process(block)

        // +6 dB is a factor of 10^(6/20) — 1.99526, not exactly 2. No bass,
        // widening, tube or reverb stage may touch an immersive channel field.
        val gain = 10.0.pow(6.0 / 20.0).toFloat()
        for (frame in 0 until 4) {
            for (channel in 0 until 6) {
                val expected = if (channel % 2 == 0) 0.25f * gain else -0.25f * gain
                assertEquals(expected, block.samples[frame * 6 + channel], 1e-6f)
            }
        }
    }

    @Test
    fun `immersive limiter never exceeds full scale`() {
        val processor = JamesDspProcessor()
        processor.configure(48_000, 6)
        processor.update(
            JamesDspSettings(
                enabled = true,
                output = JamesDspSettings.OutputControl(
                    limiterThreshold = -0.1f,
                    postGain = 15f,
                ),
            ),
            nextRevision = 1L,
        )

        val block = AudioBlock(channelCount = 6, capacityFrames = 2)
        for (index in 0 until block.samples.size) block.samples[index] = 0.9f
        block.reset(2)

        processor.process(block)

        for (index in 0 until block.sampleCount) {
            assertTrue(block.samples[index] <= 1f)
            assertTrue(block.samples[index] >= -1f)
        }
    }

    @Test
    fun `disabled processor leaves the block untouched`() {
        val processor = JamesDspProcessor()
        processor.configure(48_000, 2)
        processor.update(JamesDspSettings(enabled = false), nextRevision = 1L)

        val block = AudioBlock(channelCount = 2, capacityFrames = 8)
        for (index in 0 until block.samples.size) block.samples[index] = index * 0.01f
        block.reset(8)

        processor.process(block)

        for (index in 0 until block.sampleCount) {
            assertEquals(index * 0.01f, block.samples[index], 0f)
        }
    }

    @Test
    fun `enabled processor without a native library passes audio through`() {
        // On a JVM host the .so cannot be loaded; the processor must back off
        // to a passthrough rather than silence the stream.
        val processor = JamesDspProcessor()
        processor.configure(48_000, 2)
        processor.update(
            JamesDspSettings(
                enabled = true,
                bass = JamesDspSettings.Bass(enabled = true, maxGain = 15f),
            ),
            nextRevision = 1L,
        )

        val block = AudioBlock(channelCount = 2, capacityFrames = 8)
        for (index in 0 until block.samples.size) block.samples[index] = index * 0.01f
        block.reset(8)

        processor.process(block)

        for (index in 0 until block.sampleCount) {
            assertEquals(index * 0.01f, block.samples[index], 0f)
        }
    }

    @Test
    fun `batches multi-block frames in a single bridge call and preserves FIFO continuity across non-multiple buffers`() {
        var bridgeCalls = 0
        val processedFrameBatches = mutableListOf<Int>()
        val bridge = object : JamesDspProcessor.Bridge {
            override val available: Boolean = true
            override fun alloc(): Long = 42L
            override fun free(handle: Long) {}
            override fun setSampleRate(handle: Long, sampleRate: Float, forceRefresh: Boolean) {}
            override fun applySettings(handle: Long, old: JamesDspSettings?, next: JamesDspSettings) {}
            override fun processFloat(
                handle: Long,
                input: FloatArray,
                inputOffsetFloats: Int,
                output: FloatArray,
                outputOffsetFloats: Int,
                frameCount: Int,
                blockFrames: Int,
            ) {
                bridgeCalls++
                processedFrameBatches += frameCount
                assertEquals(0, frameCount % blockFrames)
                // Transform deterministically by doubling every processed sample.
                for (i in 0 until frameCount * 2) {
                    output[outputOffsetFloats + i] = input[inputOffsetFloats + i] * 2f
                }
            }
        }

        val processor = JamesDspProcessor(bridge)
        processor.configure(48_000, 2)
        processor.update(JamesDspSettings(enabled = true), nextRevision = 1L)

        // Feed irregular buffer sizes that wrap/compact both FIFOs many times (total > 8,192 frames).
        // Starting with 127 frames establishes the fixed 127-frame latency cushion so every
        // subsequent arbitrary chunk size delivers continuous non-zero audio without gaps.
        val sizes = listOf(127, 1024, 300, 97, 2500, 513, 1999, 64, 1500, 1700)
        val block = AudioBlock(channelCount = 2, capacityFrames = 2600)
        val observedOutputs = mutableListOf<Float>()
        var nextSampleValue = 1

        for (frames in sizes) {
            for (i in 0 until frames * 2) {
                block.samples[i] = nextSampleValue++.toFloat()
            }
            block.reset(frames)
            processor.process(block)
            for (i in 0 until frames * 2) {
                observedOutputs += block.samples[i]
            }
        }

        // Batching check: only the 8 buffers where buffered frames reached >= 128 triggered a bridge call
        // (127-frame prime and 32 + 64 = 96-frame buffer made 0), batching all 76 blocks into 8 calls.
        assertEquals(8, bridgeCalls)
        assertEquals((sizes.sum() / 128) * 128, processedFrameBatches.sum())
        assertTrue(processedFrameBatches.any { it >= 2048 })

        val latencySamples = 127 * 2
        for (i in 0 until latencySamples) {
            assertEquals("Expected startup silence at $i", 0f, observedOutputs[i], 0f)
        }
        val deliveredSamples = observedOutputs.size - latencySamples
        for (i in 0 until deliveredSamples) {
            val expected = (i + 1) * 2f
            assertEquals("Mismatch at sample $i", expected, observedOutputs[latencySamples + i], 0f)
        }
    }

    @Test
    fun `initial partial buffer pads with silence until first 128-frame block fills then delivers continuously`() {
        val bridge = object : JamesDspProcessor.Bridge {
            override val available: Boolean = true
            override fun alloc(): Long = 42L
            override fun free(handle: Long) {}
            override fun setSampleRate(handle: Long, sampleRate: Float, forceRefresh: Boolean) {}
            override fun applySettings(handle: Long, old: JamesDspSettings?, next: JamesDspSettings) {}
            override fun processFloat(
                handle: Long,
                input: FloatArray,
                inputOffsetFloats: Int,
                output: FloatArray,
                outputOffsetFloats: Int,
                frameCount: Int,
                blockFrames: Int,
            ) {
                for (i in 0 until frameCount * 2) {
                    output[outputOffsetFloats + i] = input[inputOffsetFloats + i]
                }
            }
        }

        val processor = JamesDspProcessor(bridge)
        processor.configure(48_000, 2)
        processor.update(JamesDspSettings(enabled = true), nextRevision = 1L)

        // Buffer 1: 64 frames (< 128), so output must be silence while the first block accumulates.
        val b1 = AudioBlock(channelCount = 2, capacityFrames = 200)
        for (i in 0 until 64 * 2) b1.samples[i] = (i + 1).toFloat()
        b1.reset(64)
        processor.process(b1)
        for (i in 0 until 64 * 2) assertEquals(0f, b1.samples[i], 0f)

        // Buffer 2: 200 frames -> total queued 264 frames -> processes 256 frames (2 blocks).
        // drain(200) delivers frames [1..200], leaving 56 frames in outFifo and 8 frames in inFifo.
        val b2 = AudioBlock(channelCount = 2, capacityFrames = 200)
        for (i in 0 until 200 * 2) b2.samples[i] = (64 * 2 + i + 1).toFloat()
        b2.reset(200)
        processor.process(b2)
        for (i in 0 until 200 * 2) assertEquals((i + 1).toFloat(), b2.samples[i], 0f)

        // Buffer 3: 184 frames -> total queued 192 -> processes 128 -> outFifo had 56 + 128 = 184 frames!
        // drain(184) must continue seamlessly at frame 201 through 384.
        val b3 = AudioBlock(channelCount = 2, capacityFrames = 200)
        for (i in 0 until 184 * 2) b3.samples[i] = ((64 + 200) * 2 + i + 1).toFloat()
        b3.reset(184)
        processor.process(b3)
        for (i in 0 until 184 * 2) assertEquals((200 * 2 + i + 1).toFloat(), b3.samples[i], 0f)
    }
}
