package com.example.engine

import android.content.Context
import android.os.Build
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.BufferedReader
import java.io.File
import java.io.InputStreamReader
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
    private val _state = MutableStateFlow(SpeedTestState())
    val state = _state.asStateFlow()

    private var activeJob: Job? = null
    private var process: Process? = null

    private fun getExecutablePath(): String {
        val nativeLib = File(context.applicationInfo.nativeLibraryDir, "libiperf3.so")
        if (nativeLib.exists() && !nativeLib.canExecute()) {
            nativeLib.setExecutable(true, false)
        }
        return nativeLib.absolutePath
    }

    private fun parseBandwidth(line: String): Float? {
        // e.g. [  5]   0.00-1.00   sec  11.4 MBytes  95.7 Mbits/sec
        // Or [SUM]   0.00-1.00   sec  22.8 MBytes  191 Mbits/sec
        val pattern = Pattern.compile("(?i)([0-9.]+)\\s+([KMGT]bits?/sec)")
        val matcher = pattern.matcher(line)
        if (matcher.find()) {
            val value = matcher.group(1)?.toFloatOrNull() ?: return null
            val unit = matcher.group(2)?.uppercase() ?: return null
            return when {
                unit.startsWith("G") -> value * 1000f
                unit.startsWith("M") -> value
                unit.startsWith("K") -> value / 1000f
                else -> value / 1000000f
            }
        }
        return null
    }

    private fun localizeError(message: String?): String? {
        if (message == null) return null
        val isZh = java.util.Locale.getDefault().language == "zh"
        if (!isZh) return message
        return when {
            message.contains("unable to connect", ignoreCase = true) -> "无法连接到服务器，请确认地址和端口"
            message.contains("address already in use", ignoreCase = true) -> "端口已被占用，请更换端口"
            message.contains("connection refused", ignoreCase = true) -> "连接被拒绝，请确认服务端已开启"
            message.contains("permission denied", ignoreCase = true) -> if (message.contains("libiperf3.so", ignoreCase = true) || message.contains("cannot run program", ignoreCase = true)) "无法执行 iperf3 核心程序（系统拒绝执行或权限不足）" else "权限不足，请检查端口或网络配置"
            message.contains("no route to host", ignoreCase = true) -> "无法路由到主机，请检查网络连接"
            message.contains("error=2", ignoreCase = true) -> "找不到 iperf3 可执行文件"
            message.contains("error=13", ignoreCase = true) -> "没有执行权限（系统拒绝运行原生程序）"
            message.contains("unable to read", ignoreCase = true) || message.contains("read:", ignoreCase = true) || message.contains("read failed", ignoreCase = true) || message.contains("read error", ignoreCase = true) || message.contains("connection reset", ignoreCase = true) -> "数据读取失败，连接已被重置或意外中断"
            message.contains("unable to write", ignoreCase = true) || message.contains("broken pipe", ignoreCase = true) || message.contains("write failed", ignoreCase = true) -> "数据写入/发送失败，连接已断开"
            message.contains("control socket has closed unexpectedly", ignoreCase = true) -> "控制连接异常关闭，测试已中断"
            else -> message
        }
    }

    fun startServer(port: Int) {
        val job = Job()
        activeJob = job
        _state.update { SpeedTestState(isRunning = true, isServer = true) }

        kotlinx.coroutines.GlobalScope.launch(Dispatchers.IO + job) {
            try {
                val execPath = getExecutablePath()
                val pb = ProcessBuilder(execPath, "-s", "-p", port.toString(), "--forceflush")
                pb.redirectErrorStream(true)
                process = pb.start()
                
                val history = mutableListOf<Float>()
                
                val reader = BufferedReader(InputStreamReader(process!!.inputStream))
                while (isActive) {
                    val line = reader.readLine() ?: break
                    if (line.contains("error", ignoreCase = true)) {
                        _state.update { it.copy(error = localizeError(line)) }
                    }
                    if (line.contains("sec") && line.contains("bits/sec")) {
                        val mbps = parseBandwidth(line)
                        if (mbps != null) {
                            history.add(mbps)
                            if (history.size > 60) history.removeAt(0)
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
            } catch (e: Exception) {
                if (isActive) {
                    _state.update { it.copy(error = localizeError(e.message)) }
                }
            } finally {
                process?.destroy()
                _state.update { it.copy(isRunning = false) }
            }
        }
    }

    fun startClient(host: String, port: Int, isUpload: Boolean, threadCount: Int, duration: Int, isUdp: Boolean, udpBandwidth: String, onComplete: (SpeedTestState) -> Unit) {
        val job = Job()
        activeJob = job
        _state.update { SpeedTestState(isRunning = true, isServer = false) }

        kotlinx.coroutines.GlobalScope.launch(Dispatchers.IO + job) {
            try {
                val execPath = getExecutablePath()
                
                val args = mutableListOf(execPath, "-c", host, "-p", port.toString(), "-P", threadCount.toString(), "-t", duration.toString(), "--forceflush")
                if (!isUpload) {
                    args.add("-R")
                }
                if (isUdp) {
                    args.add("-u")
                    args.add("-b")
                    args.add(if (udpBandwidth.isBlank()) "0" else udpBandwidth)
                }
                
                val pb = ProcessBuilder(args)
                pb.redirectErrorStream(true)
                process = pb.start()
                
                val history = mutableListOf<Float>()
                
                val reader = BufferedReader(InputStreamReader(process!!.inputStream))
                while (isActive) {
                    val line = reader.readLine() ?: break
                    if (line.contains("error", ignoreCase = true)) {
                        _state.update { it.copy(error = localizeError(line)) }
                    }
                    // Avoid catching sender/receiver summary lines directly, but grab interval sums if parallel
                    if (line.contains("sec") && line.contains("bits/sec") && (!line.contains("sender") && !line.contains("receiver"))) {
                        // If P > 1, we want the [SUM] lines, else the specific thread line
                        if (threadCount > 1 && !line.contains("[SUM]")) continue

                        val mbps = parseBandwidth(line)
                        if (mbps != null) {
                            history.add(mbps)
                            if (history.size > 60) history.removeAt(0)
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
                
                // wait for exit
                process?.waitFor()
                
                val finalState = _state.value
                withContext(Dispatchers.Main) {
                    onComplete(finalState)
                }
                
            } catch (e: Exception) {
                if (isActive) {
                    _state.update { it.copy(error = localizeError(e.message)) }
                }
            } finally {
                process?.destroy()
                _state.update { it.copy(isRunning = false) }
            }
        }
    }

    fun stop() {
        activeJob?.cancel()
        process?.destroy()
        _state.update { it.copy(isRunning = false, error = null) }
    }
}
