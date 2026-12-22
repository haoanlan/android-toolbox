package com.haoanlan.toolbox.media

import com.arthenica.ffmpegkit.FFmpegKit
import com.arthenica.ffmpegkit.ReturnCode
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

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
}
