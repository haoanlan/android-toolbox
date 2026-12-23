package com.haoanlan.toolbox.media.interp

import android.content.Context
import android.graphics.SurfaceTexture
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaCodecList
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMuxer
import android.net.Uri
import android.os.Handler
import android.os.HandlerThread
import android.os.SystemClock
import android.util.Log
import android.view.Surface
import com.haoanlan.toolbox.media.interp.ai.AiBackend
import com.haoanlan.toolbox.media.interp.ai.AiInterpolator
import com.haoanlan.toolbox.media.interp.ai.AiModel
import com.haoanlan.toolbox.media.interp.ai.ModelStore
import java.io.File
import java.nio.ByteBuffer
import kotlin.coroutines.cancellation.CancellationException
import kotlin.math.roundToInt
import kotlin.math.roundToLong

enum class OutputCodec(val mime: String) {
    AVC(MediaFormat.MIMETYPE_VIDEO_AVC),
    HEVC(MediaFormat.MIMETYPE_VIDEO_HEVC),
}

object TargetFps {
    const val DEFAULT = 60
    fun sanitize(target: Int): Int = target.coerceIn(24, 120)
}

data class EncoderPlan(val mime: String, val width: Int, val height: Int)

internal data class EncoderChoice(val name: String, val width: Int, val height: Int, val configFps: Int)

data class InterpolationOptions(
    val mode: InterpolationMode = InterpolationMode.DEFAULT,
    val codec: OutputCodec = OutputCodec.AVC,
    val targetFps: Int = TargetFps.DEFAULT,
    val highQuality: Boolean = false,
)

enum class Stage { DOWNLOADING_MODEL, PREPARING_MODEL, PROCESSING }

data class InterpolationProgress(
    val fraction: Float,
    val framesWritten: Int,
    val renderFps: Float,
    val etaSeconds: Long,
    val stage: Stage = Stage.PROCESSING,
    val backend: AiBackend? = null,
    val modelName: String? = null,
)

data class InterpolationResult(
    val width: Int,
    val height: Int,
    val sourceWidth: Int,
    val sourceHeight: Int,
    val targetFps: Int,
    val frames: Int,
    val durationUs: Long,
    val audioCopied: Boolean,
    val hadAudio: Boolean,
)

/**
 * MediaExtractor -> MediaCodec decoder -> SurfaceTexture -> OpenGL ES block-matching
 * interpolation -> MediaCodec encoder -> MediaMuxer, with original audio copied sample by sample.
 * Adapted from mininxd/interpolate-app (MIT).
 */
class VideoInterpolator(
    private val context: Context,
    private val input: Uri,
    private val output: File,
    private val options: InterpolationOptions,
    private val onProgress: (InterpolationProgress) -> Unit,
    private val isCancelled: () -> Boolean = { false },
) {
    fun run(): InterpolationResult {
        val extractor = MediaExtractor()
        var audioExtractor: MediaExtractor? = null
        var decoder: MediaCodec? = null
        var encoder: MediaCodec? = null
        var encoderSurface: Surface? = null
        var egl: EglCore? = null
        var renderer: FrameRenderer? = null
        var surfaceTexture: SurfaceTexture? = null
        var decoderSurface: Surface? = null
        var muxer: MediaMuxer? = null
        var ai: AiInterpolator? = null
        val callbackThread = HandlerThread("frame-interp").apply { start() }
        var success = false
        try {
            extractor.setDataSource(context, input, null)
            val videoTrack = (0 until extractor.trackCount).firstOrNull {
                extractor.getTrackFormat(it).getString(MediaFormat.KEY_MIME)?.startsWith("video/") == true
            } ?: throw IllegalArgumentException("没有找到视频轨道")
            extractor.selectTrack(videoTrack)
            val inFormat = extractor.getTrackFormat(videoTrack)
            val inMime = inFormat.getString(MediaFormat.KEY_MIME)!!
            val srcW = inFormat.getInteger(MediaFormat.KEY_WIDTH)
            val srcH = inFormat.getInteger(MediaFormat.KEY_HEIGHT)
            val rotation = if (inFormat.containsKey(MediaFormat.KEY_ROTATION)) inFormat.getInteger(MediaFormat.KEY_ROTATION) else 0
            val durationUs = if (inFormat.containsKey(MediaFormat.KEY_DURATION)) inFormat.getLong(MediaFormat.KEY_DURATION) else 0L
            val fps = TargetFps.sanitize(options.targetFps)
            val mode = options.mode

            // Original audio is copied sample by sample.
            var audioFormat: MediaFormat? = null
            run {
                val probe = MediaExtractor()
                probe.setDataSource(context, input, null)
                val audioTrack = (0 until probe.trackCount).firstOrNull {
                    probe.getTrackFormat(it).getString(MediaFormat.KEY_MIME)?.startsWith("audio/") == true
                }
                if (audioTrack != null) {
                    probe.selectTrack(audioTrack)
                    audioFormat = probe.getTrackFormat(audioTrack)
                    audioExtractor = probe
                } else {
                    probe.release()
                }
            }

            if (mode == InterpolationMode.RIFE) {
                val model = AiModel.RIFE
                val file = ModelStore.ensure(
                    context,
                    model,
                    onProgress = { f ->
                        onProgress(InterpolationProgress(f, 0, 0f, -1, Stage.DOWNLOADING_MODEL, modelName = model.displayName))
                    },
                    isCancelled = isCancelled,
                )
                if (isCancelled()) throw CancellationException("已取消")
                ai = AiInterpolator.create(context, model, file) { backend ->
                    onProgress(InterpolationProgress(0f, 0, 0f, -1, Stage.PREPARING_MODEL, backend, model.displayName))
                }
            }

            val picked = pickEncoder(options.codec.mime, srcW, srcH, fps)
                ?.let { options.codec.mime to it }
                ?: pickEncoder(MediaFormat.MIMETYPE_VIDEO_AVC, srcW, srcH, fps)
                    ?.let { MediaFormat.MIMETYPE_VIDEO_AVC to it }
                ?: throw IllegalStateException("没有可用的视频编码器")
            val outMime = picked.first
            val choice = picked.second
            val enc = MediaCodec.createByCodecName(choice.name)
            encoder = enc
            val bitrate = chooseBitrate(enc.codecInfo, outMime, choice.width, choice.height, fps)
            val outFormat = MediaFormat.createVideoFormat(outMime, choice.width, choice.height).apply {
                setInteger(MediaFormat.KEY_COLOR_FORMAT, MediaCodecInfo.CodecCapabilities.COLOR_FormatSurface)
                setInteger(MediaFormat.KEY_BIT_RATE, bitrate)
                setInteger(MediaFormat.KEY_FRAME_RATE, choice.configFps)
                setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, 1)
            }
            enc.configure(outFormat, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
            val inputSurface = enc.createInputSurface()
            encoderSurface = inputSurface
            enc.start()

            val eglCore = EglCore(inputSurface)
            egl = eglCore
            val gl = FrameRenderer(
                srcW, srcH, choice.width, choice.height, mode, options.highQuality,
                ai?.width ?: 0, ai?.height ?: 0,
            )
            renderer = gl
            val driver = ai?.let { AiDriver(mode, options.highQuality, it, gl) }
            fun ingest(matrix: FloatArray) {
                gl.ingest(matrix)
                driver?.push(gl.readAiInput())
            }
            val waiter = FrameWaiter()
            val st = SurfaceTexture(gl.oesTexture)
            surfaceTexture = st
            st.setDefaultBufferSize(srcW, srcH)
            st.setOnFrameAvailableListener(waiter, Handler(callbackThread.looper))
            decoderSurface = Surface(st)

            inFormat.setInteger(MediaFormat.KEY_ROTATION, 0)
            val dec = MediaCodec.createDecoderByType(inMime)
            decoder = dec
            dec.configure(inFormat, decoderSurface, null, 0)
            dec.start()

            val mux = MediaMuxer(output.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
            muxer = mux
            if (rotation != 0) mux.setOrientationHint(rotation)

            val state = MuxState(mux, audioExtractor, audioFormat)
            val frameIntervalUs = 1_000_000.0 / fps
            val texMatrix = FloatArray(16)
            val info = MediaCodec.BufferInfo()
            val startClock = SystemClock.elapsedRealtime()
            var lastReport = 0L

            var inputDone = false
            var decodeDone = false
            var havePrev = false
            var firstPts = 0L
            var prevPts = 0L
            var lastDelta = (1_000_000.0 / 30).toLong()
            var outIndex = 0L
            var framesWritten = 0
            var missedFrames = 0

            fun outTime(): Double = firstPts + outIndex * frameIntervalUs

            fun emit(ptsUs: Long) {
                eglCore.setPresentationTime(ptsUs)
                eglCore.swapBuffers()
                framesWritten++
                state.drainEncoder(enc, endOfStream = false)
                val now = SystemClock.elapsedRealtime()
                if (now - lastReport > 250) {
                    lastReport = now
                    val elapsed = (now - startClock).coerceAtLeast(1) / 1000f
                    val fraction = if (durationUs > 0) {
                        ((ptsUs - firstPts).toFloat() / durationUs).coerceIn(0f, 1f)
                    } else 0f
                    val rate = framesWritten / elapsed
                    val totalFrames = if (durationUs > 0) durationUs / frameIntervalUs else 0.0
                    val eta = if (rate > 0 && totalFrames > 0) {
                        ((totalFrames - framesWritten) / rate).roundToLong().coerceAtLeast(0)
                    } else -1
                    onProgress(InterpolationProgress(fraction, framesWritten, rate, eta))
                }
            }

            while (!decodeDone) {
                if (isCancelled()) throw CancellationException("已取消")
                if (!inputDone) {
                    val inIdx = dec.dequeueInputBuffer(10_000)
                    if (inIdx >= 0) {
                        val buf = dec.getInputBuffer(inIdx)!!
                        val size = extractor.readSampleData(buf, 0)
                        if (size < 0) {
                            dec.queueInputBuffer(inIdx, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                            inputDone = true
                        } else {
                            dec.queueInputBuffer(inIdx, 0, size, extractor.sampleTime, 0)
                            extractor.advance()
                        }
                    }
                }

                val outIdx = dec.dequeueOutputBuffer(info, 10_000)
                if (outIdx >= 0) {
                    val eos = info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0
                    val render = info.size != 0
                    val pts = info.presentationTimeUs
                    dec.releaseOutputBuffer(outIdx, render)
                    if (render) {
                        if (waiter.await(2_500)) {
                            missedFrames = 0
                            st.updateTexImage()
                            st.getTransformMatrix(texMatrix)
                            if (!havePrev) {
                                ingest(texMatrix)
                                gl.advance()
                                havePrev = true
                                firstPts = pts
                                prevPts = pts
                            } else if (pts > prevPts) {
                                ingest(texMatrix)
                                while (outTime() < pts) {
                                    val t = outTime()
                                    if (t >= prevPts) {
                                        val phase = ((t - prevPts) / (pts - prevPts)).toFloat()
                                        if (driver != null) {
                                            if (isCancelled()) throw CancellationException("已取消")
                                            driver.render(phase)
                                        } else {
                                            gl.renderOutput(phase)
                                        }
                                        emit(t.roundToLong())
                                    }
                                    outIndex++
                                }
                                lastDelta = pts - prevPts
                                prevPts = pts
                                gl.advance()
                            }
                        } else if (++missedFrames > 8) {
                            throw IllegalStateException("解码器长时间没有输出帧")
                        } else {
                            Log.w(TAG, "Frame wait timed out at $pts")
                        }
                    }
                    if (eos) decodeDone = true
                }
                state.drainEncoder(enc, endOfStream = false)
            }

            if (!havePrev) throw IllegalStateException("视频没有可解码帧")

            val endPts = prevPts + lastDelta.coerceAtLeast(1)
            while (outTime() < endPts) {
                if (isCancelled()) throw CancellationException("已取消")
                gl.renderOutput(0f, usePrevOnly = true)
                emit(outTime().roundToLong())
                outIndex++
            }

            enc.signalEndOfInputStream()
            state.drainEncoder(enc, endOfStream = true)
            state.finishAudio()
            mux.stop()
            success = true
            onProgress(InterpolationProgress(1f, framesWritten, 0f, 0, Stage.PROCESSING, ai?.backend))
            return InterpolationResult(
                width = choice.width,
                height = choice.height,
                sourceWidth = srcW,
                sourceHeight = srcH,
                targetFps = fps,
                frames = framesWritten,
                durationUs = endPts - firstPts,
                audioCopied = state.audioTrack >= 0,
                hadAudio = audioFormat != null,
            )
        } finally {
            runCatching { decoder?.stop() }
            runCatching { decoder?.release() }
            runCatching { encoder?.stop() }
            runCatching { encoder?.release() }
            runCatching { muxer?.release() }
            runCatching { ai?.close() }
            runCatching { renderer?.release() }
            runCatching { decoderSurface?.release() }
            runCatching { surfaceTexture?.release() }
            runCatching { egl?.release() }
            runCatching { encoderSurface?.release() }
            runCatching { extractor.release() }
            runCatching { audioExtractor?.release() }
            callbackThread.quitSafely()
            if (!success) output.delete()
        }
    }

    private class AiDriver(
        private val mode: InterpolationMode,
        private val recursive: Boolean,
        private val ai: AiInterpolator,
        private val gl: FrameRenderer,
    ) {
        private var prev: FloatArray? = null
        private var next: FloatArray? = null
        private val nodes = HashMap<Int, FloatArray>()
        private var uploaded = -1

        fun push(frame: FloatArray) {
            prev = next
            next = frame
            nodes.clear()
            uploaded = -1
        }

        fun render(t: Float) {
            if (prev == null || t <= 0.001f) {
                gl.renderOutput(0f)
                return
            }
            when {
                mode == InterpolationMode.RIFE && !recursive -> {
                    upload(GRID / 2)
                    if (t < 0.5f) gl.renderAi(t, AiLayer.PREV, AiLayer.AI, t * 2f)
                    else gl.renderAi(t, AiLayer.AI, AiLayer.NEXT, t * 2f - 1f)
                }
                mode == InterpolationMode.FILM -> {
                    gl.uploadAi(ai.interpolate(prev!!, next!!, t))
                    uploaded = -1
                    gl.renderAi(t, AiLayer.AI, AiLayer.AI, 0f)
                }
                else -> {
                    val k = (t * GRID).roundToInt()
                    when {
                        k <= 0 -> gl.renderOutput(0f)
                        k >= GRID -> gl.renderOutput(1f)
                        else -> {
                            upload(k)
                            gl.renderAi(k.toFloat() / GRID, AiLayer.AI, AiLayer.AI, 0f)
                        }
                    }
                }
            }
        }

        private fun upload(k: Int) {
            if (uploaded == k) return
            gl.uploadAi(node(k))
            uploaded = k
        }

        private fun node(k: Int): FloatArray = when {
            k <= 0 -> prev!!
            k >= GRID -> next!!
            else -> nodes[k] ?: run {
                val step = k and -k
                ai.interpolate(node(k - step), node(k + step), 0.5f).also { nodes[k] = it }
            }
        }

        companion object {
            const val GRID = 8
        }
    }

    private class MuxState(
        private val muxer: MediaMuxer,
        private val audio: MediaExtractor?,
        private val audioFormat: MediaFormat?,
    ) {
        var videoTrack = -1
        var audioTrack = -1
        private var started = false
        private val info = MediaCodec.BufferInfo()
        private val audioInfo = MediaCodec.BufferInfo()
        private val audioBuffer: ByteBuffer by lazy {
            val max = audioFormat?.takeIf { it.containsKey(MediaFormat.KEY_MAX_INPUT_SIZE) }
                ?.getInteger(MediaFormat.KEY_MAX_INPUT_SIZE) ?: 0
            ByteBuffer.allocateDirect(maxOf(max, 256 * 1024))
        }

        fun drainEncoder(encoder: MediaCodec, endOfStream: Boolean) {
            var idleLoops = 0
            while (true) {
                val idx = encoder.dequeueOutputBuffer(info, if (endOfStream) 10_000 else 0)
                when {
                    idx == MediaCodec.INFO_TRY_AGAIN_LATER -> {
                        if (!endOfStream || ++idleLoops > 500) return
                    }
                    idx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                        check(!started) { "Encoder format changed twice" }
                        videoTrack = muxer.addTrack(encoder.outputFormat)
                        if (audioFormat != null) {
                            audioTrack = try {
                                muxer.addTrack(audioFormat)
                            } catch (e: Exception) {
                                Log.w(TAG, "Audio track not supported by MP4 muxer, skipping", e)
                                -1
                            }
                        }
                        muxer.start()
                        started = true
                    }
                    idx >= 0 -> {
                        idleLoops = 0
                        val buf = encoder.getOutputBuffer(idx)!!
                        if (info.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG != 0) info.size = 0
                        if (info.size > 0 && started) {
                            buf.position(info.offset)
                            buf.limit(info.offset + info.size)
                            muxer.writeSampleData(videoTrack, buf, info)
                            pumpAudio(info.presentationTimeUs)
                        }
                        encoder.releaseOutputBuffer(idx, false)
                        if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) return
                    }
                }
            }
        }

        private fun pumpAudio(untilUs: Long) {
            val ex = audio ?: return
            if (audioTrack < 0 || !started) return
            while (true) {
                if (ex.sampleTrackIndex < 0) return
                val t = ex.sampleTime
                if (t > untilUs) return
                if (t < 0) {
                    ex.advance()
                    continue
                }
                audioBuffer.clear()
                val size = ex.readSampleData(audioBuffer, 0)
                if (size < 0) return
                audioInfo.set(
                    0, size, t,
                    if (ex.sampleFlags and MediaExtractor.SAMPLE_FLAG_SYNC != 0) MediaCodec.BUFFER_FLAG_KEY_FRAME else 0,
                )
                muxer.writeSampleData(audioTrack, audioBuffer, audioInfo)
                ex.advance()
            }
        }

        fun finishAudio() {
            check(started) { "Encoder produced no output" }
            pumpAudio(Long.MAX_VALUE)
        }
    }

    private class FrameWaiter : SurfaceTexture.OnFrameAvailableListener {
        private val lock = Object()
        private var available = false

        override fun onFrameAvailable(surfaceTexture: SurfaceTexture) {
            synchronized(lock) {
                available = true
                lock.notifyAll()
            }
        }

        fun await(timeoutMs: Long): Boolean = synchronized(lock) {
            val deadline = SystemClock.elapsedRealtime() + timeoutMs
            while (!available) {
                val remaining = deadline - SystemClock.elapsedRealtime()
                if (remaining <= 0) return false
                lock.wait(remaining)
            }
            available = false
            true
        }
    }

    companion object {
        private const val TAG = "VideoInterpolator"

        internal fun pickEncoder(mime: String, width: Int, height: Int, fps: Int): EncoderChoice? {
            val candidates = MediaCodecList(MediaCodecList.REGULAR_CODECS).codecInfos
                .filter { info -> info.isEncoder && info.supportedTypes.any { it.equals(mime, ignoreCase = true) } }
                .sortedBy { if (it.isHardwareAccelerated) 0 else 1 }
                .mapNotNull { info ->
                    runCatching { info.getCapabilitiesForType(mime).videoCapabilities }
                        .getOrNull()?.let { info.name to it }
                }
            fun aligned(caps: MediaCodecInfo.VideoCapabilities, scale: Double): Pair<Int, Int> =
                align((width * scale).roundToInt(), caps.widthAlignment.coerceAtLeast(2)) to
                    align((height * scale).roundToInt(), caps.heightAlignment.coerceAtLeast(2))

            for ((name, caps) in candidates) {
                val (w, h) = aligned(caps, 1.0)
                if (w >= 64 && h >= 64 && caps.isSizeSupported(w, h) &&
                    runCatching { caps.areSizeAndRateSupported(w, h, fps.toDouble()) }.getOrDefault(false)
                ) {
                    return EncoderChoice(name, w, h, fps)
                }
            }
            val ladder = listOf(fps, 120, 90, 60, 50, 48, 30, 25, 24, 20, 15, 10, 5, 2, 1)
                .filter { it in 1 until fps }.distinct().sortedDescending()
            for ((name, caps) in candidates) {
                val (w, h) = aligned(caps, 1.0)
                if (w < 64 || h < 64 || !caps.isSizeSupported(w, h)) continue
                for (cfg in ladder) {
                    if (runCatching { caps.areSizeAndRateSupported(w, h, cfg.toDouble()) }.getOrDefault(false)) {
                        return EncoderChoice(name, w, h, cfg)
                    }
                }
            }
            for ((name, caps) in candidates) {
                var scale = 1.0
                repeat(12) {
                    val (w, h) = aligned(caps, scale)
                    if (w >= 64 && h >= 64 && caps.isSizeSupported(w, h) &&
                        runCatching { caps.areSizeAndRateSupported(w, h, fps.toDouble()) }.getOrDefault(false)
                    ) {
                        return EncoderChoice(name, w, h, fps)
                    }
                    scale *= 0.85
                }
            }
            return null
        }

        private fun align(v: Int, a: Int): Int = maxOf(a, v / a * a)

        private fun chooseBitrate(info: MediaCodecInfo, mime: String, w: Int, h: Int, fps: Int): Int {
            val bpp = if (mime == MediaFormat.MIMETYPE_VIDEO_HEVC) 0.07 else 0.11
            val target = (w.toDouble() * h * fps * bpp).toInt()
            val range = runCatching { info.getCapabilitiesForType(mime).videoCapabilities?.bitrateRange }.getOrNull()
            return range?.clamp(target) ?: target
        }
    }
}
