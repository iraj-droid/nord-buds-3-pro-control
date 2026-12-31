package com.jariones.nordbuds3pro.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Speaker
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.jariones.nordbuds3pro.protocol.BuiltInEqPreset
import com.jariones.nordbuds3pro.protocol.CustomEqPreset
import com.jariones.nordbuds3pro.protocol.NordBudsProtocol
import com.jariones.nordbuds3pro.ui.NordBudsUiState
import com.jariones.nordbuds3pro.ui.components.EqCurvePreview
import com.jariones.nordbuds3pro.ui.components.FeatureSwitchCard
import com.jariones.nordbuds3pro.ui.components.SectionHeader
import kotlin.math.roundToInt

@Composable
fun SoundScreen(
    state: NordBudsUiState,
    onSelectBuiltInEq: (BuiltInEqPreset) -> Unit,
    onSelectCustomEq: (CustomEqPreset) -> Unit,
    onCreateCustomEq: (name: String, gains: List<Int>) -> Unit,
    onSaveCustomEq: (CustomEqPreset) -> Unit,
    onDeleteCustomEq: (CustomEqPreset) -> Unit,
    onToggleBassWave: (Boolean) -> Unit,
    onChangeBassWaveLevel: (Int) -> Unit,
    onToggleGoldenSound: (Boolean) -> Unit
) {
    var editingPreset by remember { mutableStateOf<CustomEqPreset?>(null) }
    var creatingNew by remember { mutableStateOf(false) }

    val activeGains = remember(state.currentEqId, state.customPresets) {
        val custom = state.customPresets.firstOrNull { it.id == state.currentEqId || it.selected }
        if (custom != null) {
            custom.gains
        } else {
            when (BuiltInEqPreset.fromSlot(state.currentEqId)) {
                BuiltInEqPreset.BALANCED -> listOf(0, 0, 0, 0, 0, 0)
                BuiltInEqPreset.SERENADE -> listOf(-1, 0, 2, 3, 2, 1)
                BuiltInEqPreset.BASS -> listOf(4, 3, 0, 0, 1, 1)
                null -> listOf(0, 0, 0, 0, 0, 0)
            }
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // 1. Live Curve + Sound Master EQ Built-in Presets
        item {
            SectionHeader(
                title = "Sound Master EQ",
                subtitle = "Perfis DSP internos do driver dinâmico de 12,4 mm titanizado"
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
                    EqCurvePreview(gains = activeGains)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        listOf("62Hz", "250Hz", "1kHz", "4kHz", "8kHz", "16kHz").forEach { f ->
                            Text(
                                text = f,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(2.dp))

                    BuiltInEqPreset.entries.forEach { preset ->
                        val selected = state.currentEqId == preset.slot
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(18.dp))
                                .clickable(enabled = state.isInteractive) { onSelectBuiltInEq(preset) },
                            shape = RoundedCornerShape(18.dp),
                            color = if (selected) {
                                MaterialTheme.colorScheme.primaryContainer
                            } else {
                                MaterialTheme.colorScheme.surfaceContainer
                            },
                            border = if (selected) {
                                BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary)
                            } else null
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 14.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.GraphicEq,
                                    contentDescription = null,
                                    tint = if (selected) MaterialTheme.colorScheme.onPrimaryContainer
                                    else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Spacer(modifier = Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = preset.labelPt,
                                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                                        color = if (selected) MaterialTheme.colorScheme.onPrimaryContainer
                                        else MaterialTheme.colorScheme.onSurface
                                    )
                                    Text(
                                        text = preset.descriptionPt,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = if (selected) MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f)
                                        else MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                if (selected) {
                                    Icon(
                                        imageVector = Icons.Rounded.CheckCircle,
                                        contentDescription = "Selecionado",
                                        tint = MaterialTheme.colorScheme.primary
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // 2. BassWave™ 2.0 Enhancement
        item {
            SectionHeader(
                title = "BassWave™ 2.0",
                subtitle = "Reforço dinâmico de graves (-5 a +5) via comandos 0x0403 1D e 0x041B"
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
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Speaker,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Algoritmo BassWave™",
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold)
                            )
                            Text(
                                text = if (state.bassWaveEnabled) {
                                    "Ativo no nível ${formatSigned(state.bassWaveLevel)}"
                                } else {
                                    "Desativado"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Surface(
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.secondaryContainer
                        ) {
                            Text(
                                text = formatSigned(state.bassWaveLevel),
                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width(10.dp))
                        Switch(
                            checked = state.bassWaveEnabled,
                            onCheckedChange = onToggleBassWave,
                            enabled = state.isInteractive
                        )
                    }

                    var sliderDraft by remember(state.bassWaveLevel) {
                        mutableFloatStateOf(state.bassWaveLevel.toFloat())
                    }
                    Slider(
                        value = sliderDraft,
                        onValueChange = { sliderDraft = it },
                        onValueChangeFinished = { onChangeBassWaveLevel(sliderDraft.roundToInt()) },
                        valueRange = -5f..5f,
                        steps = 9,
                        enabled = state.isInteractive
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("-5 (Suave)", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text("0", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text("+5 (Máximo)", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }

        // 3. Custom 6-Band EQ Presets (up to 3 stored on earbuds)
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                SectionHeader(
                    title = "Equalizador Personalizado",
                    subtitle = "${state.customPresets.size}/${NordBudsProtocol.CUSTOM_EQ_LIMIT} perfis salvos no fone (6 bandas)"
                )
                FilledTonalButton(
                    onClick = { creatingNew = true },
                    enabled = state.isInteractive && state.customPresets.size < NordBudsProtocol.CUSTOM_EQ_LIMIT
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Novo")
                }
            }

            if (state.customPresets.isEmpty()) {
                Surface(
                    shape = RoundedCornerShape(22.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "Nenhum perfil personalizado salvo nos fones. Toque em \"Novo\" para criar um equalizador de 6 bandas (-6 a +6 dB).",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(16.dp)
                    )
                }
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    state.customPresets.forEach { preset ->
                        val selected = state.currentEqId == preset.id || preset.selected
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(20.dp))
                                .clickable(enabled = state.isInteractive) { onSelectCustomEq(preset) },
                            shape = RoundedCornerShape(20.dp),
                            color = if (selected) {
                                MaterialTheme.colorScheme.primaryContainer
                            } else {
                                MaterialTheme.colorScheme.surfaceContainerLow
                            }
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = preset.name,
                                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold)
                                    )
                                    Text(
                                        text = preset.gains.joinToString("  ") { formatSigned(it) } + " dB",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                IconButton(
                                    onClick = { editingPreset = preset },
                                    enabled = state.isInteractive
                                ) {
                                    Icon(Icons.Rounded.Edit, contentDescription = "Editar")
                                }
                                IconButton(
                                    onClick = { onDeleteCustomEq(preset) },
                                    enabled = state.isInteractive
                                ) {
                                    Icon(Icons.Rounded.DeleteOutline, contentDescription = "Excluir")
                                }
                            }
                        }
                    }
                }
            }
        }

        // 4. Golden Sound (Hearing Profile 0x0B)
        item {
            SectionHeader(
                title = "Golden Sound",
                subtitle = "Perfil de compensação auditiva armazenado na memória dos fones"
            )
            FeatureSwitchCard(
                icon = Icons.Rounded.AutoAwesome,
                title = "Ativar Golden Sound",
                subtitle = "Aplica o filtro auditivo personalizado salvo no fone (chave 0x0B)",
                checked = state.goldenSoundEnabled,
                enabled = state.isInteractive,
                onCheckedChange = onToggleGoldenSound
            )
        }

        item { Spacer(modifier = Modifier.height(12.dp)) }
    }

    // Create / Edit 6-Band Custom EQ Dialog
    if (creatingNew || editingPreset != null) {
        val base = editingPreset ?: CustomEqPreset(
            id = 0,
            name = "Meu Som ${state.customPresets.size + 1}",
            freqs = NordBudsProtocol.CUSTOM_EQ_FREQS,
            gains = listOf(0, 0, 0, 0, 0, 0)
        )
        CustomEqEditorDialog(
            initial = base,
            isNew = creatingNew,
            onDismiss = {
                creatingNew = false
                editingPreset = null
            },
            onSave = { name, gains ->
                if (creatingNew) {
                    onCreateCustomEq(name, gains)
                } else {
                    onSaveCustomEq(base.copy(name = name, gains = gains, selected = true))
                }
                creatingNew = false
                editingPreset = null
            }
        )
    }
}

@Composable
private fun CustomEqEditorDialog(
    initial: CustomEqPreset,
    isNew: Boolean,
    onDismiss: () -> Unit,
    onSave: (name: String, gains: List<Int>) -> Unit
) {
    var name by remember { mutableStateOf(initial.name) }
    val gains = remember {
        mutableStateListOf<Int>().apply {
            addAll(List(6) { idx -> initial.gains.getOrElse(idx) { 0 }.coerceIn(-6, 6) })
        }
    }
    val freqLabels = listOf("62 Hz", "250 Hz", "1 kHz", "4 kHz", "8 kHz", "16 kHz")

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (isNew) "Novo Equalizador (6 bandas)" else "Editar Equalizador") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { if (it.length <= 20) name = it },
                    label = { Text("Nome do perfil") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                EqCurvePreview(gains = gains.toList(), modifier = Modifier.height(92.dp))
                freqLabels.forEachIndexed { idx, label ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = label,
                            style = MaterialTheme.typography.labelMedium,
                            modifier = Modifier.width(50.dp)
                        )
                        Slider(
                            value = gains[idx].toFloat(),
                            onValueChange = { gains[idx] = it.roundToInt().coerceIn(-6, 6) },
                            valueRange = -6f..6f,
                            steps = 11,
                            modifier = Modifier.weight(1f)
                        )
                        Text(
                            text = "${formatSigned(gains[idx])} dB",
                            style = MaterialTheme.typography.labelMedium,
                            modifier = Modifier.width(46.dp)
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(onClick = { onSave(name, gains.toList()) }) {
                Text("Salvar no fone")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancelar")
            }
        }
    )
}

private fun formatSigned(value: Int): String = if (value > 0) "+$value" else "$value"
