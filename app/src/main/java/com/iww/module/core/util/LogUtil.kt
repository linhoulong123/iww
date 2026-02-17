package com.iww.module.core.util

import android.os.Process
import android.util.Log
import java.io.File
import java.io.FileWriter
import java.io.PrintWriter
import java.io.StringWriter
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object LogUtil : Thread.UncaughtExceptionHandler {

    private const val TAG = "Iww-Xposed"

    enum class Level { VERBOSE, DEBUG, INFO, WARN, ERROR, ASSERT }

    var currentLevel: Level = Level.DEBUG
    var enableFileLog: Boolean = false

    private var logDir: File? = null
    private var crashDir: File? = null
    private var defaultHandler: Thread.UncaughtExceptionHandler? = null
    private var isHandlerSet = false
    private var packageName: String = ""
    
    private val dateFormat = SimpleDateFormat("yyyy-MM-dd HH:mm:ss.SSS", Locale.getDefault())
    private val fileDateFormat = SimpleDateFormat("yyyy-MM-dd_HH-mm-ss", Locale.getDefault())

    fun init(pkgName: String, level: Level = Level.DEBUG, enableFile: Boolean = true) {
        currentLevel = level
        enableFileLog = enableFile
        packageName = pkgName

        try {
            val baseDir = File("/data/data/$pkgName/files/iww_module")
            if (!baseDir.exists()) {
                val created = baseDir.mkdirs()
                Log.i(TAG, "创建日志目录: ${baseDir.absolutePath}, 结果: $created")
            }

            logDir = File(baseDir, "logs").apply { if (!exists()) mkdirs() }
            crashDir = File(baseDir, "crash").apply { if (!exists()) mkdirs() }

            setCrashHandler()
            
            i("LogUtil 初始化完成 - 日志目录: ${baseDir.absolutePath}")
            clearOldLogs(7)
        } catch (e: Exception) {
            Log.e(TAG, "LogUtil 初始化失败: ${e.message}", e)
        }
    }

    private fun setCrashHandler() {
        if (isHandlerSet) return
        
        try {
            defaultHandler = Thread.getDefaultUncaughtExceptionHandler()
            
            if (defaultHandler != null && defaultHandler!!::class.java.name.contains("Iww", ignoreCase = true)) {
                Log.d(TAG, "崩溃处理器已设置，跳过")
                return
            }
            
            Thread.setDefaultUncaughtExceptionHandler(this)
            isHandlerSet = true
            
            Log.i(TAG, "✅ 崩溃处理器已注册")
            Log.i(TAG, "  原处理器: ${defaultHandler?.javaClass?.name ?: "null"}")
            Log.i(TAG, "  新处理器: ${this.javaClass.name}")
        } catch (e: Exception) {
            Log.e(TAG, "设置崩溃处理器失败: ${e.message}", e)
        }
    }

    override fun uncaughtException(thread: Thread, throwable: Throwable) {
        Log.e(TAG, "━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━")
        Log.e(TAG, "  模块崩溃捕获")
        Log.e(TAG, "━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━")
        Log.e(TAG, "线程: ${thread.name} (id=${thread.id})")
        Log.e(TAG, "异常: ${throwable.javaClass.name}")
        Log.e(TAG, "消息: ${throwable.message}")
        Log.e(TAG, "堆栈:\n${Log.getStackTraceString(throwable)}")

        saveCrashLog(thread, throwable)

        if (defaultHandler != null && defaultHandler !== this) {
            Log.i(TAG, "调用原崩溃处理器: ${defaultHandler!!.javaClass.name}")
            defaultHandler!!.uncaughtException(thread, throwable)
        } else {
            Log.i(TAG, "无原崩溃处理器，终止进程")
            Process.killProcess(Process.myPid())
            System.exit(10)
        }
    }

    private fun saveCrashLog(thread: Thread, throwable: Throwable) {
        val dir = crashDir
        if (dir == null) {
            Log.e(TAG, "崩溃日志目录为空，尝试重新创建")
            try {
                val baseDir = File("/data/data/$packageName/files/iww_module")
                crashDir = File(baseDir, "crash").apply { mkdirs() }
            } catch (e: Exception) {
                Log.e(TAG, "创建崩溃目录失败: ${e.message}")
                return
            }
        }
        
        val crashFile = File(crashDir, "crash_${fileDateFormat.format(Date())}.log")

        try {
            FileWriter(crashFile, true).use { writer ->
                PrintWriter(writer).use { pw ->
                    pw.println("━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━")
                    pw.println("  Iww 模块崩溃日志")
                    pw.println("━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━")
                    pw.println("时间: ${dateFormat.format(Date())}")
                    pw.println("包名: $packageName")
                    pw.println("进程: ${Process.myPid()}")
                    pw.println("线程: ${thread.name} (id=${thread.id})")
                    pw.println()
                    pw.println("异常类型: ${throwable.javaClass.name}")
                    pw.println("异常消息: ${throwable.message}")
                    pw.println()
                    pw.println("完整堆栈:")
                    pw.println(Log.getStackTraceString(throwable))
                    pw.println()

                    var cause = throwable.cause
                    var depth = 1
                    while (cause != null && depth <= 10) {
                        pw.println("Caused by ($depth): ${cause.javaClass.name}")
                        pw.println("  消息: ${cause.message}")
                        pw.println(Log.getStackTraceString(cause))
                        pw.println()
                        cause = cause.cause
                        depth++
                    }

                    pw.println("━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━")
                    pw.println("  设备信息")
                    pw.println("━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━")
                    pw.println("Android: ${android.os.Build.VERSION.RELEASE} (${android.os.Build.VERSION.SDK_INT})")
                    pw.println("设备: ${android.os.Build.MANUFACTURER} ${android.os.Build.MODEL}")
                    pw.println("时间: ${dateFormat.format(Date())}")
                    pw.println()
                }
            }
            Log.i(TAG, "✅ 崩溃日志已保存: ${crashFile.absolutePath}")
        } catch (e: Exception) {
            Log.e(TAG, "保存崩溃日志失败: ${e.message}", e)
        }
    }

    fun v(message: String, tag: String = TAG) = log(Level.VERBOSE, tag, message)
    fun d(message: String, tag: String = TAG) = log(Level.DEBUG, tag, message)
    fun i(message: String, tag: String = TAG) = log(Level.INFO, tag, message)
    fun w(message: String, tag: String = TAG) = log(Level.WARN, tag, message)
    fun e(message: String, tag: String = TAG) = log(Level.ERROR, tag, message)
    fun e(message: String, throwable: Throwable, tag: String = TAG) {
        log(Level.ERROR, tag, "$message\n${Log.getStackTraceString(throwable)}")
        saveErrorLog(message, throwable, tag)
    }

    private fun log(level: Level, tag: String, message: String) {
        if (level.ordinal < currentLevel.ordinal) return

        val caller = getCallerInfo()
        val logMsg = "${dateFormat.format(Date())} ${level.name.first()}/$tag (${caller.fileName}:${caller.lineNumber}) $message"

        when (level) {
            Level.VERBOSE -> Log.v(tag, logMsg)
            Level.DEBUG -> Log.d(tag, logMsg)
            Level.INFO -> Log.i(tag, logMsg)
            Level.WARN -> Log.w(tag, logMsg)
            Level.ERROR -> Log.e(tag, logMsg)
            Level.ASSERT -> Log.wtf(tag, logMsg)
        }

        if (enableFileLog) writeToFile(logMsg)
    }

    private fun getCallerInfo(): CallerInfo {
        val stackTrace = Thread.currentThread().stackTrace
        for (element in stackTrace) {
            if (element.className == LogUtil::class.java.name ||
                element.className.startsWith("android.") ||
                element.className.startsWith("java.") ||
                element.className.startsWith("kotlin.")) continue
            return CallerInfo(
                className = element.className,
                methodName = element.methodName,
                fileName = element.fileName ?: "Unknown",
                lineNumber = element.lineNumber
            )
        }
        return CallerInfo("Unknown", "Unknown", "Unknown", 0)
    }

    private fun writeToFile(message: String) {
        logDir?.let { dir ->
            try {
                val file = File(dir, "module.log")
                FileWriter(file, true).use { it.write("$message\n") }
            } catch (_: Exception) {}
        }
    }

    private fun saveErrorLog(message: String, throwable: Throwable?, tag: String) {
        crashDir?.let { dir ->
            try {
                val file = File(dir, "error.log")
                FileWriter(file, true).use { writer ->
                    writer.appendLine("========== 错误日志 ==========")
                    writer.appendLine("时间: ${dateFormat.format(Date())}")
                    writer.appendLine("标签: $tag")
                    writer.appendLine("消息: $message")
                    throwable?.let {
                        writer.appendLine("异常: ${it.javaClass.name}")
                        writer.appendLine(Log.getStackTraceString(it))
                    }
                    writer.appendLine()
                }
            } catch (_: Exception) {}
        }
    }

    fun getCrashLogs(): List<File> = crashDir?.listFiles()?.filter { it.name.startsWith("crash_") }?.sortedByDescending { it.lastModified() } ?: emptyList()

    fun clearOldLogs(keepDays: Int = 7) {
        val cutoff = System.currentTimeMillis() - (keepDays * 24 * 60 * 60 * 1000L)
        listOf(logDir, crashDir).forEach { dir ->
            dir?.listFiles()?.forEach { file ->
                if (file.lastModified() < cutoff) file.delete()
            }
        }
    }

    fun timeStart(): Long = System.currentTimeMillis()

    fun timeEnd(startTime: Long, message: String, tag: String = TAG) {
        d("$message: ${System.currentTimeMillis() - startTime}ms", tag)
    }

    fun ensureCrashHandler() {
        setCrashHandler()
    }

    data class CallerInfo(val className: String, val methodName: String, val fileName: String, val lineNumber: Int)
}
