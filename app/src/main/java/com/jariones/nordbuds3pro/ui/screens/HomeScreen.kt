package com.jariones.nordbuds3pro.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Bluetooth
import androidx.compose.material.icons.rounded.BluetoothConnected
import androidx.compose.material.icons.rounded.Devices
import androidx.compose.material.icons.rounded.Hearing
import androidx.compose.material.icons.rounded.HighQuality
import androidx.compose.material.icons.rounded.NoiseControlOff
import androidx.compose.material.icons.rounded.PlayCircleOutline
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.SpatialAudio
import androidx.compose.material.icons.rounded.SportsEsports
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.VolumeOff
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.jariones.nordbuds3pro.protocol.AncMode
import com.jariones.nordbuds3pro.protocol.AncTopMode
import com.jariones.nordbuds3pro.protocol.PersonalAncStatus
import com.jariones.nordbuds3pro.ui.ConnectionState
import com.jariones.nordbuds3pro.ui.NordBudsUiState
import com.jariones.nordbuds3pro.ui.components.BatteryTile
import com.jariones.nordbuds3pro.ui.components.FeatureSwitchCard
import com.jariones.nordbuds3pro.ui.components.NordBudsIllustration
import com.jariones.nordbuds3pro.ui.components.SectionHeader

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun HomeScreen(
    state: NordBudsUiState,
    onConnectClick: () -> Unit,
    onDisconnectClick: () -> Unit,
    onOpenDevicePicker: () -> Unit,
    onToggleDemo: (Boolean) -> Unit,
    onRefresh: () -> Unit,
    onSelectAncMode: (AncMode) -> Unit,
    onTogglePersonalAnc: (Boolean) -> Unit,
    onStartPersonalAncCalibration: () -> Unit,
    onToggleWearDetection: (Boolean) -> Unit,
    onToggleGameMode: (Boolean) -> Unit,
    onToggleDualConnection: (Boolean) -> Unit,
    onToggleSpatial3d: (Boolean) -> Unit,
    onToggleHiRes: (Boolean) -> Unit
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // 1. Hero Device Card
        item {
            Card(
                shape = RoundedCornerShape(28.dp),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
                )
            ) {
                Column(modifier = Modifier.padding(20.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Surface(
                                shape = CircleShape,
                                color = when (state.connectionState) {
                                    ConnectionState.CONNECTED -> MaterialTheme.colorScheme.primary
                                    ConnectionState.DEMO -> MaterialTheme.colorScheme.tertiary
                                    ConnectionState.CONNECTING -> MaterialTheme.colorScheme.secondary
                                    ConnectionState.DISCONNECTED -> MaterialTheme.colorScheme.surfaceContainerHighest
                                }
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    if (state.connectionState == ConnectionState.CONNECTING) {
                                        CircularProgressIndicator(
                                            modifier = Modifier.size(12.dp),
                                            strokeWidth = 2.dp,
                                            color = MaterialTheme.colorScheme.onSecondary
                                        )
                                    } else {
                                        Icon(
                                            imageVector = if (state.isInteractive) Icons.Rounded.BluetoothConnected else Icons.Rounded.Bluetooth,
                                            contentDescription = null,
                                            modifier = Modifier.size(14.dp),
                                            tint = when (state.connectionState) {
                                                ConnectionState.CONNECTED -> MaterialTheme.colorScheme.onPrimary
                                                ConnectionState.DEMO -> MaterialTheme.colorScheme.onTertiary
                                                else -> MaterialTheme.colorScheme.onSurfaceVariant
                                            }
                                        )
                                    }
                                    Text(
                                        text = state.connectionState.labelPt,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = when (state.connectionState) {
                                            ConnectionState.CONNECTED -> MaterialTheme.colorScheme.onPrimary
                                            ConnectionState.DEMO -> MaterialTheme.colorScheme.onTertiary
                                            ConnectionState.CONNECTING -> MaterialTheme.colorScheme.onSecondary
                                            ConnectionState.DISCONNECTED -> MaterialTheme.colorScheme.onSurfaceVariant
                                        }
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.height(10.dp))
                            Text(
                                text = state.deviceName,
                                style = MaterialTheme.typography.titleLarge,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = "ID ${state.productId} • FW ${state.firmwareVersion} • ${state.activeCodec.label}",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        NordBudsIllustration(connected = state.isInteractive)
                    }

                    Spacer(modifier = Modifier.height(16.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        when (state.connectionState) {
                            ConnectionState.DISCONNECTED -> {
                                Button(
                                    onClick = onConnectClick,
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Text("Conectar")
                                }
                                FilledTonalButton(onClick = onOpenDevicePicker) {
                                    Text("Escolher")
                                }
                                OutlinedButton(onClick = { onToggleDemo(true) }) {
                                    Text("Demo")
                                }
                            }

                            ConnectionState.CONNECTING -> {
                                OutlinedButton(
                                    onClick = onDisconnectClick,
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Text("Cancelar conexão")
                                }
                            }

                            ConnectionState.CONNECTED -> {
                                FilledTonalButton(
                                    onClick = onDisconnectClick,
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Text("Desconectar")
                                }
                                OutlinedButton(onClick = onOpenDevicePicker) {
                                    Text("Trocar")
                                }
                                IconButton(onClick = onRefresh) {
                                    Icon(Icons.Rounded.Refresh, contentDescription = "Atualizar")
                                }
                            }

                            ConnectionState.DEMO -> {
                                Button(
                                    onClick = onOpenDevicePicker,
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Text("Conectar fone real")
                                }
                                OutlinedButton(onClick = { onToggleDemo(false) }) {
                                    Text("Sair do Demo")
                                }
                            }
                        }
                    }
                }
            }
        }

        // 2. Battery & Wear Status
        item {
            SectionHeader(
                title = "Bateria e Encaixe",
                subtitle = "Leitura ao vivo via RFCOMM OPOv1 (esquerdo, direito e estojo)"
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                BatteryTile(
                    label = "Esquerdo",
                    part = state.leftBud,
                    showWearStatus = true,
                    modifier = Modifier.weight(1f)
                )
                BatteryTile(
                    label = "Direito",
                    part = state.rightBud,
                    showWearStatus = true,
                    modifier = Modifier.weight(1f)
                )
                BatteryTile(
                    label = "Estojo",
                    part = state.chargingCase,
                    showWearStatus = false,
                    modifier = Modifier.weight(1f)
                )
            }
        }

        // 3. Noise Control (ANC up to 49 dB)
        item {
            SectionHeader(
                title = "Controle de Ruído",
                subtitle = "Cancelamento ativo híbrido de até 49 dB (4.000 Hz)"
            )
            Card(
                shape = RoundedCornerShape(24.dp),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainerLow
                )
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                        AncTopMode.entries.forEachIndexed { idx, topMode ->
                            val selected = state.ancMode.topMode == topMode
                            SegmentedButton(
                                selected = selected,
                                enabled = state.isInteractive,
                                onClick = {
                                    val target = when (topMode) {
                                        AncTopMode.ANC -> AncMode.ANC_SMART
                                        AncTopMode.OFF -> AncMode.OFF
                                        AncTopMode.TRANSPARENCY -> AncMode.TRANSPARENCY
                                    }
                                    onSelectAncMode(target)
                                },
                                shape = SegmentedButtonDefaults.itemShape(
                                    index = idx,
                                    count = AncTopMode.entries.size
                                ),
                                icon = {
                                    Icon(
                                        imageVector = when (topMode) {
                                            AncTopMode.ANC -> Icons.Rounded.VolumeOff
                                            AncTopMode.OFF -> Icons.Rounded.NoiseControlOff
                                            AncTopMode.TRANSPARENCY -> Icons.Rounded.Hearing
                                        },
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            ) {
                                Text(topMode.labelPt, maxLines = 1)
                            }
                        }
                    }

                    AnimatedVisibility(visible = state.ancMode.topMode == AncTopMode.ANC) {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "Intensidade do ANC",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                if (state.ancMode == AncMode.ANC_SMART && state.smartActiveLevel != null) {
                                    Surface(
                                        shape = CircleShape,
                                        color = MaterialTheme.colorScheme.secondaryContainer
                                    ) {
                                        Text(
                                            text = "Auto: ${state.smartActiveLevel.shortLabelPt}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp)
                                        )
                                    }
                                }
                            }
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                AncMode.ancLevels.forEach { level ->
                                    FilterChip(
                                        selected = state.ancMode == level,
                                        enabled = state.isInteractive,
                                        onClick = { onSelectAncMode(level) },
                                        label = { Text(level.labelPt) }
                                    )
                                }
                            }
                        }
                    }

                    // Personalised ANC sub-row
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = MaterialTheme.colorScheme.surfaceContainer
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Tune,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary
                            )
                            Spacer(modifier = Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "ANC Personalizado",
                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold)
                                )
                                Text(
                                    text = state.personalAncStatus.labelPt,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            if (state.personalAncStatus == PersonalAncStatus.TESTING) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(24.dp),
                                    strokeWidth = 2.5.dp
                                )
                            } else {
                                AssistChip(
                                    onClick = onStartPersonalAncCalibration,
                                    enabled = state.isInteractive,
                                    label = { Text("Calibrar") }
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Switch(
                                    checked = state.personalAncEnabled,
                                    onCheckedChange = onTogglePersonalAnc,
                                    enabled = state.isInteractive
                                )
                            }
                        }
                    }
                }
            }
        }

        // 4. Quick Hardware Features
        item {
            SectionHeader(
                title = "Recursos do Hardware",
                subtitle = "Chaves nativas OPOv1 (0x0403) do OnePlus Nord Buds 3 Pro"
            )
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                FeatureSwitchCard(
                    icon = Icons.Rounded.PlayCircleOutline,
                    title = "Detecção Intra-Auricular",
                    subtitle = "Pausa automaticamente ao tirar o fone e retoma ao recolocar",
                    checked = state.wearDetectionEnabled,
                    enabled = state.isInteractive,
                    onCheckedChange = onToggleWearDetection
                )
                FeatureSwitchCard(
                    icon = Icons.Rounded.SportsEsports,
                    title = "Modo Jogo (Baixa Latência)",
                    subtitle = "Reduz o atraso de áudio para até 47 ms em jogos e vídeos",
                    badge = "47 ms",
                    checked = state.gameModeEnabled,
                    enabled = state.isInteractive,
                    onCheckedChange = onToggleGameMode
                )
                FeatureSwitchCard(
                    icon = Icons.Rounded.Devices,
                    title = "Conexão Dupla",
                    subtitle = if (state.dualDevices.isNotEmpty()) {
                        "${state.dualDevices.count { it.connected }} dispositivo(s) conectado(s) agora"
                    } else {
                        "Alternância automática entre dois aparelhos Bluetooth"
                    },
                    checked = state.dualConnectionEnabled,
                    enabled = state.isInteractive,
                    onCheckedChange = onToggleDualConnection
                )
                FeatureSwitchCard(
                    icon = Icons.Rounded.SpatialAudio,
                    title = "Áudio Espacial 3D",
                    subtitle = "Chave 0x1B de som panorâmico 360° (melhor efeito em aparelhos OnePlus/OPPO)",
                    checked = state.spatial3dEnabled,
                    enabled = state.isInteractive,
                    onCheckedChange = onToggleSpatial3d
                )
                FeatureSwitchCard(
                    icon = Icons.Rounded.HighQuality,
                    title = "Áudio de Alta Qualidade",
                    subtitle = "Chave 0x18 (Nota: o Nord Buds 3 Pro usa hardware SBC/AAC)",
                    badge = state.activeCodec.label,
                    checked = state.hiResEnabled,
                    enabled = state.isInteractive,
                    onCheckedChange = onToggleHiRes
                )
            }
        }

        item { Spacer(modifier = Modifier.height(12.dp)) }
    }
}
