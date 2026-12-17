package com.music.bitchord.playback.audio

import android.util.Log
import com.music.bitchord.dsp.JamesDspSettings
import com.music.bitchord.dsp.NoopJamesDspCallbacks
import kotlin.math.abs
import kotlin.math.pow

/**
 * Runs the full JamesDSP engine inside Plonker's Float32 DSP chain.
 *
 * The engine is the upstream libjamesdsp build, driven through the same JNI
 * surface RootlessJamesDSP uses, and fed the same [JamesDspSettings] values
 * that app stores in its `dsp_*` preferences.  Nothing is approximated: every
 * module the reference exposes is applied here, in the reference order.
 *
 * ## Fixed internal block
 *
 * libjamesdsp re-plans its convolver whenever the block size changes
 * (`pfloat32Multiplexed` calls `JamesDSPRefreshConvolutions` on every size
 * change).  Media3 hands over buffers whose size varies with the codec and the
 * track, so processing those directly would rebuild the convolution partitions
 * repeatedly and produce audible seams.  Input is therefore accumulated into
 * fixed [BLOCK_FRAMES] chunks and output is drained from a FIFO.  The FIFO adds
 * at most one block of latency (2.7 ms at 48 kHz), constant for the life of the
 * stream.
 *
 * ## Update discipline
 *
 * The settings side publishes an immutable snapshot plus a revision counter.
 * The audio thread picks a snapshot up at a block boundary and applies only the
 * modules whose value actually changed, so dragging one slider does not reload
 * the convolver or recompile a Liveprog script.
 */
class JamesDspProcessor internal constructor(
    private val bridge: Bridge,
) : FloatAudioProcessor {
    constructor() : this(NativeBridge)

    internal interface Bridge {
        val available: Boolean
        fun alloc(): Long
        fun free(handle: Long)
        fun setSampleRate(handle: Long, sampleRate: Float, forceRefresh: Boolean)
        fun processFloat(
            handle: Long,
            input: FloatArray,
            inputOffsetFloats: Int,
            output: FloatArray,
            outputOffsetFloats: Int,
            frameCount: Int,
            blockFrames: Int,
        )
        fun applySettings(handle: Long, old: JamesDspSettings?, next: JamesDspSettings)
    }

    @Volatile
    private var settings: JamesDspSettings = JamesDspSettings()

    @Volatile
    private var revision: Long = 0L

    /** Whether the engine is switched on; [DspChain] stays out of the way when it is not. */
    val isEnabled: Boolean
        get() = settings.enabled

    private var appliedSettings: JamesDspSettings? = null
    private var appliedRevision: Long = -1L

    private var sampleRate: Int = 0
    private var channelCount: Int = 0
    private var engine: Long = 0L
    private var failed: Boolean = false

    private val inFifo = PcmFifo()
    private val outFifo = PcmFifo()

    /** Published by the settings collector; the audio thread picks it up at a block boundary. */
    fun update(next: JamesDspSettings, nextRevision: Long) {
        // Warm the 512-point PEQ merge off the audio thread.
        next.mergedGraphicEq
        settings = next
        revision = nextRevision
    }

    override fun configure(sampleRate: Int, channelCount: Int) {
        releaseEngine()
        this.sampleRate = sampleRate
        this.channelCount = channelCount
        appliedSettings = null
        appliedRevision = -1L
        val capacity = maxOf(AudioBlock.DEFAULT_CAPACITY_FRAMES, 4096) + BLOCK_FRAMES * 2
        inFifo.allocate(capacity)
        outFifo.allocate(capacity)
    }

    override fun process(block: AudioBlock) {
        val target = settings
        if (!target.enabled) {
            // Free the engine so a reverb/convolver tail cannot survive the
            // switch being turned off and reappear later.
            releaseEngine()
            appliedSettings = null
            appliedRevision = -1L
            inFifo.clear()
            outFifo.clear()
            return
        }
        if (block.frameCount <= 0) return
        if (sampleRate <= 0) return

        if (block.channelCount > 2) {
            // The engine is a stereo processor.  Running it over every Atmos
            // channel pair would share one filter/reverb state across an
            // immersive field, so multichannel keeps only the output stage:
            // post-gain and the limiter, both channel independent.
            releaseEngine()
            appliedSettings = null
            applyImmersiveOutput(block, target)
            return
        }

        if (failed) return
        if (engine == 0L && !ensureEngine()) return

        if (appliedSettings !== target || appliedRevision != revision) {
            bridge.applySettings(engine, appliedSettings, target)
            appliedSettings = target
            appliedRevision = revision
        }

        if (block.channelCount == 2) {
            processStereo(block)
        } else {
            processMono(block)
        }
    }

    // ---- processing ------------------------------------------------------

    private fun processStereo(block: AudioBlock) {
        val frames = block.frameCount
        inFifo.prepareAppend(frames)
        System.arraycopy(block.samples, 0, inFifo.data, (inFifo.read + inFifo.count) * 2, frames * 2)
        inFifo.count += frames
        runEngine()
        drain(block, channels = 2)
    }

    private fun processMono(block: AudioBlock) {
        val frames = block.frameCount
        inFifo.prepareAppend(frames)
        val data = inFifo.data
        var write = (inFifo.read + inFifo.count) * 2
        for (frame in 0 until frames) {
            val sample = block.samples[frame]
            data[write++] = sample
            data[write++] = sample
        }
        inFifo.count += frames
        runEngine()
        drain(block, channels = 1)
    }

    /** Processes every complete fixed block currently accumulated in a single bridge call. */
    private fun runEngine() {
        val readyFrames = (inFifo.count / BLOCK_FRAMES) * BLOCK_FRAMES
        if (readyFrames <= 0) return
        outFifo.prepareAppend(readyFrames)
        bridge.processFloat(
            engine,
            inFifo.data,
            inFifo.read * 2,
            outFifo.data,
            (outFifo.read + outFifo.count) * 2,
            readyFrames,
            BLOCK_FRAMES,
        )
        outFifo.count += readyFrames
        inFifo.consume(readyFrames)
    }

    /**
     * Copies exactly [AudioBlock.frameCount] frames back, padding with silence
     * while the first fixed block is still filling.  The padding is the FIFO's
     * constant latency, not a gap in the audio: every later block is delivered
     * from the queue in order.
     */
    private fun drain(block: AudioBlock, channels: Int) {
        val frames = block.frameCount
        val deliverable = minOf(frames, outFifo.count)
        val outData = outFifo.data
        val readStart = outFifo.read * 2
        if (channels == 2) {
            if (deliverable > 0) {
                System.arraycopy(outData, readStart, block.samples, 0, deliverable * 2)
            }
            if (deliverable < frames) {
                block.samples.fill(0f, deliverable * 2, frames * 2)
            }
        } else {
            var write = 0
            var readIdx = readStart
            for (frame in 0 until deliverable) {
                block.samples[write++] = (outData[readIdx] + outData[readIdx + 1]) * 0.5f
                readIdx += 2
            }
            if (deliverable < frames) {
                block.samples.fill(0f, deliverable, frames)
            }
        }
        outFifo.consume(deliverable)
    }

    /**
     * Multichannel output stage: post-gain plus a soft limiter, the only
     * JamesDSP controls that do not depend on a stereo field.
     */
    private fun applyImmersiveOutput(block: AudioBlock, target: JamesDspSettings) {
        val gain = 10.0.pow(target.output.postGain / 20.0).toFloat()
        val threshold = 10.0.pow(target.output.limiterThreshold / 20.0).toFloat()
            .coerceIn(0.01f, 1.0f)
        val headroom = 1.0f - threshold
        val samples = block.samples
        for (index in 0 until block.sampleCount) {
            var sample = samples[index] * gain
            if (!sample.isFinite()) {
                samples[index] = 0f
                continue
            }
            val magnitude = abs(sample)
            if (magnitude > threshold) {
                val over = magnitude - threshold
                val shaped = threshold + headroom * (over / (over + headroom))
                sample = if (sample < 0f) -shaped else shaped
            }
            samples[index] = sample
        }
    }

    // ---- lifecycle -------------------------------------------------------

    override fun flush() {
        // Drop the frames still queued for the pre-seek position, but keep the
        // engine and its applied settings.  Rebuilding the handle here would
        // reload a DDC table or an impulse response on the audio thread at
        // every seek, which is exactly the gap this processor exists to avoid.
        // The reference keeps its engine running across seeks too.
        inFifo.clear()
        outFifo.clear()
        // The bypass path skips process(), so this is where a disabled engine
        // is actually released and its tails cannot come back on re-enable.
        if (!settings.enabled) releaseEngine()
    }

    override fun reset() {
        releaseEngine()
        appliedSettings = null
        appliedRevision = -1L
        failed = false
        sampleRate = 0
        channelCount = 0
        inFifo.reset()
        outFifo.reset()
    }

    private fun ensureEngine(): Boolean {
        if (failed) return false
        if (!bridge.available) {
            failed = true
            Log.w(TAG, "DSP enabled but native library is unavailable; bypassing")
            return false
        }
        engine = bridge.alloc()
        if (engine == 0L) {
            failed = true
            Log.w(TAG, "DSP engine allocation failed; bypassing")
            return false
        }
        bridge.setSampleRate(engine, sampleRate.toFloat(), false)
        appliedSettings = null
        appliedRevision = -1L
        return true
    }

    private fun releaseEngine() {
        if (engine != 0L) {
            bridge.free(engine)
            engine = 0L
        }
    }

    private class PcmFifo {
        var data: FloatArray = FloatArray(0)
        var read: Int = 0
        var count: Int = 0

        fun allocate(capacityFrames: Int) {
            data = FloatArray(capacityFrames * 2)
            read = 0
            count = 0
        }

        fun clear() {
            read = 0
            count = 0
        }

        fun reset() {
            data = FloatArray(0)
            read = 0
            count = 0
        }

        fun prepareAppend(incomingFrames: Int) {
            if (count == 0) {
                read = 0
                if (incomingFrames * 2 <= data.size) return
            }
            if ((read + count + incomingFrames) * 2 <= data.size) return
            if ((count + incomingFrames) * 2 <= data.size) {
                System.arraycopy(data, read * 2, data, 0, count * 2)
                read = 0
                return
            }
            val needed = (count + incomingFrames + BLOCK_FRAMES) * 2
            val next = FloatArray(maxOf(needed, data.size * 2))
            if (count > 0) {
                System.arraycopy(data, read * 2, next, 0, count * 2)
            }
            data = next
            read = 0
        }

        fun consume(frames: Int) {
            read += frames
            count -= frames
            if (count == 0) read = 0
        }
    }

    private object NativeBridge : Bridge {
        override val available: Boolean get() = JamesDspNative.available
        override fun alloc(): Long = JamesDspNative.nativeAlloc(NoopJamesDspCallbacks)
        override fun free(handle: Long) = JamesDspNative.nativeFree(handle)
        override fun setSampleRate(handle: Long, sampleRate: Float, forceRefresh: Boolean) =
            JamesDspNative.nativeSetSampleRate(handle, sampleRate, forceRefresh)

        override fun processFloat(
            handle: Long,
            input: FloatArray,
            inputOffsetFloats: Int,
            output: FloatArray,
            outputOffsetFloats: Int,
            frameCount: Int,
            blockFrames: Int,
        ) = JamesDspNative.nativeProcessFloat(
            handle,
            input,
            inputOffsetFloats,
            output,
            outputOffsetFloats,
            frameCount,
            blockFrames,
        )

        /**
         * Applies only the modules that changed. Mirrors the order and the exact
         * native calls of RootlessJamesDSP's `JamesDspBaseEngine.syncPreferences`.
         */
        override fun applySettings(handle: Long, old: JamesDspSettings?, next: JamesDspSettings) {
            if (old == null || old.output != next.output) {
                JamesDspNative.nativeSetLimiter(
                    handle,
                    next.output.limiterThreshold,
                    next.output.limiterRelease,
                )
                JamesDspNative.nativeSetPostGain(handle, next.output.postGain)
            }

            if (old == null || old.compander != next.compander) {
                val (freq, gain) = JamesDspSettings.parseCompanderResponse(next.compander.response)
                JamesDspNative.nativeSetCompander(
                    handle,
                    next.compander.enabled,
                    next.compander.timeConstant,
                    next.compander.granularity,
                    next.compander.tfTransform,
                    concat(freq, gain),
                )
            }

            if (old == null || old.bass != next.bass) {
                JamesDspNative.nativeSetBassBoost(
                    handle,
                    next.bass.enabled,
                    next.bass.maxGain,
                )
            }

            if (old == null || old.equalizer != next.equalizer) {
                val (gains, frequencies) = JamesDspSettings.parseEqBands(next.equalizer.bands)
                JamesDspNative.nativeSetMultiEqualizer(
                    handle,
                    next.equalizer.enabled,
                    next.equalizer.filterType,
                    next.equalizer.interpolation,
                    // libjamesdsp takes the frequency axis first, then the gains.
                    concat(frequencies, gains),
                )
            }

            if (old == null || old.graphicEq != next.graphicEq || old.parametricEq != next.parametricEq) {
                val merged = next.mergedGraphicEq
                JamesDspNative.nativeSetGraphicEq(
                    handle,
                    merged.contains("GraphicEQ:", ignoreCase = true) && merged.length > 12,
                    merged,
                )
            }

            if (old == null || old.reverb != next.reverb) {
                JamesDspNative.nativeSetReverb(handle, next.reverb.enabled, next.reverb.preset)
            }

            if (old == null || old.stereoWide != next.stereoWide) {
                JamesDspNative.nativeSetStereoEnhancement(
                    handle,
                    next.stereoWide.enabled,
                    next.stereoWide.level,
                )
            }

            if (old == null || old.crossfeed != next.crossfeed) {
                if (next.crossfeed.mode == CUSTOM_CROSSFEED_MODE) {
                    JamesDspNative.nativeSetCrossfeed(
                        handle,
                        next.crossfeed.enabled,
                        CUSTOM_CROSSFEED_MODE,
                        next.crossfeed.customFcut,
                        next.crossfeed.customFeed,
                    )
                } else {
                    JamesDspNative.nativeSetCrossfeed(
                        handle,
                        next.crossfeed.enabled,
                        next.crossfeed.mode,
                        0,
                        0,
                    )
                }
            }

            if (old == null || old.tube != next.tube) {
                JamesDspNative.nativeSetVacuumTube(handle, next.tube.enabled, next.tube.drive)
            }

            if (old == null || old.ddc != next.ddc) {
                JamesDspNative.nativeSetVdc(
                    handle,
                    next.ddc.enabled && next.ddc.contents != null,
                    next.ddc.contents ?: "",
                )
            }

            if (old == null || old.liveprog != next.liveprog) {
                val script = next.liveprog.script
                if (script.isNullOrBlank()) {
                    JamesDspNative.nativeSetLiveprog(handle, false, "", "")
                } else {
                    JamesDspNative.nativeSetLiveprog(
                        handle,
                        next.liveprog.enabled,
                        next.liveprog.scriptName,
                        script,
                    )
                }
            }

            if (old == null || old.convolver != next.convolver) {
                val convolver = next.convolver
                if (convolver.enabled && convolver.impulse != null && convolver.frames > 0) {
                    JamesDspNative.nativeSetConvolver(
                        handle,
                        true,
                        convolver.impulse,
                        convolver.channels,
                        convolver.frames,
                    )
                } else {
                    JamesDspNative.nativeSetConvolver(
                        handle,
                        false,
                        FloatArray(0),
                        0,
                        0,
                    )
                }
            }
        }

        private fun concat(first: DoubleArray, second: DoubleArray): DoubleArray {
            val out = DoubleArray(first.size + second.size)
            System.arraycopy(first, 0, out, 0, first.size)
            System.arraycopy(second, 0, out, first.size, second.size)
            return out
        }
    }

    private companion object {
        const val TAG = "JamesDspProcessor"

        /**
         * libjamesdsp's own preferred processing block.  Fixed here so the
         * convolver's partition layout is planned once per stream instead of
         * once per decoder buffer size.
         */
        const val BLOCK_FRAMES = 128

        /** Crossfeed mode 99 is the custom fcut/feed pair. */
        const val CUSTOM_CROSSFEED_MODE = 99
    }
}
