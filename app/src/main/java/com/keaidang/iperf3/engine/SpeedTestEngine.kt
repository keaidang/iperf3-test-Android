package com.keaidang.iperf3.engine

import android.content.Context
import android.os.Build
import android.util.Log
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.BufferedReader
import java.io.File
import java.io.InputStreamReader
import java.util.Locale
import java.util.concurrent.TimeUnit
import java.util.regex.Pattern

data class SpeedTestState(
    val isRunning: Boolean = false,
    val isServer: Boolean = false,
    val currentBandwidthMbps: Float = 0f,
    val minBandwidthMbps: Float = 0f,
    val maxBandwidthMbps: Float = 0f,
    val avgBandwidthMbps: Float = 0f,
    val bandwidthHistory: List<Float> = emptyList(), // For real-time chart
    val error: String? = null
)

class SpeedTestEngine(private val context: Context) {
    companion object {
        private const val TAG = "SpeedTestEngine"
        internal const val MAX_CLIENT_HISTORY_SAMPLES = 3600
        internal const val MAX_SERVER_HISTORY_SAMPLES = 600
        private val BANDWIDTH_PATTERN: Pattern = Pattern.compile("(?i)([0-9]+(?:\\.[0-9]+)?)\\s+([KMGT]?bits?/sec)")

        internal fun parseBandwidth(line: String): Float? {
            // e.g. [  5]   0.00-1.00   sec  11.4 MBytes  95.7 Mbits/sec
            // Or   [  5]   0.00-1.00   sec  0.00 Bytes  0.00 bits/sec
            val matcher = BANDWIDTH_PATTERN.matcher(line)
            if (matcher.find()) {
                val value = matcher.group(1)?.toFloatOrNull() ?: return null
                val unit = matcher.group(2)?.uppercase(Locale.US) ?: return null
                return when {
                    unit.startsWith("T") -> value * 1_000_000f
                    unit.startsWith("G") -> value * 1_000f
                    unit.startsWith("M") -> value
                    unit.startsWith("K") -> value / 1_000f
                    else -> value / 1_000_000f // bits/sec
                }
            }
            return null
        }
    }

    private val _state = MutableStateFlow(SpeedTestState())
    val state = _state.asStateFlow()

    private val engineScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    @Volatile
    private var activeJob: Job? = null

    @Volatile
    private var process: Process? = null

    private fun getExecutablePath(): String {
        val nativeLib = File(context.applicationInfo.nativeLibraryDir, "libiperf3.so")
        if (nativeLib.exists() && !nativeLib.canExecute()) {
            runCatching { nativeLib.setExecutable(true, false) }
        }
        return nativeLib.absolutePath
    }

    private fun resolveTempDir(): File {
        val cacheDir = context.cacheDir
        if (cacheDir != null) {
            if (!cacheDir.exists()) {
                cacheDir.mkdirs()
            }
            if (cacheDir.isDirectory && cacheDir.canWrite()) {
                return cacheDir
            }
        }
        val fallbackDir = File(context.filesDir, "tmp")
        if (!fallbackDir.exists()) {
            fallbackDir.mkdirs()
        }
        Log.w(TAG, "cacheDir unavailable or unwritable, falling back to ${fallbackDir.absolutePath}")
        return fallbackDir
    }

    private fun createProcessBuilder(command: List<String>): ProcessBuilder {
        val tempDir = resolveTempDir()
        val execFile = File(command.first())
        Log.d(
            TAG,
            "Launching iperf3: path=${execFile.absolutePath}, exists=${execFile.exists()}, canExecute=${execFile.canExecute()}, tmpDir=${tempDir.absolutePath}, args=${command.drop(1)}"
        )
        return ProcessBuilder(command).apply {
            directory(tempDir)
            environment().apply {
                put("TMPDIR", tempDir.absolutePath)
                put("TEMP", tempDir.absolutePath)
                put("TMP", tempDir.absolutePath)
            }
            redirectErrorStream(true)
        }
    }

    private fun terminateProcess(proc: Process?, waitForExit: Boolean = false) {
        if (proc == null) return
        try {
            proc.destroy()
            if (waitForExit && Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && proc.isAlive) {
                proc.waitFor(200, TimeUnit.MILLISECONDS)
                if (proc.isAlive) {
                    proc.destroyForcibly()
                }
            }
        } catch (e: Exception) {
            Log.w(TAG, "Failed to terminate iperf3 process cleanly", e)
        }
    }

    private fun isChineseLocale(): Boolean {
        val locales = context.resources.configuration.locales
        val lang = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !locales.isEmpty) {
            locales[0]?.language ?: Locale.getDefault().language
        } else {
            Locale.getDefault().language
        }
        return lang.equals("zh", ignoreCase = true)
    }

    private fun localizeError(
        message: String?,
        hasReceivedData: Boolean = false,
        isServer: Boolean = false
    ): String? {
        if (message.isNullOrBlank()) return null
        val trimmed = message.trim()
        if (!isChineseLocale()) {
            if (trimmed.contains("control socket has closed unexpectedly", ignoreCase = true) && !isServer && !hasReceivedData) {
                return "Connection closed immediately by remote host (ensure iPerf3 server is running and port forwarding/proxy is reachable)"
            }
            return trimmed
        }
        return when {
            trimmed.contains("unable to create a new stream", ignoreCase = true) -> {
                val detail = trimmed.substringAfter("unable to create a new stream", "").trimStart(':', ' ', '-')
                if (detail.isNotEmpty()) "创建测试数据流失败（临时目录或系统资源受限：$detail）"
                else "创建测试数据流失败（临时目录或系统资源受限）"
            }
            trimmed.contains("error=2", ignoreCase = true) ||
                (trimmed.contains("no such file or directory", ignoreCase = true) && trimmed.contains("libiperf3.so", ignoreCase = true)) ->
                "找不到 iperf3 核心程序（请尝试重新安装应用）"
            trimmed.contains("error=13", ignoreCase = true) ||
                trimmed.contains("cannot run program", ignoreCase = true) ||
                (trimmed.contains("permission denied", ignoreCase = true) && trimmed.contains("libiperf3.so", ignoreCase = true)) ->
                "无法执行 iperf3 核心程序（系统拒绝运行原生程序：$trimmed）"
            trimmed.contains("the server is busy running a test", ignoreCase = true) ->
                "服务端正忙（已有其他设备正在测速），请稍后再试"
            trimmed.contains("received an unknown control message", ignoreCase = true) ->
                "目标端口运行的不是 iPerf3 服务，请检查端口配置"
            trimmed.contains("temporary failure in name resolution", ignoreCase = true) ||
                trimmed.contains("no address associated with hostname", ignoreCase = true) ||
                trimmed.contains("name or service not known", ignoreCase = true) ||
                trimmed.contains("nodename nor servname", ignoreCase = true) ->
                "无法解析服务器域名，请检查地址和网络"
            trimmed.contains("connection refused", ignoreCase = true) ->
                "连接被拒绝，请确认 iPerf3 服务端已开启且端口正确"
            trimmed.contains("timed out", ignoreCase = true) ->
                "连接超时，请检查服务器地址、端口及防火墙放行规则"
            trimmed.contains("no route to host", ignoreCase = true) ||
                trimmed.contains("network is unreachable", ignoreCase = true) ->
                "无法路由到主机，请检查网络连接"
            trimmed.contains("unable to connect", ignoreCase = true) ->
                "无法连接到服务器，请确认地址、端口及服务端状态"
            trimmed.contains("address already in use", ignoreCase = true) ->
                "端口已被占用，请更换端口"
            trimmed.contains("bind", ignoreCase = true) && trimmed.contains("permission denied", ignoreCase = true) ->
                "端口绑定权限不足（请使用 1024 以上端口）"
            trimmed.contains("permission denied", ignoreCase = true) ->
                "权限不足（$trimmed）"
            trimmed.contains("control socket has closed unexpectedly", ignoreCase = true) ->
                when {
                    isServer -> "客户端已提前断开连接"
                    !hasReceivedData -> "连接被对端立即断开，请确认 iPerf3 服务端已开启且端口转发/代理正常"
                    else -> "测速中途与服务端断开连接，请检查服务端状态或网络稳定性"
                }
            trimmed.contains("unable to send control message", ignoreCase = true) ||
                trimmed.contains("unable to receive control message", ignoreCase = true) ||
                trimmed.contains("unable to read from the control socket", ignoreCase = true) ||
                trimmed.contains("unable to write to the control socket", ignoreCase = true) ->
                if (!isServer && !hasReceivedData) {
                    "无法与服务端完成握手，请确认 iPerf3 服务端已开启且端口可用"
                } else {
                    "控制通道通信失败，请检查服务端状态或网络连接"
                }
            trimmed.contains("unable to read", ignoreCase = true) ||
                trimmed.contains("read:", ignoreCase = true) ||
                trimmed.contains("read failed", ignoreCase = true) ||
                trimmed.contains("read error", ignoreCase = true) ||
                trimmed.contains("connection reset", ignoreCase = true) ->
                "数据读取失败，连接已被重置或意外中断"
            trimmed.contains("unable to write", ignoreCase = true) ||
                trimmed.contains("broken pipe", ignoreCase = true) ||
                trimmed.contains("write failed", ignoreCase = true) ->
                "数据写入/发送失败，连接已断开"
            else -> trimmed
        }
    }

    fun startServer(port: Int) {
        val previousJob = activeJob
        val previousProcess = process
        previousJob?.cancel()
        terminateProcess(previousProcess, waitForExit = false)

        val job = Job()
        activeJob = job
        _state.update { SpeedTestState(isRunning = true, isServer = true) }

        engineScope.launch(job) {
            var proc: Process? = null
            try {
                if (previousProcess != null) {
                    terminateProcess(previousProcess, waitForExit = true)
                }

                val execPath = getExecutablePath()
                val pb = createProcessBuilder(listOf(execPath, "-s", "-p", port.toString(), "--forceflush"))
                proc = pb.start()
                if (!isActive) {
                    terminateProcess(proc, waitForExit = false)
                    return@launch
                }
                process = proc

                val history = mutableListOf<Float>()
                val recentLines = ArrayDeque<String>(6)

                BufferedReader(InputStreamReader(proc.inputStream)).use { reader ->
                    while (isActive) {
                        val line = reader.readLine() ?: break
                        if (line.isNotBlank()) {
                            if (recentLines.size >= 6) recentLines.removeFirst()
                            recentLines.addLast(line)
                        }
                        if (line.contains("error", ignoreCase = true)) {
                            Log.e(TAG, "iperf3 error: $line")
                            _state.update { it.copy(error = localizeError(line, hasReceivedData = history.isNotEmpty(), isServer = true)) }
                        }
                        if (line.contains("sec") && line.contains("bits/sec")) {
                            val mbps = parseBandwidth(line)
                            if (mbps != null) {
                                history.add(mbps)
                                if (history.size > MAX_SERVER_HISTORY_SAMPLES) history.removeAt(0)
                                val max = history.maxOrNull() ?: 0f
                                val min = history.minOrNull() ?: 0f
                                val avg = if (history.isNotEmpty()) history.average().toFloat() else 0f

                                _state.update { it.copy(
                                    currentBandwidthMbps = mbps,
                                    minBandwidthMbps = min,
                                    maxBandwidthMbps = max,
                                    avgBandwidthMbps = avg,
                                    bandwidthHistory = history.toList(),
                                    error = null
                                ) }
                            }
                        }
                    }
                }

                val exitCode = proc.waitFor()
                if (isActive && exitCode != 0 && _state.value.error == null) {
                    val fallbackMsg = recentLines.lastOrNull() ?: "iperf3 exited with code $exitCode"
                    Log.e(TAG, "iperf3 server exited abnormally ($exitCode): $fallbackMsg")
                    _state.update { it.copy(error = localizeError(fallbackMsg, hasReceivedData = history.isNotEmpty(), isServer = true)) }
                }
            } catch (e: Exception) {
                Log.e(TAG, "iperf3 execution failed", e)
                if (isActive) {
                    _state.update { it.copy(error = localizeError(e.message ?: e.toString(), isServer = true)) }
                }
            } finally {
                terminateProcess(proc, waitForExit = false)
                if (process === proc) {
                    process = null
                }
                if (activeJob === job) {
                    activeJob = null
                    _state.update { it.copy(isRunning = false) }
                }
            }
        }
    }

    fun startClient(host: String, port: Int, isUpload: Boolean, threadCount: Int, duration: Int, isUdp: Boolean, udpBandwidth: String, onComplete: (SpeedTestState) -> Unit) {
        val targetHost = host.trim()
        if (targetHost.isEmpty()) {
            stop()
            _state.update {
                SpeedTestState(
                    isRunning = false,
                    isServer = false,
                    error = if (isChineseLocale()) "请输入服务器 IP 或域名" else "Please enter a server IP or hostname"
                )
            }
            return
        }

        val previousJob = activeJob
        val previousProcess = process
        previousJob?.cancel()
        terminateProcess(previousProcess, waitForExit = false)

        val job = Job()
        activeJob = job
        _state.update { SpeedTestState(isRunning = true, isServer = false) }

        engineScope.launch(job) {
            var proc: Process? = null
            try {
                if (previousProcess != null) {
                    terminateProcess(previousProcess, waitForExit = true)
                }

                val execPath = getExecutablePath()

                val args = mutableListOf(execPath, "-c", targetHost, "-p", port.toString(), "-P", threadCount.toString(), "-t", duration.toString(), "--forceflush")
                if (!isUpload) {
                    args.add("-R")
                }
                if (isUdp) {
                    args.add("-u")
                    args.add("-b")
                    val normalizedBandwidth = udpBandwidth.trim()
                    args.add(if (normalizedBandwidth.isEmpty()) "0" else normalizedBandwidth)
                }

                val pb = createProcessBuilder(args)
                proc = pb.start()
                if (!isActive) {
                    terminateProcess(proc, waitForExit = false)
                    return@launch
                }
                process = proc

                val history = mutableListOf<Float>()
                val recentLines = ArrayDeque<String>(6)

                BufferedReader(InputStreamReader(proc.inputStream)).use { reader ->
                    while (isActive) {
                        val line = reader.readLine() ?: break
                        if (line.isNotBlank()) {
                            if (recentLines.size >= 6) recentLines.removeFirst()
                            recentLines.addLast(line)
                        }
                        if (line.contains("error", ignoreCase = true)) {
                            Log.e(TAG, "iperf3 error: $line")
                            _state.update { it.copy(error = localizeError(line, hasReceivedData = history.isNotEmpty(), isServer = false)) }
                        }
                        // Avoid catching sender/receiver summary lines directly, but grab interval sums if parallel
                        if (line.contains("sec") && line.contains("bits/sec") && (!line.contains("sender") && !line.contains("receiver"))) {
                            // If P > 1, we want the [SUM] lines, else the specific thread line
                            if (threadCount > 1 && !line.contains("[SUM]")) continue

                            val mbps = parseBandwidth(line)
                            if (mbps != null) {
                                history.add(mbps)
                                if (history.size > MAX_CLIENT_HISTORY_SAMPLES) history.removeAt(0)
                                val max = history.maxOrNull() ?: 0f
                                val min = history.minOrNull() ?: 0f
                                val avg = if (history.isNotEmpty()) history.average().toFloat() else 0f

                                _state.update { it.copy(
                                    currentBandwidthMbps = mbps,
                                    minBandwidthMbps = min,
                                    maxBandwidthMbps = max,
                                    avgBandwidthMbps = avg,
                                    bandwidthHistory = history.toList()
                                ) }
                            }
                        }
                    }
                }

                // wait for exit
                val exitCode = proc.waitFor()
                if (isActive && exitCode != 0 && _state.value.error == null) {
                    val fallbackMsg = recentLines.lastOrNull() ?: "iperf3 exited with code $exitCode"
                    Log.e(TAG, "iperf3 client exited abnormally ($exitCode): $fallbackMsg")
                    _state.update { it.copy(error = localizeError(fallbackMsg, hasReceivedData = history.isNotEmpty(), isServer = false)) }
                }

                val finalState = _state.value
                withContext(Dispatchers.Main) {
                    onComplete(finalState)
                }

            } catch (e: Exception) {
                Log.e(TAG, "iperf3 execution failed", e)
                if (isActive) {
                    _state.update { it.copy(error = localizeError(e.message ?: e.toString())) }
                }
            } finally {
                terminateProcess(proc, waitForExit = false)
                if (process === proc) {
                    process = null
                }
                if (activeJob === job) {
                    activeJob = null
                    _state.update { it.copy(isRunning = false) }
                }
            }
        }
    }

    fun stop() {
        val job = activeJob
        val proc = process
        activeJob = null
        process = null
        job?.cancel()
        terminateProcess(proc, waitForExit = false)
        _state.update { it.copy(isRunning = false, error = null) }
    }
}
