package com.jariones.nordbuds3pro.ui.screens

import android.os.Build
import androidx.compose.foundation.clickable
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
import androidx.compose.material.icons.rounded.Checklist
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.Devices
import androidx.compose.material.icons.rounded.Earbuds
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.NotificationsOff
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Terminal
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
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
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.jariones.nordbuds3pro.protocol.DualConnectedDevice
import com.jariones.nordbuds3pro.ui.NordBudsUiState
import com.jariones.nordbuds3pro.ui.ThemePreference
import com.jariones.nordbuds3pro.ui.components.SectionHeader
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun ToolsAnalysisScreen(
    state: NordBudsUiState,
    onToggleFindEarbuds: () -> Unit,
    onStartFitTest: () -> Unit,
    onStopFitTest: () -> Unit,
    onForgetDualDevices: (List<DualConnectedDevice>) -> Unit,
    onRefreshDualDevices: () -> Unit,
    onChangeTheme: (ThemePreference) -> Unit,
    onToggleDynamicColor: (Boolean) -> Unit,
    onClearPacketLog: () -> Unit,
    onShowMessage: (String) -> Unit
) {
    var showFindWarning by remember { mutableStateOf(false) }
    var selectionMode by remember { mutableStateOf(false) }
    var selectedMacs by remember { mutableStateOf(setOf<String>()) }
    var pendingDeleteTargets by remember { mutableStateOf<List<DualConnectedDevice>>(emptyList()) }
    val clipboard = LocalClipboardManager.current
    val timeFmt = remember { SimpleDateFormat("HH:mm:ss", Locale.getDefault()) }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // 1. Find My Earbuds & Fit Test
        item {
            SectionHeader(
                title = "Ferramentas dos Fones",
                subtitle = "Localização sonora (0x0400) e teste acústico de vedação (0x0405)"
            )
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Card(
                    shape = RoundedCornerShape(24.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = if (state.findEarbudsRinging) {
                            MaterialTheme.colorScheme.errorContainer
                        } else {
                            MaterialTheme.colorScheme.surfaceContainerLow
                        }
                    )
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = if (state.findEarbudsRinging) Icons.Rounded.NotificationsActive else Icons.Rounded.NotificationsOff,
                            contentDescription = null,
                            tint = if (state.findEarbudsRinging) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Encontrar Meus Fones",
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold)
                            )
                            Text(
                                text = if (state.findEarbudsRinging) {
                                    "Tocando alerta sonoro alto nos dois fones…"
                                } else {
                                    "Emite um bipe agudo para localizar fones perdidos"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Button(
                            onClick = {
                                if (!state.findEarbudsRinging && state.anyBudInEar) {
                                    showFindWarning = true
                                } else {
                                    onToggleFindEarbuds()
                                }
                            },
                            enabled = state.isInteractive,
                            colors = if (state.findEarbudsRinging) {
                                ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                            } else {
                                ButtonDefaults.buttonColors()
                            }
                        ) {
                            Text(if (state.findEarbudsRinging) "Parar" else "Tocar")
                        }
                    }
                }

                // Earbud Fit Test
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
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Earbuds,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary
                            )
                            Spacer(modifier = Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Teste de Ajuste das Ponteiras",
                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold)
                                )
                                Text(
                                    text = "Verifica a vedação acústica para máxima eficiência do ANC de 49 dB",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            FitResultBox(
                                side = "Esquerdo",
                                status = state.leftFitResult.labelPt,
                                modifier = Modifier.weight(1f)
                            )
                            FitResultBox(
                                side = "Direito",
                                status = state.rightFitResult.labelPt,
                                modifier = Modifier.weight(1f)
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.End,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            if (state.fitTestRunning) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(20.dp),
                                    strokeWidth = 2.dp
                                )
                                Spacer(modifier = Modifier.width(10.dp))
                                OutlinedButton(onClick = onStopFitTest) {
                                    Text("Cancelar")
                                }
                            } else {
                                FilledTonalButton(
                                    onClick = onStartFitTest,
                                    enabled = state.isInteractive
                                ) {
                                    Text("Iniciar teste de ajuste")
                                }
                            }
                        }
                    }
                }
            }
        }

        // 2. Dual Connection Devices List (with individual & multi-select erase)
        item {
            val removableDevices = state.dualDevices.filter { !it.isThisPhone }
            val validSelectedMacs = selectedMacs.intersect(removableDevices.map { it.mac }.toSet())

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                SectionHeader(
                    title = "Dispositivos na Conexão Dupla",
                    subtitle = "Lista retornada pelo comando OPOv1 0x0112",
                    modifier = Modifier.weight(1f)
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (state.deletingDualDevices) {
                        CircularProgressIndicator(
                            modifier = Modifier
                                .padding(end = 8.dp)
                                .size(20.dp),
                            strokeWidth = 2.dp
                        )
                    } else if (removableDevices.isNotEmpty() && state.isInteractive) {
                        IconButton(
                            onClick = {
                                selectionMode = !selectionMode
                                if (!selectionMode) selectedMacs = emptySet()
                            }
                        ) {
                            Icon(
                                imageVector = if (selectionMode) Icons.Rounded.Close else Icons.Rounded.Checklist,
                                contentDescription = if (selectionMode) "Cancelar seleção" else "Selecionar vários",
                                tint = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                    IconButton(
                        onClick = onRefreshDualDevices,
                        enabled = state.isInteractive && !state.deletingDualDevices
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Refresh,
                            contentDescription = "Atualizar lista de dispositivos"
                        )
                    }
                }
            }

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
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    if (selectionMode && removableDevices.isNotEmpty()) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            TextButton(
                                onClick = {
                                    selectedMacs = if (validSelectedMacs.size == removableDevices.size) {
                                        emptySet()
                                    } else {
                                        removableDevices.map { it.mac }.toSet()
                                    }
                                }
                            ) {
                                Text(
                                    if (validSelectedMacs.size == removableDevices.size) {
                                        "Desmarcar todos"
                                    } else {
                                        "Selecionar todos (${removableDevices.size})"
                                    }
                                )
                            }
                            Button(
                                onClick = {
                                    pendingDeleteTargets = removableDevices.filter { it.mac in validSelectedMacs }
                                },
                                enabled = validSelectedMacs.isNotEmpty() && !state.deletingDualDevices,
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = MaterialTheme.colorScheme.error,
                                    contentColor = MaterialTheme.colorScheme.onError
                                )
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.DeleteOutline,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Apagar (${validSelectedMacs.size})")
                            }
                        }
                    }

                    if (state.dualDevices.isEmpty()) {
                        Text(
                            text = "Nenhum dispositivo reportado ainda. Conecte aos fones com a Conexão Dupla ativa.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        state.dualDevices.forEach { dev ->
                            val isSelected = dev.mac in validSelectedMacs
                            val canDelete = !dev.isThisPhone && state.isInteractive && !state.deletingDualDevices

                            Surface(
                                shape = RoundedCornerShape(16.dp),
                                color = if (selectionMode && isSelected) {
                                    MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.55f)
                                } else {
                                    MaterialTheme.colorScheme.surfaceContainer
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(16.dp))
                                    .then(
                                        if (selectionMode && canDelete) {
                                            Modifier.clickable {
                                                selectedMacs = if (isSelected) {
                                                    validSelectedMacs - dev.mac
                                                } else {
                                                    validSelectedMacs + dev.mac
                                                }
                                            }
                                        } else {
                                            Modifier
                                        }
                                    )
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 14.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    if (selectionMode && !dev.isThisPhone) {
                                        Checkbox(
                                            checked = isSelected,
                                            enabled = canDelete,
                                            onCheckedChange = { checked ->
                                                selectedMacs = if (checked) {
                                                    validSelectedMacs + dev.mac
                                                } else {
                                                    validSelectedMacs - dev.mac
                                                }
                                            }
                                        )
                                        Spacer(modifier = Modifier.width(4.dp))
                                    } else {
                                        Icon(
                                            imageVector = Icons.Rounded.Devices,
                                            contentDescription = null,
                                            tint = if (dev.connected) MaterialTheme.colorScheme.primary
                                            else MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                        Spacer(modifier = Modifier.width(12.dp))
                                    }

                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = dev.name + if (dev.isThisPhone) " (Este aparelho)" else "",
                                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Medium)
                                        )
                                        Text(
                                            text = buildString {
                                                append(dev.mac)
                                                append(if (dev.connected) " • Conectado" else " • Anterior")
                                                if (dev.isPlaying) append(" • Tocando")
                                            },
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }

                                    if (!selectionMode && !dev.isThisPhone) {
                                        IconButton(
                                            onClick = { pendingDeleteTargets = listOf(dev) },
                                            enabled = canDelete
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.DeleteOutline,
                                                contentDescription = "Apagar ${dev.name} do fone",
                                                tint = MaterialTheme.colorScheme.error
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // 3. Material You Appearance Settings
        item {
            SectionHeader(
                title = "Aparência Material You",
                subtitle = "Cores dinâmicas do papel de parede (Android 12+) e tema"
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
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Palette,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Cores Dinâmicas (Material You)",
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold)
                            )
                            Text(
                                text = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                                    "Adapta a paleta às cores do seu sistema"
                                } else {
                                    "Requer Android 12+ (usando paleta Soft Jade)"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = state.dynamicColorEnabled,
                            onCheckedChange = onToggleDynamicColor,
                            enabled = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
                        )
                    }

                    SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                        ThemePreference.entries.forEachIndexed { idx, pref ->
                            SegmentedButton(
                                selected = state.themePreference == pref,
                                onClick = { onChangeTheme(pref) },
                                shape = SegmentedButtonDefaults.itemShape(
                                    index = idx,
                                    count = ThemePreference.entries.size
                                )
                            ) {
                                Text(pref.labelPt)
                            }
                        }
                    }
                }
            }
        }

        // 4. Live OPOv1 Hardware Analyzer & Packet Console
        item {
            SectionHeader(
                title = "Análise ao Vivo do Hardware (OPOv1)",
                subtitle = "Diagnóstico real do OnePlus Nord Buds 3 Pro de Jariones"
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
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        InfoPill("Modelo: 064414 (${state.productId})")
                        InfoPill("Firmware: ${state.firmwareVersion}")
                        InfoPill("Codec: ${state.activeCodec.label}")
                        InfoPill("Bitmap: ${state.supportedBitmapBits.size} bits")
                        InfoPill(
                            "Eventos: " + if (state.offeredEventCodes.isEmpty()) "—"
                            else state.offeredEventCodes.joinToString(",") { "0x%02X".format(it) }
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Rounded.Terminal,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "Log de Pacotes (${state.packetLog.size})",
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold)
                            )
                        }
                        Row {
                            IconButton(
                                onClick = {
                                    val text = state.packetLog.joinToString("\n") { entry ->
                                        "[${timeFmt.format(Date(entry.timestampMs))}] ${entry.direction} ${entry.summary}: ${entry.hex}"
                                    }
                                    clipboard.setText(AnnotatedString(text))
                                    onShowMessage("Log OPOv1 copiado para a área de transferência.")
                                }
                            ) {
                                Icon(Icons.Rounded.ContentCopy, contentDescription = "Copiar log")
                            }
                            IconButton(onClick = onClearPacketLog) {
                                Icon(Icons.Rounded.DeleteSweep, contentDescription = "Limpar log")
                            }
                        }
                    }

                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerHighest,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            if (state.packetLog.isEmpty()) {
                                Text(
                                    text = "Aguardando pacotes RFCOMM… Conecte ao fone ou ative o Modo Demo.",
                                    style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            } else {
                                state.packetLog.take(18).forEach { entry ->
                                    Column {
                                        Text(
                                            text = "[${timeFmt.format(Date(entry.timestampMs))}] ${entry.direction} • ${entry.summary}",
                                            style = MaterialTheme.typography.labelSmall.copy(
                                                fontFamily = FontFamily.Monospace,
                                                fontWeight = FontWeight.SemiBold
                                            ),
                                            color = when (entry.direction) {
                                                "TX" -> MaterialTheme.colorScheme.primary
                                                "RX" -> MaterialTheme.colorScheme.tertiary
                                                else -> MaterialTheme.colorScheme.secondary
                                            }
                                        )
                                        if (entry.hex.isNotBlank()) {
                                            Text(
                                                text = entry.hex,
                                                style = MaterialTheme.typography.labelSmall.copy(
                                                    fontFamily = FontFamily.Monospace
                                                ),
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        item { Spacer(modifier = Modifier.height(12.dp)) }
    }

    if (showFindWarning) {
        AlertDialog(
            onDismissRequest = { showFindWarning = false },
            title = { Text("Atenção — Fone no ouvido") },
            text = {
                Text("Um ou ambos os fones parecem estar nos ouvidos. O toque do \"Encontrar Meus Fones\" é alto e pode causar desconforto auditivo. Deseja tocar mesmo assim?")
            },
            confirmButton = {
                Button(
                    onClick = {
                        showFindWarning = false
                        onToggleFindEarbuds()
                    }
                ) {
                    Text("Tocar alerta")
                }
            },
            dismissButton = {
                TextButton(onClick = { showFindWarning = false }) {
                    Text("Cancelar")
                }
            }
        )
    }

    if (pendingDeleteTargets.isNotEmpty()) {
        val targets = pendingDeleteTargets
        val titleText = if (targets.size == 1) {
            "Apagar dispositivo do fone?"
        } else {
            "Apagar ${targets.size} dispositivos do fone?"
        }
        val bodyText = if (targets.size == 1) {
            "\"${targets.first().name}\" (${targets.first().mac}) será removido do registro de pareamento do OnePlus Nord Buds 3 Pro."
        } else {
            "Os seguintes dispositivos serão removidos do registro do fone:\n\n" +
                targets.joinToString("\n") { "• ${it.name} (${it.mac})" }
        }

        AlertDialog(
            onDismissRequest = { pendingDeleteTargets = emptyList() },
            title = { Text(titleText) },
            text = { Text(bodyText) },
            confirmButton = {
                Button(
                    onClick = {
                        onForgetDualDevices(targets)
                        pendingDeleteTargets = emptyList()
                        selectionMode = false
                        selectedMacs = emptySet()
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError
                    )
                ) {
                    Text("Apagar")
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingDeleteTargets = emptyList() }) {
                    Text("Cancelar")
                }
            }
        )
    }
}

@Composable
private fun FitResultBox(
    side: String,
    status: String,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainer
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Text(
                text = side,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.primary
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = status,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurface
            )
        }
    }
}

@Composable
private fun InfoPill(text: String) {
    Surface(
        shape = CircleShape,
        color = MaterialTheme.colorScheme.secondaryContainer
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSecondaryContainer,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
        )
    }
}
