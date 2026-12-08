package gg.veyra.client.party

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import gg.veyra.client.VeyraConfig
import gg.veyra.client.network.eos.EosNativeSupport
import kotlin.math.log10

object PartyVoiceSettings {
    private const val DEFAULT_VOLUME = 1f
    private const val MAX_VOLUME = 2f
    private const val MIN_DB = -70f
    private const val DB_PER_STEP = 0.6f

    var memberVolumes by mutableStateOf(parseVolumes(VeyraConfig.voiceMemberVolumes))
        private set

    var memberMutes by mutableStateOf(parseMutes(VeyraConfig.voiceMemberMutes))
        private set

    var soundVolumes by mutableStateOf(parseVolumes(VeyraConfig.voiceSoundMemberVolumes))
        private set

    var soundMutes by mutableStateOf(parseMutes(VeyraConfig.voiceSoundMemberMutes))
        private set

    fun inputDevice(): String = VeyraConfig.voiceInputDevice

    fun outputDevice(): String = VeyraConfig.voiceOutputDevice

    fun inputGain(): Float = VeyraConfig.voiceInputVolume / 100f

    fun outputGain(): Float = VeyraConfig.voiceOutputVolume / 100f

    fun inputVolume(): Float = VeyraConfig.voiceInputVolume

    fun outputVolume(): Float = VeyraConfig.voiceOutputVolume

    fun setInputVolume(percent: Float) {
        VeyraConfig.voiceInputVolume = percent
    }

    fun setOutputVolume(percent: Float) {
        VeyraConfig.voiceOutputVolume = percent
    }

    fun saveVolumes() = VeyraConfig.save()

    fun inputMode(): VoiceInputMode = VeyraConfig.voiceInputMode

    fun setInputMode(mode: VoiceInputMode) {
        VeyraConfig.voiceInputMode = mode
        VeyraConfig.save()
    }

    fun proximityRange(): Float = VeyraConfig.voiceProximityRange.coerceIn(16f, 128f)

    fun pushToTalk(): Boolean = VeyraConfig.voiceInputMode == VoiceInputMode.PUSH_TO_TALK

    fun pushToMute(): Boolean = VeyraConfig.voiceInputMode == VoiceInputMode.PUSH_TO_MUTE

    fun autoSensitivity(): Boolean = VeyraConfig.voiceAutoSensitivity && NoiseSuppressor.available

    fun setAutoSensitivity(enabled: Boolean) {
        VeyraConfig.voiceAutoSensitivity = enabled
        VeyraConfig.save()
    }

    fun noiseStrength(): Float = VeyraConfig.voiceNoiseStrength.coerceIn(0f, 100f)

    fun setNoiseStrength(percent: Float) {
        VeyraConfig.voiceNoiseStrength = percent.coerceIn(0f, 100f)
    }

    fun echoCancellation(): Boolean = VeyraConfig.voiceEchoCancellation

    fun setEchoCancellation(enabled: Boolean) {
        VeyraConfig.voiceEchoCancellation = enabled
        VeyraConfig.save()
        PartyVoice.onSettingsChanged()
    }

    fun announceJoins(): Boolean = VeyraConfig.voiceAnnounceJoins

    fun setAnnounceJoins(enabled: Boolean) {
        VeyraConfig.voiceAnnounceJoins = enabled
        VeyraConfig.save()
    }

    fun soundboardOthers(): Float = VeyraConfig.voiceSoundboardOthers

    fun setSoundboardOthers(percent: Float) {
        VeyraConfig.voiceSoundboardOthers = percent
    }

    fun soundVolumeOf(player: String): Float = soundVolumes[player.lowercase()] ?: DEFAULT_VOLUME

    fun isSoundMuted(player: String): Boolean = player.lowercase() in soundMutes

    fun setSoundVolume(player: String, volume: Float) {
        val key = player.lowercase()
        val clamped = volume.coerceIn(0f, MAX_VOLUME)
        soundVolumes = if (clamped == DEFAULT_VOLUME) soundVolumes - key else soundVolumes + (key to clamped)
        VeyraConfig.voiceSoundMemberVolumes = soundVolumes.entries.joinToString(",") { "${it.key}=${it.value}" }
        VeyraConfig.save()
    }

    fun toggleSoundMute(player: String) {
        val key = player.lowercase()
        soundMutes = if (key in soundMutes) soundMutes - key else soundMutes + key
        VeyraConfig.voiceSoundMemberMutes = soundMutes.joinToString(",")
        VeyraConfig.save()
    }

    fun activityThreshold(): Float {
        val db = MIN_DB + VeyraConfig.voiceActivityThreshold.coerceIn(0f, 100f) * DB_PER_STEP
        return Math.pow(10.0, db / 20.0).toFloat()
    }

    fun sensitivity(): Float = VeyraConfig.voiceActivityThreshold

    fun setSensitivity(value: Float) {
        VeyraConfig.voiceActivityThreshold = value.coerceIn(0f, 100f)
    }

    fun levelPosition(level: Float): Float {
        if (level <= 0f) return 0f
        val db = 20f * log10(level)
        return ((db - MIN_DB) / (DB_PER_STEP * 100f)).coerceIn(0f, 1f)
    }

    fun noiseSuppression(): Boolean = VeyraConfig.voiceNoiseSuppression && NoiseSuppressor.available

    fun setNoiseSuppression(enabled: Boolean) {
        VeyraConfig.voiceNoiseSuppression = enabled
        VeyraConfig.save()
    }

    fun soundboardVolume(): Float = VeyraConfig.voiceSoundboardVolume

    fun setSoundboardVolume(percent: Float) {
        VeyraConfig.voiceSoundboardVolume = percent
    }

    fun soundboardMonitor(): Float = VeyraConfig.voiceSoundboardMonitor

    fun setSoundboardMonitor(percent: Float) {
        VeyraConfig.voiceSoundboardMonitor = percent
    }

    fun voiceAvailable(): Boolean = VeyraConfig.voiceEnabled && EosNativeSupport.unsupportedReason == null

    fun volumeOf(player: String): Float = memberVolumes[player.lowercase()] ?: DEFAULT_VOLUME

    fun isMuted(player: String): Boolean = player.lowercase() in memberMutes

    fun setVolume(player: String, volume: Float) {
        val key = player.lowercase()
        val clamped = volume.coerceIn(0f, MAX_VOLUME)
        memberVolumes = if (clamped == DEFAULT_VOLUME) memberVolumes - key else memberVolumes + (key to clamped)
        VeyraConfig.voiceMemberVolumes = memberVolumes.entries.joinToString(",") { "${it.key}=${it.value}" }
        VeyraConfig.save()
    }

    fun toggleMute(player: String) {
        val key = player.lowercase()
        memberMutes = if (key in memberMutes) memberMutes - key else memberMutes + key
        VeyraConfig.voiceMemberMutes = memberMutes.joinToString(",")
        VeyraConfig.save()
    }

    fun setInputDevice(name: String) {
        VeyraConfig.voiceInputDevice = name
        VeyraConfig.save()
        PartyVoice.onSettingsChanged(restartAudio = true)
    }

    fun setOutputDevice(name: String) {
        VeyraConfig.voiceOutputDevice = name
        VeyraConfig.save()
        PartyVoice.onSettingsChanged(restartAudio = true)
    }

    private fun parseVolumes(raw: String): Map<String, Float> = raw.split(',').mapNotNull { entry ->
        val key = entry.substringBefore('=', "").trim().lowercase()
        val value = entry.substringAfter('=', "").toFloatOrNull()
        if (key.isEmpty() || value == null) null else key to value.coerceIn(0f, MAX_VOLUME)
    }.toMap()

    private fun parseMutes(raw: String): Set<String> = raw.split(',').map { it.trim().lowercase() }.filter { it.isNotEmpty() }.toSet()
}
