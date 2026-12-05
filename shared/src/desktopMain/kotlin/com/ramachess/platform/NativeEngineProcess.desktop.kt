package com.ramachess.platform

import java.io.BufferedReader
import java.io.BufferedWriter
import java.io.File
import java.io.InputStreamReader
import java.io.OutputStreamWriter

actual class NativeEngineProcess internal constructor(private val process: Process) {
    private val out = BufferedWriter(OutputStreamWriter(process.outputStream))
    private val input = BufferedReader(InputStreamReader(process.inputStream))

    actual val writer: EngineWriter = object : EngineWriter {
        override fun write(text: String) = out.write(text)
        override fun newLine() = out.newLine()
        override fun flush() = out.flush()
    }

    actual val reader: EngineReader = object : EngineReader {
        override fun readLine(): String? = input.readLine()
    }

    actual fun isAlive(): Boolean = process.isAlive

    actual fun destroy() {
        process.destroy()
    }
}

private fun onPath(vararg names: String): String? {
    val dirs = (System.getenv("PATH") ?: "").split(File.pathSeparator).filter { it.isNotBlank() }
    for (dir in dirs) for (name in names) {
        val f = File(dir, name)
        if (f.isFile && f.canExecute()) return f.absolutePath
    }
    return null
}

/**
 * Desktop is only for looking at the screens on the laptop, so no engine is bundled: it uses one
 * that is already installed. Stockfish: the STOCKFISH_PATH environment variable, else "stockfish"
 * on PATH. Fairy-Stockfish: FAIRY_STOCKFISH_PATH, else "fairy-stockfish" on PATH. Otherwise the
 * engine is simply not available.
 */
actual fun nativeEnginePath(engine: String): String? {
    val (envName, names) = when (engine) {
        "stockfish" -> "STOCKFISH_PATH" to arrayOf("stockfish.exe", "stockfish")
        "fairy" -> "FAIRY_STOCKFISH_PATH" to arrayOf("fairy-stockfish.exe", "fairy-stockfish")
        else -> return null
    }
    System.getenv(envName)?.takeIf { it.isNotBlank() }?.let { p ->
        val f = File(p)
        if (f.isFile) return f.absolutePath
    }
    return onPath(*names)
}

actual fun startNativeEngine(path: String, workingDir: String): NativeEngineProcess {
    val pb = ProcessBuilder(path)
    pb.directory(File(workingDir))
    pb.redirectErrorStream(true)
    return NativeEngineProcess(pb.start())
}

/** Desktop keeps the whole engine list (an installed Stockfish via STOCKFISH_PATH). */
actual fun platformOnlyEngine(): OnlyEngine? = null

actual val platformLinksEngines: Boolean = false

actual fun platformThermalState(): Int = 0
actual fun platformInAppEngine(lib: String): String? = null
actual fun platformBundledNet(lib: String): String? = null
