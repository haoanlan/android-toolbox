package com.haoanlan.toolbox.media

import com.arthenica.ffmpegkit.FFmpegKit
import com.arthenica.ffmpegkit.ReturnCode
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlin.coroutines.resume

object FFmpegRunner {
    suspend fun run(command: String): Result<String> = withContext(Dispatchers.IO) {
        val session = FFmpegKit.execute(command)
        val returnCode = session.returnCode
        if (ReturnCode.isSuccess(returnCode)) {
            Result.success(session.output ?: "")
        } else {
            val detail = session.failStackTrace
                ?: session.output
                ?: returnCode?.toString()
                ?: "FFmpeg 执行失败"
            Result.failure(IllegalStateException(detail.takeLast(600)))
        }
    }

    /**
     * 带进度的执行：statistics 的 time 是已处理时长（毫秒），除以 [totalMs] 得 0..1。
     * [onProgress] 在 FFmpeg 的统计回调线程上被调用。
     */
    suspend fun runWithProgress(
        command: String,
        totalMs: Long,
        onProgress: (Float) -> Unit,
    ): Result<String> = withContext(Dispatchers.IO) {
        suspendCancellableCoroutine { cont ->
            FFmpegKit.executeAsync(
                command,
                { session ->
                    if (!cont.isActive) return@executeAsync
                    val returnCode = session.returnCode
                    if (ReturnCode.isSuccess(returnCode)) {
                        cont.resume(Result.success(session.output ?: ""))
                    } else {
                        val detail = session.failStackTrace
                            ?: session.output
                            ?: returnCode?.toString()
                            ?: "FFmpeg 执行失败"
                        cont.resume(Result.failure(IllegalStateException(detail.takeLast(600))))
                    }
                },
                null,
                { statistics ->
                    if (totalMs > 0L) {
                        onProgress((statistics.time.toFloat() / totalMs).coerceIn(0f, 1f))
                    }
                },
            )
        }
    }
}
