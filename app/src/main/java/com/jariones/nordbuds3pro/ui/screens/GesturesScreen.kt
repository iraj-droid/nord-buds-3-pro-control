package com.jariones.nordbuds3pro.ui.screens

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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.TouchApp
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.jariones.nordbuds3pro.protocol.AncTopMode
import com.jariones.nordbuds3pro.protocol.GestureFunction
import com.jariones.nordbuds3pro.ui.NordBudsUiState
import com.jariones.nordbuds3pro.ui.components.SectionHeader

private data class GesturePickerSpec(
    val title: String,
    val device: Int,
    val button: Int,
    val action: Int,
    val options: List<GestureFunction>,
    val current: GestureFunction
)

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun GesturesScreen(
    state: NordBudsUiState,
    onUpdateGesture: (device: Int, button: Int, action: Int, fn: GestureFunction) -> Unit,
    onToggleAncHoldCycleBit: (Int) -> Unit
) {
    // 0 = Left (dev 01), 1 = Right (dev 02), 2 = Calls (dev 04, btn 06)
    var selectedTab by remember { mutableIntStateOf(0) }
    var activePicker by remember { mutableStateOf<GesturePickerSpec?>(null) }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            SectionHeader(
                title = "Controles por Toque",
                subtitle = "Personalização completa da tabela de gestos OPOv1 (0x0108 / 0x0401)"
            )
            SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                listOf("Esquerdo", "Direito", "Chamadas").forEachIndexed { idx, label ->
                    SegmentedButton(
                        selected = selectedTab == idx,
                        onClick = { selectedTab = idx },
                        shape = SegmentedButtonDefaults.itemShape(index = idx, count = 3)
                    ) {
                        Text(label)
                    }
                }
            }
        }

        if (selectedTab == 0 || selectedTab == 1) {
            val deviceCode = if (selectedTab == 0) 0x01 else 0x02
            val sideName = if (selectedTab == 0) "Fone Esquerdo" else "Fone Direito"

            item {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    val singleFn = state.gestureFor(deviceCode, 0x01, 0x01)
                    GestureRowCard(
                        title = "Toque único",
                        value = if (state.isInteractive && !state.canEditGestures) "Carregando…" else singleFn.labelPt,
                        enabled = state.canEditGestures,
                        onClick = {
                            activePicker = GesturePickerSpec(
                                title = "$sideName — Toque único",
                                device = deviceCode,
                                button = 0x01,
                                action = 0x01,
                                options = GestureFunction.SINGLE_TAP_OPTIONS,
                                current = singleFn
                            )
                        }
                    )

                    val doubleFn = state.gestureFor(deviceCode, 0x01, 0x02)
                    GestureRowCard(
                        title = "Toque duplo",
                        value = if (state.isInteractive && !state.canEditGestures) "Carregando…" else doubleFn.labelPt,
                        enabled = state.canEditGestures,
                        onClick = {
                            activePicker = GesturePickerSpec(
                                title = "$sideName — Toque duplo",
                                device = deviceCode,
                                button = 0x01,
                                action = 0x02,
                                options = GestureFunction.DOUBLE_TAP_OPTIONS,
                                current = doubleFn
                            )
                        }
                    )

                    val tripleFn = state.gestureFor(deviceCode, 0x01, 0x03)
                    GestureRowCard(
                        title = "Toque triplo",
                        value = if (state.isInteractive && !state.canEditGestures) "Carregando…" else tripleFn.labelPt,
                        enabled = state.canEditGestures,
                        onClick = {
                            activePicker = GesturePickerSpec(
                                title = "$sideName — Toque triplo",
                                device = deviceCode,
                                button = 0x01,
                                action = 0x03,
                                options = GestureFunction.TRIPLE_TAP_OPTIONS,
                                current = tripleFn
                            )
                        }
                    )

                    val longHoldFn = state.gestureFor(deviceCode, 0x01, 0x06)
                    GestureRowCard(
                        title = "Pressionar longo (3 s)",
                        value = if (state.isInteractive && !state.canEditGestures) "Carregando…" else longHoldFn.labelPt,
                        enabled = state.canEditGestures,
                        onClick = {
                            activePicker = GesturePickerSpec(
                                title = "$sideName — Pressionar longo (3 s)",
                                device = deviceCode,
                                button = 0x01,
                                action = 0x06,
                                options = GestureFunction.LONG_HOLD_OPTIONS,
                                current = longHoldFn
                            )
                        }
                    )
                }
            }

            // Hold (1s) ANC Cycle selector
            item {
                SectionHeader(
                    title = "Manter pressionado (1 s)",
                    subtitle = "Escolha quais modos de ruído alternar ao segurar qualquer fone (mínimo 2)"
                )
                Card(
                    shape = RoundedCornerShape(22.dp),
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
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            AncTopMode.entries.forEach { topMode ->
                                val selected = (state.ancHoldCycleMask and topMode.holdBit) != 0
                                FilterChip(
                                    selected = selected,
                                    enabled = state.isInteractive,
                                    onClick = { onToggleAncHoldCycleBit(topMode.holdBit) },
                                    label = { Text(topMode.labelPt) },
                                    leadingIcon = if (selected) {
                                        { Icon(Icons.Rounded.Check, contentDescription = null) }
                                    } else null
                                )
                            }
                        }
                        Text(
                            text = "Configuração compartilhada entre os dois fones via 0x0404 02 01.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        } else {
            // Call controls (dev 04, btn 06)
            item {
                val answerEnabled = state.gestureFor(0x04, 0x06, 0x02) == GestureFunction.ANSWER_END_CALL
                val declineEnabled = state.gestureFor(0x04, 0x06, 0x06) == GestureFunction.DECLINE_CALL

                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    CallGestureSwitchCard(
                        title = "Toque duplo em chamada",
                        subtitle = "Atender ou encerrar chamada (0x1D)",
                        checked = answerEnabled,
                        enabled = state.isInteractive,
                        onCheckedChange = { on ->
                            onUpdateGesture(
                                0x04,
                                0x06,
                                0x02,
                                if (on) GestureFunction.ANSWER_END_CALL else GestureFunction.NONE
                            )
                        }
                    )
                    CallGestureSwitchCard(
                        title = "Manter pressionado em chamada",
                        subtitle = "Recusar chamada recebida (0x1C)",
                        checked = declineEnabled,
                        enabled = state.isInteractive,
                        onCheckedChange = { on ->
                            onUpdateGesture(
                                0x04,
                                0x06,
                                0x06,
                                if (on) GestureFunction.DECLINE_CALL else GestureFunction.NONE
                            )
                        }
                    )
                }
            }
        }

        item { Spacer(modifier = Modifier.height(12.dp)) }
    }

    activePicker?.let { spec ->
        ModalBottomSheet(onDismissRequest = { activePicker = null }) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 24.dp)
            ) {
                Text(
                    text = spec.title,
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 12.dp)
                )
                spec.options.forEach { option ->
                    val selected = option == spec.current
                    ListItem(
                        headlineContent = {
                            Text(
                                text = option.labelPt,
                                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal
                            )
                        },
                        trailingContent = if (selected) {
                            {
                                Icon(
                                    imageVector = Icons.Rounded.Check,
                                    contentDescription = "Selecionado",
                                    tint = MaterialTheme.colorScheme.primary
                                )
                            }
                        } else null,
                        modifier = Modifier.clickable {
                            onUpdateGesture(spec.device, spec.button, spec.action, option)
                            activePicker = null
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun GestureRowCard(
    title: String,
    value: String,
    enabled: Boolean,
    onClick: () -> Unit
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(22.dp))
            .clickable(enabled = enabled, onClick = onClick),
        shape = RoundedCornerShape(22.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = Icons.Rounded.TouchApp,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary
            )
            Spacer(modifier = Modifier.width(14.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold)
                )
                Text(
                    text = value,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.primary
                )
            }
            Icon(
                imageVector = Icons.Rounded.ChevronRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun CallGestureSwitchCard(
    title: String,
    subtitle: String,
    checked: Boolean,
    enabled: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Surface(
        shape = RoundedCornerShape(22.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = Icons.Rounded.Call,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary
            )
            Spacer(modifier = Modifier.width(14.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold)
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Switch(
                checked = checked,
                onCheckedChange = onCheckedChange,
                enabled = enabled
            )
        }
    }
}
