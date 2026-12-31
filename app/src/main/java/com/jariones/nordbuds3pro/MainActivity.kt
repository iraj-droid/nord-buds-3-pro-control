package com.jariones.nordbuds3pro

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.BluetoothSearching
import androidx.compose.material.icons.rounded.Bluetooth
import androidx.compose.material.icons.rounded.Build
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.TouchApp
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.jariones.nordbuds3pro.ui.NordBudsViewModel
import com.jariones.nordbuds3pro.ui.ThemePreference
import com.jariones.nordbuds3pro.ui.screens.GesturesScreen
import com.jariones.nordbuds3pro.ui.screens.HomeScreen
import com.jariones.nordbuds3pro.ui.screens.SoundScreen
import com.jariones.nordbuds3pro.ui.screens.ToolsAnalysisScreen
import com.jariones.nordbuds3pro.ui.theme.NordBudsMaterialYouTheme
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            NordBudsApp(
                onDarkThemeChanged = { dark ->
                    val style = if (dark) {
                        SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
                    } else {
                        SystemBarStyle.light(
                            android.graphics.Color.TRANSPARENT,
                            android.graphics.Color.TRANSPARENT
                        )
                    }
                    enableEdgeToEdge(statusBarStyle = style, navigationBarStyle = style)
                }
            )
        }
    }
}

private data class NavDestination(
    val label: String,
    val icon: ImageVector
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun NordBudsApp(
    onDarkThemeChanged: (Boolean) -> Unit,
    viewModel: NordBudsViewModel = viewModel()
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()

    val isDark = when (state.themePreference) {
        ThemePreference.SYSTEM -> isSystemInDarkTheme()
        ThemePreference.LIGHT -> false
        ThemePreference.DARK -> true
    }
    DisposableEffect(isDark) {
        onDarkThemeChanged(isDark)
        onDispose {}
    }

    var selectedTab by remember { mutableIntStateOf(0) }
    var showDeviceSheet by remember { mutableStateOf(false) }

    val requiredPermissions = remember {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            arrayOf(
                Manifest.permission.BLUETOOTH_CONNECT,
                Manifest.permission.BLUETOOTH_SCAN
            )
        } else {
            arrayOf(
                Manifest.permission.BLUETOOTH,
                Manifest.permission.BLUETOOTH_ADMIN
            )
        }
    }

    fun hasAllBtPermissions(): Boolean = requiredPermissions.all { perm ->
        ContextCompat.checkSelfPermission(context, perm) == PackageManager.PERMISSION_GRANTED
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { grants ->
        val granted = grants.values.all { it } || hasAllBtPermissions()
        viewModel.onPermissionStatusChanged(granted)
        if (granted) {
            viewModel.autoConnectOrHint()
        }
    }

    LaunchedEffect(Unit) {
        val granted = hasAllBtPermissions()
        viewModel.onPermissionStatusChanged(granted)
        if (!granted) {
            permissionLauncher.launch(requiredPermissions)
        }
    }

    LaunchedEffect(state.statusMessage) {
        val msg = state.statusMessage ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(msg)
        viewModel.clearStatusMessage()
    }

    val destinations = remember {
        listOf(
            NavDestination("Início", Icons.Rounded.Headphones),
            NavDestination("Som", Icons.Rounded.GraphicEq),
            NavDestination("Gestos", Icons.Rounded.TouchApp),
            NavDestination("Análise", Icons.Rounded.Build)
        )
    }

    NordBudsMaterialYouTheme(
        themePreference = state.themePreference,
        dynamicColor = state.dynamicColorEnabled
    ) {
        Scaffold(
            topBar = {
                TopAppBar(
                    title = {
                        Column {
                            Text(
                                text = "Nord Buds 3 Pro",
                                style = MaterialTheme.typography.titleLarge
                            )
                            Text(
                                text = if (state.isDemoMode) "Simulação • Material You" else "Controle OPOv1 • Material You",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = MaterialTheme.colorScheme.surface
                    )
                )
            },
            snackbarHost = { SnackbarHost(snackbarHostState) },
            bottomBar = {
                NavigationBar {
                    destinations.forEachIndexed { idx, dest ->
                        NavigationBarItem(
                            selected = selectedTab == idx,
                            onClick = { selectedTab = idx },
                            icon = {
                                if (idx == 3 && state.packetLog.isNotEmpty()) {
                                    BadgedBox(badge = { Badge { Text("${minOf(state.packetLog.size, 99)}") } }) {
                                        Icon(dest.icon, contentDescription = dest.label)
                                    }
                                } else {
                                    Icon(dest.icon, contentDescription = dest.label)
                                }
                            },
                            label = { Text(dest.label) }
                        )
                    }
                }
            }
        ) { innerPadding ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                when (selectedTab) {
                    0 -> HomeScreen(
                        state = state,
                        onConnectClick = {
                            if (!hasAllBtPermissions()) {
                                permissionLauncher.launch(requiredPermissions)
                            } else {
                                viewModel.autoConnectOrHint()
                            }
                        },
                        onDisconnectClick = { viewModel.disconnect() },
                        onOpenDevicePicker = {
                            if (!hasAllBtPermissions()) {
                                permissionLauncher.launch(requiredPermissions)
                            } else {
                                viewModel.refreshPairedDevices()
                                showDeviceSheet = true
                            }
                        },
                        onToggleDemo = { viewModel.toggleDemoMode(it) },
                        onRefresh = { viewModel.refreshAllTelemetry() },
                        onSelectAncMode = { viewModel.setAncMode(it) },
                        onTogglePersonalAnc = { viewModel.setPersonalAncEnabled(it) },
                        onStartPersonalAncCalibration = { viewModel.startPersonalAncCalibration() },
                        onToggleWearDetection = { viewModel.setWearDetection(it) },
                        onToggleGameMode = { viewModel.setGameMode(it) },
                        onToggleDualConnection = { viewModel.setDualConnection(it) },
                        onToggleSpatial3d = { viewModel.setSpatial3d(it) },
                        onToggleHiRes = { viewModel.setHiResAudio(it) }
                    )

                    1 -> SoundScreen(
                        state = state,
                        onSelectBuiltInEq = { viewModel.selectBuiltInEq(it) },
                        onSelectCustomEq = { viewModel.selectCustomEq(it) },
                        onCreateCustomEq = { n, g -> viewModel.createCustomEq(n, g) },
                        onSaveCustomEq = { viewModel.saveCustomEq(it) },
                        onDeleteCustomEq = { viewModel.deleteCustomEq(it) },
                        onToggleBassWave = { viewModel.setBassWaveEnabled(it) },
                        onChangeBassWaveLevel = { viewModel.setBassWaveLevel(it) },
                        onToggleGoldenSound = { viewModel.setGoldenSound(it) }
                    )

                    2 -> GesturesScreen(
                        state = state,
                        onUpdateGesture = { dev, btn, act, fn -> viewModel.updateGesture(dev, btn, act, fn) },
                        onToggleAncHoldCycleBit = { viewModel.toggleAncHoldCycleBit(it) }
                    )

                    3 -> ToolsAnalysisScreen(
                        state = state,
                        onToggleFindEarbuds = { viewModel.toggleFindEarbuds() },
                        onStartFitTest = { viewModel.startFitTest() },
                        onStopFitTest = { viewModel.stopFitTest() },
                        onForgetDualDevices = { viewModel.forgetDualDevices(it) },
                        onRefreshDualDevices = { viewModel.refreshDualDevices() },
                        onChangeTheme = { viewModel.setThemePreference(it) },
                        onToggleDynamicColor = { viewModel.setDynamicColorEnabled(it) },
                        onClearPacketLog = { viewModel.clearPacketLog() },
                        onShowMessage = { msg -> scope.launch { snackbarHostState.showSnackbar(msg) } }
                    )
                }
            }
        }

        if (showDeviceSheet) {
            ModalBottomSheet(onDismissRequest = { showDeviceSheet = false }) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 20.dp)
                        .padding(bottom = 28.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.BluetoothSearching,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Text(
                            text = "Dispositivos Bluetooth Pareados",
                            style = MaterialTheme.typography.titleMedium
                        )
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    if (state.pairedDevices.isEmpty()) {
                        Text(
                            text = "Nenhum dispositivo Bluetooth pareado encontrado. Ative o Bluetooth, pareie o \"OnePlus Nord Buds 3 Pro de Jariones\" nas configurações do Android e tente novamente.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(modifier = Modifier.height(14.dp))
                        FilledTonalButton(
                            onClick = {
                                showDeviceSheet = false
                                viewModel.toggleDemoMode(true)
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("Usar Modo Demonstração")
                        }
                    } else {
                        state.pairedDevices.forEach { item ->
                            ListItem(
                                headlineContent = {
                                    Text(
                                        text = item.name,
                                        fontWeight = if (item.isLikelyNordBuds) FontWeight.SemiBold else FontWeight.Normal
                                    )
                                },
                                supportingContent = {
                                    Text(
                                        text = item.address + if (item.isLikelyNordBuds) " • Compatível OPOv1" else ""
                                    )
                                },
                                leadingContent = {
                                    Icon(
                                        imageVector = Icons.Rounded.Bluetooth,
                                        contentDescription = null,
                                        tint = if (item.isLikelyNordBuds) MaterialTheme.colorScheme.primary
                                        else MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                },
                                modifier = Modifier.clickable {
                                    showDeviceSheet = false
                                    viewModel.connectToDevice(item)
                                }
                            )
                        }
                    }
                }
            }
        }
    }
}
