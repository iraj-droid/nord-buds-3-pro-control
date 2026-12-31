package com.jariones.nordbuds3pro.protocol

/**
 * Domain models representing every controllable option of the OnePlus Nord Buds 3 Pro (064414).
 */
enum class AncTopMode(val labelPt: String, val holdBit: Int) {
    ANC("Cancelamento", 0x02),
    OFF("Desligado", 0x01),
    TRANSPARENCY("Transparência", 0x04)
}

enum class AncMode(
    val topMode: AncTopMode,
    val labelPt: String,
    val shortLabelPt: String,
    val setBitMask: Int
) {
    OFF(AncTopMode.OFF, "Desligado", "Desligado", 0x0001),
    TRANSPARENCY(AncTopMode.TRANSPARENCY, "Transparência", "Transparência", 0x0004),
    ANC_GENERIC(AncTopMode.ANC, "Cancelamento de Ruído", "ANC", 0x0002),
    ANC_SMART(AncTopMode.ANC, "Inteligente (Auto)", "Inteligente", 0x0080),
    ANC_DEEP(AncTopMode.ANC, "Alto (até 49 dB)", "Alto", 0x0010),
    ANC_MEDIUM(AncTopMode.ANC, "Moderado", "Moderado", 0x0020),
    ANC_LIGHT(AncTopMode.ANC, "Baixo (Suave)", "Baixo", 0x0040);

    companion object {
        val ancLevels = listOf(ANC_SMART, ANC_DEEP, ANC_MEDIUM, ANC_LIGHT)

        fun fromReportMask(mask: Int): AncMode = when {
            (mask and 0x0080) != 0 -> ANC_SMART
            (mask and 0x0010) != 0 -> ANC_DEEP
            (mask and 0x0020) != 0 -> ANC_MEDIUM
            (mask and 0x0040) != 0 -> ANC_LIGHT
            (mask and 0x0304) != 0 -> TRANSPARENCY // 0x0004, 0x0100, 0x0200
            (mask and 0x0009) != 0 -> OFF          // 0x0001, 0x0008
            (mask and 0x0002) != 0 -> ANC_GENERIC
            else -> OFF
        }

        fun fromSmartSubMask(mask: Int): AncMode? = when {
            (mask and 0x0010) != 0 -> ANC_DEEP
            (mask and 0x0020) != 0 -> ANC_MEDIUM
            (mask and 0x0040) != 0 -> ANC_LIGHT
            else -> null
        }
    }
}

enum class BuiltInEqPreset(
    val slot: Int,
    val labelPt: String,
    val descriptionPt: String
) {
    BALANCED(3, "Equilibrado", "Graves, médios e agudos naturais para qualquer estilo"),
    SERENADE(4, "Serenata", "Vocais cristalinos e instrumentos acústicos destacados"),
    BASS(5, "Graves", "Subgraves reforçados com impacto extra");

    companion object {
        fun fromSlot(slot: Int): BuiltInEqPreset? = entries.firstOrNull { it.slot == slot }
    }
}

data class CustomEqPreset(
    val id: Int,
    val name: String,
    val freqs: List<Int> = NordBudsProtocol.CUSTOM_EQ_FREQS,
    val gains: List<Int> = List(6) { 0 },
    val selected: Boolean = false
)

enum class WearState(val labelPt: String) {
    UNKNOWN("Desconhecido"),
    IN_CASE_CLOSED("No estojo"),
    IN_CASE_OPEN("No estojo (aberto)"),
    OUT_OF_EAR("Fora do ouvido"),
    IN_EAR("No ouvido");

    companion object {
        fun fromRaw(raw: Int): WearState {
            val clean = raw and 0x07 // clear bit 3 (fall reminder)
            return when (clean) {
                0 -> IN_CASE_CLOSED
                4 -> IN_CASE_OPEN
                1, 5 -> OUT_OF_EAR
                2, 3, 7 -> IN_EAR
                else -> UNKNOWN
            }
        }
    }
}

data class PartBattery(
    val level: Int? = null,
    val charging: Boolean = false,
    val wearState: WearState = WearState.UNKNOWN
)

data class GestureEntry(
    val device: Int,   // 0x01 Left, 0x02 Right, 0x04 Both (calls)
    val button: Int,   // 0x01 Main, 0x06 Call
    val action: Int,   // 0x01 Single, 0x02 Double, 0x03 Triple, 0x04 Hold (1s), 0x06 Long Hold (3s)
    val function: Int
)

enum class GestureFunction(val code: Int, val labelPt: String) {
    NONE(0x00, "Nenhum"),
    PLAY_PAUSE(0x01, "Reproduzir / Pausar"),
    VOICE_ASSISTANT(0x03, "Assistente de Voz"),
    PREVIOUS_TRACK(0x05, "Faixa Anterior"),
    NEXT_TRACK(0x06, "Próxima Faixa"),
    ANC_CYCLE(0x08, "Alternar Controle de Ruído"),
    VOLUME_UP(0x0B, "Aumentar Volume"),
    VOLUME_DOWN(0x0C, "Diminuir Volume"),
    GAME_MODE(0x11, "Modo Jogo (Baixa Latência)"),
    DECLINE_CALL(0x1C, "Recusar Chamada"),
    ANSWER_END_CALL(0x1D, "Atender / Encerrar Chamada");

    companion object {
        fun fromCode(code: Int): GestureFunction =
            entries.firstOrNull { it.code == code } ?: NONE

        // Verified allowed options per action on OnePlus Nord Buds 3 Pro (064414)
        val SINGLE_TAP_OPTIONS = listOf(NONE, PLAY_PAUSE)
        val DOUBLE_TAP_OPTIONS = listOf(NONE, PLAY_PAUSE, PREVIOUS_TRACK, NEXT_TRACK, VOICE_ASSISTANT, GAME_MODE)
        val TRIPLE_TAP_OPTIONS = listOf(NONE, PREVIOUS_TRACK, NEXT_TRACK, VOICE_ASSISTANT, GAME_MODE)
        val LONG_HOLD_OPTIONS = listOf(NONE, VOLUME_UP, VOLUME_DOWN)
    }
}

data class DualConnectedDevice(
    val mac: String,
    val name: String,
    val connected: Boolean,
    val isThisPhone: Boolean,
    val isMainAudio: Boolean,
    val isPlaying: Boolean
) {
    /** Standard MAC byte order (AA:BB:CC:DD:EE:FF -> [AA, BB, CC, DD, EE, FF]), used by 0x0429. */
    fun macBytesWrittenOrder(): ByteArray? {
        val parts = mac.split(":")
        if (parts.size != 6) return null
        return try {
            ByteArray(6) { i -> parts[i].toInt(16).toByte() }
        } catch (_: NumberFormatException) {
            null
        }
    }

    /** Reversed MAC byte order matching 0x8112 list entries, used by 0x040B. */
    fun macBytesListOrder(): ByteArray? = macBytesWrittenOrder()?.reversedArray()
}

enum class FitTestResult(val labelPt: String) {
    IDLE("Não testado"),
    TESTING("Testando vedação…"),
    GOOD("Bom ajuste"),
    AVERAGE("Ajuste médio — ajuste o fone"),
    POOR("Vedação fraca — troque a ponteira"),
    ERROR("Erro no teste — verifique se ambos estão nos ouvidos");

    companion object {
        fun fromCode(code: Int): FitTestResult = when (code) {
            1 -> GOOD
            0 -> AVERAGE
            6 -> POOR
            else -> ERROR
        }
    }
}

enum class PersonalAncStatus(val labelPt: String) {
    IDLE("Pronto para calibrar"),
    TESTING("Calibrando canal auditivo…"),
    APPLIED("ANC Personalizado aplicado"),
    TOO_QUIET("Ambiente silencioso demais"),
    POOR_FIT("Ajuste ruim — reposicione os fones"),
    WIND_DETECTED("Vento detectado — tente em local fechado"),
    MOVEMENT("Movimento detectado — fique parado"),
    AUDIO_BUSY("Pause áudios ou chamadas antes do teste"),
    DEVICE_BUSY("Outro dispositivo conectado está ocupado");

    companion object {
        fun fromPushCode(code: Int): PersonalAncStatus = when (code) {
            0 -> APPLIED
            1 -> TOO_QUIET
            2 -> POOR_FIT
            3 -> WIND_DETECTED
            4 -> MOVEMENT
            5 -> AUDIO_BUSY
            else -> IDLE
        }
    }
}

enum class AudioCodec(val code: Int, val label: String) {
    UNKNOWN(0, "Desconhecido"),
    SBC(1, "SBC"),
    AAC(2, "AAC"),
    LDAC(3, "LDAC"),
    APTX(4, "aptX"),
    APTX_HD(5, "aptX HD"),
    APTX_ADAPTIVE(6, "aptX Adaptive"),
    LHDC(7, "LHDC"),
    LHDC_V5(8, "LHDC 5.0");

    companion object {
        fun fromCode(code: Int): AudioCodec = entries.firstOrNull { it.code == code } ?: UNKNOWN
    }
}

data class PacketLogEntry(
    val timestampMs: Long,
    val direction: String, // "TX" or "RX"
    val summary: String,
    val hex: String
)
