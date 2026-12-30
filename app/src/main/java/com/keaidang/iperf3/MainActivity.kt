package com.keaidang.iperf3

import android.app.LocaleManager
import android.content.Context
import android.content.res.Configuration
import android.os.Build
import android.os.Bundle
import android.os.LocaleList
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.NetworkCheck
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.InputMode
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalInputModeManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.keaidang.iperf3.data.TestRecord
import com.keaidang.iperf3.ui.SpeedTestViewModel
import com.keaidang.iperf3.ui.theme.MyApplicationTheme
import java.text.SimpleDateFormat
import java.util.*
import kotlin.math.max
import kotlin.math.roundToInt

private const val PREFS_NAME = "SpeedTestPrefs"
private const val KEY_APP_LOCALE = "app_locale"

private val TvFocusBorderColor = Color(0xFFFFD54F)
private val TvFocusInnerContrastColor = Color(0xCC0D111A)
private val TvFocusOverlayColor = Color(0x28FFD54F)

@Composable
private fun Modifier.tvFocusHighlight(
    cornerRadius: Dp = 12.dp,
    borderWidth: Dp = 3.dp,
    overlayTint: Boolean = true
): Modifier {
    var isFocused by remember { mutableStateOf(false) }
    return this
        .onFocusChanged { isFocused = it.isFocused || it.hasFocus }
        .drawWithContent {
            drawContent()
            if (isFocused) {
                val radiusPx = cornerRadius.toPx()
                val strokePx = borderWidth.toPx()
                val halfStroke = strokePx / 2f
                val rectSize = Size(
                    width = (size.width - strokePx).coerceAtLeast(0f),
                    height = (size.height - strokePx).coerceAtLeast(0f)
                )
                if (overlayTint) {
                    drawRoundRect(
                        color = TvFocusOverlayColor,
                        cornerRadius = CornerRadius(radiusPx, radiusPx)
                    )
                }
                val innerStrokePx = 1.5.dp.toPx()
                val innerInset = strokePx + innerStrokePx / 2f
                if (size.width > innerInset * 2 && size.height > innerInset * 2) {
                    drawRoundRect(
                        color = TvFocusInnerContrastColor,
                        topLeft = Offset(innerInset, innerInset),
                        size = Size(size.width - innerInset * 2, size.height - innerInset * 2),
                        cornerRadius = CornerRadius((radiusPx - strokePx).coerceAtLeast(0f)),
                        style = Stroke(width = innerStrokePx)
                    )
                }
                drawRoundRect(
                    color = TvFocusBorderColor,
                    topLeft = Offset(halfStroke, halfStroke),
                    size = rectSize,
                    cornerRadius = CornerRadius(radiusPx, radiusPx),
                    style = Stroke(width = strokePx)
                )
            }
        }
}

@Composable
private fun TvFilterChip(
    selected: Boolean,
    onClick: () -> Unit,
    labelText: String,
    modifier: Modifier = Modifier
) {
    var isFocused by remember { mutableStateOf(false) }
    FilterChip(
        selected = selected,
        onClick = onClick,
        label = { Text(labelText) },
        colors = FilterChipDefaults.filterChipColors(
            selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
            selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer
        ),
        border = FilterChipDefaults.filterChipBorder(
            enabled = true,
            selected = selected,
            borderColor = if (isFocused) TvFocusBorderColor else MaterialTheme.colorScheme.outline,
            selectedBorderColor = if (isFocused) TvFocusBorderColor else MaterialTheme.colorScheme.primary,
            borderWidth = if (isFocused) 3.dp else 1.dp,
            selectedBorderWidth = if (isFocused) 3.dp else 1.5.dp
        ),
        modifier = modifier.onFocusChanged { isFocused = it.isFocused || it.hasFocus }
    )
}

@OptIn(ExperimentalMaterial3Api::class)
class MainActivity : ComponentActivity() {
    private val viewModel: SpeedTestViewModel by viewModels()

    override fun attachBaseContext(newBase: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
            val savedLang = newBase.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .getString(KEY_APP_LOCALE, null)
            if (!savedLang.isNullOrBlank()) {
                val locale = Locale(savedLang)
                Locale.setDefault(locale)
                val config = Configuration(newBase.resources.configuration)
                config.setLocale(locale)
                super.attachBaseContext(newBase.createConfigurationContext(config))
                return
            }
        }
        super.attachBaseContext(newBase)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            MyApplicationTheme {
                var showLangMenu by remember { mutableStateOf(false) }

                Scaffold(
                    modifier = Modifier.fillMaxSize(),
                    topBar = {
                        CenterAlignedTopAppBar(
                            title = {
                                Text(
                                    stringResource(R.string.app_name),
                                    style = MaterialTheme.typography.titleLarge,
                                    fontWeight = FontWeight.Bold
                                )
                            },
                            actions = {
                                Box {
                                    IconButton(
                                        onClick = { showLangMenu = true },
                                        modifier = Modifier.tvFocusHighlight(cornerRadius = 24.dp)
                                    ) {
                                        Icon(Icons.Default.Language, contentDescription = "Language")
                                    }
                                    DropdownMenu(
                                        expanded = showLangMenu,
                                        onDismissRequest = { showLangMenu = false }
                                    ) {
                                        DropdownMenuItem(
                                            text = { Text("English") },
                                            onClick = {
                                                setLocale("en")
                                                showLangMenu = false
                                            },
                                            modifier = Modifier.tvFocusHighlight(cornerRadius = 8.dp)
                                        )
                                        DropdownMenuItem(
                                            text = { Text("中文") },
                                            onClick = {
                                                setLocale("zh")
                                                showLangMenu = false
                                            },
                                            modifier = Modifier.tvFocusHighlight(cornerRadius = 8.dp)
                                        )
                                    }
                                }
                                IconButton(
                                    onClick = { viewModel.clearHistory() },
                                    modifier = Modifier.tvFocusHighlight(cornerRadius = 24.dp)
                                ) {
                                    Icon(Icons.Default.Delete, contentDescription = stringResource(R.string.clear_history))
                                }
                            }
                        )
                    }
                ) { innerPadding ->
                    MainScreen(
                        viewModel = viewModel,
                        modifier = Modifier.padding(innerPadding)
                    )
                }
            }
        }
    }

    private fun setLocale(languageCode: String) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val localeManager = getSystemService(LocaleManager::class.java)
            localeManager.applicationLocales = LocaleList.forLanguageTags(languageCode)
        } else {
            getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .edit()
                .putString(KEY_APP_LOCALE, languageCode)
                .apply()
            val locale = Locale(languageCode)
            Locale.setDefault(locale)
            recreate()
        }
    }
}

@Composable
fun MainScreen(viewModel: SpeedTestViewModel, modifier: Modifier = Modifier) {
    val engineState by viewModel.engineState.collectAsStateWithLifecycle()
    val history by viewModel.testHistory.collectAsStateWithLifecycle()

    var isClientMode by remember { mutableStateOf(viewModel.isClientMode) }
    var selectedRecordForDetail by remember { mutableStateOf<TestRecord?>(null) }
    var wasRunning by remember { mutableStateOf(false) }
    var focusStartButton by remember { mutableStateOf(false) }

    LaunchedEffect(engineState.isRunning) {
        if (wasRunning && !engineState.isRunning) {
            focusStartButton = true
        }
        wasRunning = engineState.isRunning
    }

    if (selectedRecordForDetail != null) {
        HistoryDetailDialog(
            record = selectedRecordForDetail!!,
            onDismiss = { selectedRecordForDetail = null }
        )
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = 16.dp)
    ) {
        item {
            if (engineState.error != null) {
                Surface(
                    color = MaterialTheme.colorScheme.errorContainer,
                    contentColor = MaterialTheme.colorScheme.onErrorContainer,
                    modifier = Modifier.fillMaxWidth().padding(16.dp),
                    shape = RoundedCornerShape(8.dp)
                ) {
                    Text(
                        text = "Error: ${engineState.error}",
                        modifier = Modifier.padding(16.dp),
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Bold
                    )
                }
            }

            if (engineState.isRunning) {
                ActiveTestView(
                    state = engineState,
                    onStop = { viewModel.stopTest() }
                )
            } else {
                TestConfigurationView(
                    viewModel = viewModel,
                    isClientMode = isClientMode,
                    focusStartButton = focusStartButton,
                    onStartButtonFocused = { focusStartButton = false },
                    onModeChange = { 
                        isClientMode = it 
                        viewModel.isClientMode = it
                    },
                    onStartClient = { host, port, up, threads, dur, udp, udpBand ->
                        viewModel.host = host
                        viewModel.port = port.toString()
                        viewModel.isUpload = up
                        viewModel.threadCount = threads.toFloat()
                        viewModel.duration = dur.toFloat()
                        viewModel.isUdp = udp
                        viewModel.udpBandwidth = udpBand
                        viewModel.startClient(host, port, up, threads, dur, udp, udpBand)
                    },
                    onStartServer = { port ->
                        viewModel.port = port.toString()
                        viewModel.startServer(port)
                    }
                )
            }
            
            HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))
            
            Text(
                text = stringResource(R.string.history),
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                fontWeight = FontWeight.SemiBold
            )
        }
        
        if (history.isEmpty()) {
            item {
                Text(
                    stringResource(R.string.no_history),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.fillMaxWidth().padding(32.dp),
                    textAlign = TextAlign.Center
                )
            }
        } else {
            items(history) { record ->
                HistoryCard(
                    record = record,
                    onClick = { selectedRecordForDetail = record },
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)
                )
            }
        }
    }
}

@Composable
fun TestConfigurationView(
    viewModel: SpeedTestViewModel,
    isClientMode: Boolean,
    focusStartButton: Boolean = false,
    onStartButtonFocused: () -> Unit = {},
    onModeChange: (Boolean) -> Unit,
    onStartClient: (String, Int, Boolean, Int, Int, Boolean, String) -> Unit,
    onStartServer: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    var host by remember { mutableStateOf(viewModel.host) }
    var port by remember { mutableStateOf(viewModel.port) }
    var isUpload by remember { mutableStateOf(viewModel.isUpload) }
    var threadCount by remember { mutableFloatStateOf(viewModel.threadCount.roundToInt().coerceIn(1, 64).toFloat()) }
    var isUdp by remember { mutableStateOf(viewModel.isUdp) }
    var duration by remember { mutableFloatStateOf(viewModel.duration.roundToInt().coerceIn(1, 120).toFloat()) }
    var udpBandwidth by remember { mutableStateOf(viewModel.udpBandwidth) }

    val startButtonFocusRequester = remember { FocusRequester() }
    val inputModeManager = LocalInputModeManager.current

    LaunchedEffect(focusStartButton) {
        if (focusStartButton) {
            if (inputModeManager.inputMode == InputMode.Keyboard) {
                withFrameNanos { }
                runCatching { startButtonFocusRequester.requestFocus() }
            }
            onStartButtonFocused()
        }
    }

    Column(
        modifier = modifier
            .padding(16.dp)
            .fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        TabRow(selectedTabIndex = if (isClientMode) 0 else 1, modifier = Modifier.fillMaxWidth()) {
            Tab(
                selected = isClientMode,
                onClick = { onModeChange(true) },
                modifier = Modifier.tvFocusHighlight(cornerRadius = 8.dp)
            ) {
                Text(stringResource(R.string.client), modifier = Modifier.padding(16.dp))
            }
            Tab(
                selected = !isClientMode,
                onClick = { onModeChange(false) },
                modifier = Modifier.tvFocusHighlight(cornerRadius = 8.dp)
            ) {
                Text(stringResource(R.string.server), modifier = Modifier.padding(16.dp))
            }
        }

        Spacer(modifier = Modifier.height(16.dp))

        if (isClientMode) {
            OutlinedTextField(
                value = host,
                onValueChange = { host = it },
                label = { Text(stringResource(R.string.server_ip_hint)) },
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = TvFocusBorderColor,
                    focusedLabelColor = TvFocusBorderColor
                ),
                modifier = Modifier.fillMaxWidth(),
                singleLine = true
            )
            Spacer(modifier = Modifier.height(8.dp))
            OutlinedTextField(
                value = port,
                onValueChange = { port = it },
                label = { Text(stringResource(R.string.port_hint)) },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = TvFocusBorderColor,
                    focusedLabelColor = TvFocusBorderColor
                ),
                modifier = Modifier.fillMaxWidth(),
                singleLine = true
            )
            Spacer(modifier = Modifier.height(16.dp))
            
            // Upload / Download direction toggle
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) {
                TvFilterChip(
                    selected = isUpload,
                    onClick = { isUpload = true },
                    labelText = stringResource(R.string.upload),
                    modifier = Modifier.padding(end = 8.dp)
                )
                TvFilterChip(
                    selected = !isUpload,
                    onClick = { isUpload = false },
                    labelText = stringResource(R.string.download)
                )
            }
            
            Spacer(modifier = Modifier.height(8.dp))
            
            // TCP / UDP Protocol toggle
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) {
                TvFilterChip(
                    selected = !isUdp,
                    onClick = { isUdp = false },
                    labelText = "TCP",
                    modifier = Modifier.padding(end = 8.dp)
                )
                TvFilterChip(
                    selected = isUdp,
                    onClick = { isUdp = true },
                    labelText = "UDP"
                )
            }

            if (isUdp) {
                Spacer(modifier = Modifier.height(8.dp))
                OutlinedTextField(
                    value = udpBandwidth,
                    onValueChange = { udpBandwidth = it },
                    label = { Text(stringResource(R.string.udp_bandwidth_hint)) },
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = TvFocusBorderColor,
                        focusedLabelColor = TvFocusBorderColor
                    ),
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true
                )
            }
            
            Spacer(modifier = Modifier.height(16.dp))
            Text(stringResource(R.string.threads_count, threadCount.roundToInt()))
            Slider(
                value = threadCount,
                onValueChange = { threadCount = it.roundToInt().coerceIn(1, 64).toFloat() },
                valueRange = 1f..64f,
                steps = 62,
                modifier = Modifier.fillMaxWidth().tvFocusHighlight(cornerRadius = 12.dp)
            )
            
            Spacer(modifier = Modifier.height(16.dp))
            Text(stringResource(R.string.test_duration, duration.roundToInt()))
            Slider(
                value = duration,
                onValueChange = { duration = it.roundToInt().coerceIn(1, 120).toFloat() },
                valueRange = 1f..120f,
                steps = 118,
                modifier = Modifier.fillMaxWidth().tvFocusHighlight(cornerRadius = 12.dp)
            )
            
            Spacer(modifier = Modifier.height(24.dp))
            
            Button(
                onClick = { 
                    val p = port.toIntOrNull() ?: 5201
                    onStartClient(host, p, isUpload, threadCount.roundToInt(), duration.roundToInt(), isUdp, udpBandwidth) 
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(56.dp)
                    .focusRequester(startButtonFocusRequester)
                    .tvFocusHighlight(cornerRadius = 28.dp)
            ) {
                Icon(Icons.Default.PlayArrow, contentDescription = null)
                Spacer(modifier = Modifier.width(8.dp))
                Text(stringResource(R.string.start_test))
            }
        } else {
            OutlinedTextField(
                value = port,
                onValueChange = { port = it },
                label = { Text(stringResource(R.string.listen_port_hint)) },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = TvFocusBorderColor,
                    focusedLabelColor = TvFocusBorderColor
                ),
                modifier = Modifier.fillMaxWidth(),
                singleLine = true
            )
            Spacer(modifier = Modifier.height(24.dp))
            Button(
                onClick = { 
                    val p = port.toIntOrNull() ?: 5201
                    onStartServer(p) 
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(56.dp)
                    .focusRequester(startButtonFocusRequester)
                    .tvFocusHighlight(cornerRadius = 28.dp)
            ) {
                Icon(Icons.Default.NetworkCheck, contentDescription = null)
                Spacer(modifier = Modifier.width(8.dp))
                Text(stringResource(R.string.start_listener))
            }
        }
    }
}

@Composable
fun ActiveTestView(
    state: com.keaidang.iperf3.engine.SpeedTestState,
    onStop: () -> Unit,
    modifier: Modifier = Modifier
) {
    val stopButtonFocusRequester = remember { FocusRequester() }
    val inputModeManager = LocalInputModeManager.current

    LaunchedEffect(Unit) {
        if (inputModeManager.inputMode == InputMode.Keyboard) {
            withFrameNanos { }
            runCatching { stopButtonFocusRequester.requestFocus() }
        }
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(stringResource(R.string.bandwidth), style = MaterialTheme.typography.titleLarge)
        Text(
            text = String.format(Locale.US, "%.1f Mbps", state.currentBandwidthMbps),
            style = MaterialTheme.typography.displayLarge,
            color = MaterialTheme.colorScheme.primary,
            fontWeight = FontWeight.Bold
        )
        
        Spacer(modifier = Modifier.height(24.dp))
        
        // Chart
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(200.dp)
                .background(MaterialTheme.colorScheme.surfaceVariant, RoundedCornerShape(16.dp))
                .padding(16.dp)
        ) {
            val history = state.bandwidthHistory
            if (history.isNotEmpty()) {
                val maxVal = max(state.maxBandwidthMbps, 10f)
                val primaryColor = MaterialTheme.colorScheme.primary
                
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val width = size.width
                    val height = size.height
                    val points = history.mapIndexed { index, value ->
                        val x = if (history.size > 1) (index.toFloat() / (history.size - 1)) * width else width
                        val y = height - ((value / maxVal) * height)
                        Offset(x, y)
                    }
                    
                    val path = Path().apply {
                        moveTo(points.first().x, points.first().y)
                        for (i in 1 until points.size) {
                            lineTo(points[i].x, points[i].y)
                        }
                    }
                    
                    drawPath(
                        path = path,
                        color = primaryColor,
                        style = Stroke(width = 4.dp.toPx())
                    )
                }
            } else {
                Text(
                    stringResource(if (state.isServer) R.string.waiting_for_client else R.string.connecting), 
                    modifier = Modifier.align(Alignment.Center),
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        
        Spacer(modifier = Modifier.height(16.dp))
        
        Row(
            modifier = Modifier.fillMaxWidth().padding(vertical = 16.dp),
            horizontalArrangement = Arrangement.SpaceEvenly
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(stringResource(R.string.average), style = MaterialTheme.typography.labelMedium)
                Text(String.format(Locale.US, "%.1f", state.avgBandwidthMbps), style = MaterialTheme.typography.titleMedium)
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(stringResource(R.string.min), style = MaterialTheme.typography.labelMedium)
                Text(String.format(Locale.US, "%.1f", state.minBandwidthMbps), style = MaterialTheme.typography.titleMedium)
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(stringResource(R.string.max), style = MaterialTheme.typography.labelMedium)
                Text(String.format(Locale.US, "%.1f", state.maxBandwidthMbps), style = MaterialTheme.typography.titleMedium)
            }
        }
        
        Spacer(modifier = Modifier.height(16.dp))

        if (state.bandwidthHistory.isNotEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(MaterialTheme.colorScheme.surfaceVariant, RoundedCornerShape(16.dp))
                    .padding(16.dp)
            ) {
                Column {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(stringResource(R.string.interval_header), style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                        Text(stringResource(R.string.bitrate_header), style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold, textAlign = TextAlign.End, modifier = Modifier.weight(1f))
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    
                    state.bandwidthHistory.forEachIndexed { index, value ->
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("${index}.00-${index + 1}.00s", style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
                            Text(String.format(Locale.US, "%.1f Mbps", value), style = MaterialTheme.typography.bodySmall, textAlign = TextAlign.End, modifier = Modifier.weight(1f))
                        }
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(24.dp))
        
        Button(
            onClick = onStop, 
            colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
            modifier = Modifier
                .fillMaxWidth()
                .height(56.dp)
                .focusRequester(stopButtonFocusRequester)
                .tvFocusHighlight(cornerRadius = 28.dp)
        ) {
            Icon(Icons.Default.Stop, contentDescription = null)
            Spacer(modifier = Modifier.width(8.dp))
            Text(stringResource(R.string.stop_test))
        }
    }
}

@Composable
fun HistoryCard(record: TestRecord, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val localizedType = when(record.type) {
        "CLIENT" -> stringResource(R.string.client)
        "SERVER" -> stringResource(R.string.server)
        else -> record.type
    }
    
    val localizedMode = when(record.mode) {
        "UPLOAD" -> stringResource(R.string.upload)
        "DOWNLOAD" -> stringResource(R.string.download)
        "LISTEN" -> stringResource(R.string.server_listen)
        else -> record.mode
    }
    
    val activeLocale = LocalConfiguration.current.locales[0] ?: Locale.getDefault()
    val isZh = activeLocale.language.equals("zh", ignoreCase = true)
    val datePattern = if (isZh) "yyyy-MM-dd HH:mm" else "MMM dd, HH:mm"
    val date = SimpleDateFormat(datePattern, activeLocale).format(Date(record.timestamp))

    var isFocused by remember { mutableStateOf(false) }

    Card(
        modifier = modifier
            .fillMaxWidth()
            .onFocusChanged { isFocused = it.isFocused || it.hasFocus }
            .clickable { onClick() },
        border = if (isFocused) BorderStroke(3.dp, TvFocusBorderColor) else null,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(
                    text = "${localizedType} • ${localizedMode}",
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary
                )
                
                Text(text = date, style = MaterialTheme.typography.bodySmall)
            }
            Spacer(modifier = Modifier.height(8.dp))
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(text = "${stringResource(R.string.host_label)} ${record.targetHost}:${record.port}", style = MaterialTheme.typography.bodyMedium)
                if (record.threadCount > 0) {
                    Text(text = "${stringResource(R.string.threads_label)} ${record.threadCount}", style = MaterialTheme.typography.bodyMedium)
                }
            }
            Spacer(modifier = Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "${stringResource(R.string.avg_bandwidth)} ${String.format(activeLocale, "%.1f", record.averageBandwidthMbps)} Mbps",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = "${stringResource(R.string.max_label)} ${String.format(activeLocale, "%.1f", record.maxBandwidthMbps)} Mbps",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = "${stringResource(R.string.min_label)} ${String.format(activeLocale, "%.1f", record.minBandwidthMbps)} Mbps",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
fun HistoryDetailDialog(record: TestRecord, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                stringResource(R.string.test_details),
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 8.dp)
            ) {
                val activeLocale = LocalConfiguration.current.locales[0] ?: Locale.getDefault()
                val isZh = activeLocale.language.equals("zh", ignoreCase = true)
                val datePattern = if (isZh) "yyyy-MM-dd HH:mm:ss" else "MMM dd, yyyy HH:mm:ss"
                val dateStr = SimpleDateFormat(datePattern, activeLocale).format(Date(record.timestamp))
                
                val localizedType = when(record.type) {
                    "CLIENT" -> stringResource(R.string.client)
                    "SERVER" -> stringResource(R.string.server)
                    else -> record.type
                }
                
                val localizedMode = when(record.mode) {
                    "UPLOAD" -> stringResource(R.string.upload)
                    "DOWNLOAD" -> stringResource(R.string.download)
                    "LISTEN" -> stringResource(R.string.server_listen)
                    else -> record.mode
                }
                
                Text(
                    text = "${localizedType} • ${localizedMode}",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.primary
                )
                
                Spacer(modifier = Modifier.height(12.dp))
                
                Text(text = "${stringResource(R.string.test_time)} $dateStr", style = MaterialTheme.typography.bodyMedium)
                Text(text = "${stringResource(R.string.host_label)} ${record.targetHost}:${record.port}", style = MaterialTheme.typography.bodyMedium)
                
                if (record.threadCount > 0) {
                    Text(text = "${stringResource(R.string.threads_count, record.threadCount)}", style = MaterialTheme.typography.bodyMedium)
                }
                
                Spacer(modifier = Modifier.height(12.dp))
                
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.weight(1f)) {
                        Text(stringResource(R.string.average), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(String.format(activeLocale, "%.1f", record.averageBandwidthMbps), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        Text("Mbps", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.weight(1f)) {
                        Text(stringResource(R.string.max), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(String.format(activeLocale, "%.1f", record.maxBandwidthMbps), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        Text("Mbps", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.weight(1f)) {
                        Text(stringResource(R.string.min), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(String.format(activeLocale, "%.1f", record.minBandwidthMbps), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        Text("Mbps", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                
                Spacer(modifier = Modifier.height(16.dp))
                
                // Interval details list
                val intervals = record.bandwidthHistoryString.split(",").mapNotNull { it.toFloatOrNull() }
                if (intervals.isNotEmpty()) {
                    Text(
                        stringResource(R.string.interval_details),
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(bottom = 8.dp)
                    )
                    
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 180.dp)
                            .background(MaterialTheme.colorScheme.surfaceVariant, RoundedCornerShape(8.dp))
                            .verticalScroll(rememberScrollState())
                            .padding(12.dp)
                    ) {
                        intervals.forEachIndexed { index, valMbps ->
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text("${index}.00-${index + 1}.00s", style = MaterialTheme.typography.bodySmall)
                                Text(String.format(activeLocale, "%.1f Mbps", valMbps), style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold)
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.tvFocusHighlight(cornerRadius = 20.dp)
            ) {
                Text(stringResource(R.string.close))
            }
        }
    )
}
