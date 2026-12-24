package com.haoanlan.toolbox.media

import android.content.Context
import java.io.File

/**
 * Runs the bundled gifsicle executable (arm64-v8a) from the app's native library dir.
 * The binary is a PIE executable built from kohler/gifsicle (GPL-2.0).
 */
object Gifsicle {
    fun run(context: Context, vararg args: String): Result<Unit> {
        return runCatching {
            val nativeDir = context.applicationInfo.nativeLibraryDir
            val exe = File(nativeDir, "libgifsicle.so")
            if (!exe.exists()) error("找不到 gifsicle 组件")
            val command = ArrayList<String>(args.size + 1)
            command.add(exe.absolutePath)
            command.addAll(args)
            val builder = ProcessBuilder(command)
            builder.environment()["LD_LIBRARY_PATH"] = nativeDir
            builder.redirectErrorStream(true)
            val process = builder.start()
            val output = process.inputStream.bufferedReader().use { it.readText() }
            val code = process.waitFor()
            if (code != 0) {
                error(output.trim().lineSequence().lastOrNull { it.isNotBlank() } ?: "gifsicle 失败（$code）")
            }
        }
    }
}
