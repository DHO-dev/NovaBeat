package com.example.audio

import org.json.JSONArray
import org.json.JSONObject

enum class SynthPreset(val label: String, val description: String) {
    NEON_SYNTH("Néon Synth", "Onde sawtooth brillante & futuriste"),
    WARM_LOFI("Lo-Fi Velours", "Piano électrique doux & chaleureux"),
    DEEP_BASS("Basse Profonde", "Sub analogique & lead percutant"),
    AURORA_PAD("Pad Aurore", "Nappes éthérées & harmoniques douces"),
    AFRO_PLUCK("Afro Pluck", "Percussions boisées & marimba synth");

    companion object {
        fun fromId(raw: String?): SynthPreset =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: NEON_SYNTH
    }
}

data class AudioEffectsConfig(
    val leadVolume: Float = 0.9f,
    val bassVolume: Float = 0.95f,
    val chordsVolume: Float = 0.7f,
    val drumsVolume: Float = 1.0f,
    val reverbMix: Float = 0.35f,
    val echoMix: Float = 0.25f,
    val brightness: Float = 0.8f,
    val bassBoost: Float = 0.35f,
    val swing: Float = 0.08f,
    val trimStartRatio: Float = 0.0f,
    val trimEndRatio: Float = 1.0f,
    val fadeOutEnabled: Boolean = true
) {
    fun toJsonObject(): JSONObject = JSONObject().apply {
        put("leadVolume", leadVolume.toDouble())
        put("bassVolume", bassVolume.toDouble())
        put("chordsVolume", chordsVolume.toDouble())
        put("drumsVolume", drumsVolume.toDouble())
        put("reverbMix", reverbMix.toDouble())
        put("echoMix", echoMix.toDouble())
        put("brightness", brightness.toDouble())
        put("bassBoost", bassBoost.toDouble())
        put("swing", swing.toDouble())
        put("trimStartRatio", trimStartRatio.toDouble())
        put("trimEndRatio", trimEndRatio.toDouble())
        put("fadeOutEnabled", fadeOutEnabled)
    }

    companion object {
        fun fromJsonObject(obj: JSONObject?): AudioEffectsConfig {
            if (obj == null) return AudioEffectsConfig()
            return AudioEffectsConfig(
                leadVolume = obj.optDouble("leadVolume", 0.9).toFloat().coerceIn(0f, 1.5f),
                bassVolume = obj.optDouble("bassVolume", 0.95).toFloat().coerceIn(0f, 1.5f),
                chordsVolume = obj.optDouble("chordsVolume", 0.7).toFloat().coerceIn(0f, 1.5f),
                drumsVolume = obj.optDouble("drumsVolume", 1.0).toFloat().coerceIn(0f, 1.5f),
                reverbMix = obj.optDouble("reverbMix", 0.35).toFloat().coerceIn(0f, 1f),
                echoMix = obj.optDouble("echoMix", 0.25).toFloat().coerceIn(0f, 1f),
                brightness = obj.optDouble("brightness", 0.8).toFloat().coerceIn(0.15f, 1f),
                bassBoost = obj.optDouble("bassBoost", 0.35).toFloat().coerceIn(0f, 1f),
                swing = obj.optDouble("swing", 0.08).toFloat().coerceIn(0f, 0.35f),
                trimStartRatio = obj.optDouble("trimStartRatio", 0.0).toFloat().coerceIn(0f, 0.45f),
                trimEndRatio = obj.optDouble("trimEndRatio", 1.0).toFloat().coerceIn(0.55f, 1f),
                fadeOutEnabled = obj.optBoolean("fadeOutEnabled", true)
            )
        }
    }
}

data class MusicBlueprint(
    val bpm: Int = 120,
    val bars: Int = 8,
    val musicalKey: String = "Am",
    val synthPreset: SynthPreset = SynthPreset.NEON_SYNTH,
    val chordRoots: List<Int> = listOf(57, 53, 48, 55),
    val melodyNotes: List<Int> = listOf(69, 0, 72, 76, 74, 0, 72, 71, 69, 0, 67, 69, 72, 0, 74, 72),
    val bassNotes: List<Int> = listOf(45, 0, 45, 0, 41, 0, 41, 0, 36, 0, 36, 0, 43, 0, 43, 45),
    val kickSteps: List<Int> = listOf(1, 0, 0, 0, 1, 0, 0, 0, 1, 0, 0, 0, 1, 0, 1, 0),
    val snareSteps: List<Int> = listOf(0, 0, 0, 0, 1, 0, 0, 0, 0, 0, 0, 0, 1, 0, 0, 1),
    val hihatSteps: List<Int> = listOf(1, 0, 1, 0, 1, 0, 1, 1, 1, 0, 1, 0, 1, 0, 1, 1),
    val effects: AudioEffectsConfig = AudioEffectsConfig()
) {
    fun estimatedDurationSeconds(): Int {
        val rawSec = (bars * 4.0 * 60.0 / bpm.coerceIn(60, 200))
        val trimmed = rawSec * (effects.trimEndRatio - effects.trimStartRatio).coerceIn(0.2f, 1f)
        return trimmed.toInt().coerceIn(4, 600)
    }

    fun toJson(): String = JSONObject().apply {
        put("bpm", bpm.coerceIn(50, 200))
        put("bars", bars.coerceIn(4, 16))
        put("musicalKey", musicalKey)
        put("synthPreset", synthPreset.name)
        put("chordRoots", JSONArray(chordRoots))
        put("melodyNotes", JSONArray(melodyNotes))
        put("bassNotes", JSONArray(bassNotes))
        put("kickSteps", JSONArray(kickSteps))
        put("snareSteps", JSONArray(snareSteps))
        put("hihatSteps", JSONArray(hihatSteps))
        put("effects", effects.toJsonObject())
    }.toString()

    companion object {
        private fun JSONArray?.toFixedIntList(size: Int, defaultList: List<Int>): List<Int> {
            if (this == null || length() == 0) return defaultList
            return List(size) { idx ->
                if (idx < length()) optInt(idx, defaultList[idx % defaultList.size])
                else defaultList[idx % defaultList.size]
            }
        }

        fun fromJson(raw: String): MusicBlueprint {
            return try {
                val obj = JSONObject(raw)
                val defaults = MusicBlueprint()
                MusicBlueprint(
                    bpm = obj.optInt("bpm", 120).coerceIn(50, 200),
                    bars = obj.optInt("bars", 8).coerceIn(4, 16),
                    musicalKey = obj.optString("musicalKey", "Am").ifBlank { "Am" },
                    synthPreset = SynthPreset.fromId(obj.optString("synthPreset")),
                    chordRoots = obj.optJSONArray("chordRoots").toFixedIntList(4, defaults.chordRoots),
                    melodyNotes = obj.optJSONArray("melodyNotes").toFixedIntList(16, defaults.melodyNotes),
                    bassNotes = obj.optJSONArray("bassNotes").toFixedIntList(16, defaults.bassNotes),
                    kickSteps = obj.optJSONArray("kickSteps").toFixedIntList(16, defaults.kickSteps).map { if (it > 0) 1 else 0 },
                    snareSteps = obj.optJSONArray("snareSteps").toFixedIntList(16, defaults.snareSteps).map { if (it > 0) 1 else 0 },
                    hihatSteps = obj.optJSONArray("hihatSteps").toFixedIntList(16, defaults.hihatSteps).map { if (it > 0) 1 else 0 },
                    effects = AudioEffectsConfig.fromJsonObject(obj.optJSONObject("effects"))
                )
            } catch (_: Exception) {
                MusicBlueprint()
            }
        }
    }
}

data class CatalogStarterTrack(
    val id: String,
    val title: String,
    val artistName: String,
    val genre: String,
    val mood: String,
    val coverStyle: String,
    val likesCount: Int,
    val playsCount: Int,
    val lyrics: String,
    val blueprint: MusicBlueprint
)

object CatalogPresets {
    val popularTracks: List<CatalogStarterTrack> = listOf(
        CatalogStarterTrack(
            id = "catalog_nuit_cristal",
            title = "Nuit de Cristal",
            artistName = "Léo Vane • IA Studio",
            genre = "Synthwave",
            mood = "Électrique",
            coverStyle = "cyber",
            likesCount = 1420,
            playsCount = 18450,
            lyrics = "Sous les néons bleus du périphérique,\nLe moteur pulse au rythme synthétique,\nMinuit s'allume dans nos écouteurs,\nL'avenir vibre en quatre-quatre majeur.",
            blueprint = MusicBlueprint(
                bpm = 124,
                bars = 8,
                musicalKey = "Am",
                synthPreset = SynthPreset.NEON_SYNTH,
                chordRoots = listOf(57, 53, 48, 55),
                melodyNotes = listOf(69, 72, 76, 0, 79, 76, 72, 0, 74, 72, 69, 67, 69, 0, 72, 76),
                bassNotes = listOf(45, 45, 0, 45, 41, 41, 0, 41, 36, 36, 0, 36, 43, 43, 45, 43),
                kickSteps = listOf(1, 0, 0, 0, 1, 0, 0, 0, 1, 0, 0, 0, 1, 0, 0, 0),
                snareSteps = listOf(0, 0, 0, 0, 1, 0, 0, 0, 0, 0, 0, 0, 1, 0, 0, 1),
                hihatSteps = listOf(0, 1, 1, 1, 0, 1, 1, 1, 0, 1, 1, 1, 0, 1, 1, 1),
                effects = AudioEffectsConfig(reverbMix = 0.42f, echoMix = 0.32f, brightness = 0.88f)
            )
        ),
        CatalogStarterTrack(
            id = "catalog_montmartre_lofi",
            title = "Pluie sur Montmartre",
            artistName = "Camille & Nova",
            genre = "Lo-Fi",
            mood = "Mélancolique",
            coverStyle = "lofi",
            likesCount = 980,
            playsCount = 12300,
            lyrics = "Gouttes d'or sur les pavés mouillés,\nUn vieux vinyle tourne sans s'arrêter,\nCafé brûlant face aux toits de Paris,\nLe temps suspend son vol dans la nuit.",
            blueprint = MusicBlueprint(
                bpm = 84,
                bars = 6,
                musicalKey = "Dm7",
                synthPreset = SynthPreset.WARM_LOFI,
                chordRoots = listOf(50, 55, 48, 53),
                melodyNotes = listOf(65, 0, 69, 72, 0, 69, 67, 0, 65, 64, 62, 0, 64, 0, 67, 65),
                bassNotes = listOf(38, 0, 0, 38, 43, 0, 0, 43, 36, 0, 0, 36, 41, 0, 40, 0),
                kickSteps = listOf(1, 0, 0, 1, 0, 0, 1, 0, 1, 0, 0, 0, 0, 1, 0, 0),
                snareSteps = listOf(0, 0, 0, 0, 1, 0, 0, 0, 0, 0, 0, 0, 1, 0, 0, 0),
                hihatSteps = listOf(1, 1, 1, 1, 1, 1, 1, 1, 1, 1, 1, 1, 1, 1, 1, 1),
                effects = AudioEffectsConfig(reverbMix = 0.50f, echoMix = 0.22f, brightness = 0.55f, swing = 0.18f)
            )
        ),
        CatalogStarterTrack(
            id = "catalog_soleil_abidjan",
            title = "Soleil d'Abidjan",
            artistName = "Kofi Pulse",
            genre = "Afro-Pop",
            mood = "Solaire",
            coverStyle = "aurora",
            likesCount = 2150,
            playsCount = 26900,
            lyrics = "Dans la chaleur dorée du soir qui tombe,\nLa basse danse et le tambour résonne,\nChaque sourire éclaire la piste entière,\nSous les étoiles on oublie la frontière.",
            blueprint = MusicBlueprint(
                bpm = 108,
                bars = 8,
                musicalKey = "Cm",
                synthPreset = SynthPreset.AFRO_PLUCK,
                chordRoots = listOf(48, 56, 51, 55),
                melodyNotes = listOf(72, 0, 75, 72, 70, 0, 67, 70, 72, 75, 0, 79, 75, 0, 74, 72),
                bassNotes = listOf(36, 0, 0, 36, 44, 0, 44, 0, 39, 0, 0, 39, 43, 0, 41, 43),
                kickSteps = listOf(1, 0, 0, 1, 0, 0, 1, 0, 1, 0, 0, 1, 0, 0, 1, 0),
                snareSteps = listOf(0, 0, 1, 0, 0, 0, 0, 1, 0, 0, 1, 0, 0, 1, 0, 0),
                hihatSteps = listOf(1, 0, 1, 1, 1, 0, 1, 1, 1, 0, 1, 1, 1, 0, 1, 1),
                effects = AudioEffectsConfig(reverbMix = 0.30f, echoMix = 0.28f, brightness = 0.85f, bassBoost = 0.5f, swing = 0.12f)
            )
        ),
        CatalogStarterTrack(
            id = "catalog_horizon_boreal",
            title = "Horizon Boréal",
            artistName = "Aurore IA",
            genre = "Ambient",
            mood = "Planant",
            coverStyle = "aurora",
            likesCount = 870,
            playsCount = 9400,
            lyrics = "Ondes d'émeraude au-dessus des glaciers,\nSilence pur traversé de clarté,\nRespire l'écho d'un monde sans pesanteur.",
            blueprint = MusicBlueprint(
                bpm = 92,
                bars = 8,
                musicalKey = "Em",
                synthPreset = SynthPreset.AURORA_PAD,
                chordRoots = listOf(52, 48, 55, 50),
                melodyNotes = listOf(76, 0, 0, 79, 74, 0, 0, 71, 72, 0, 74, 0, 76, 0, 79, 0),
                bassNotes = listOf(40, 0, 0, 0, 36, 0, 0, 0, 43, 0, 0, 0, 38, 0, 0, 0),
                kickSteps = listOf(1, 0, 0, 0, 0, 0, 0, 0, 1, 0, 0, 0, 0, 0, 1, 0),
                snareSteps = listOf(0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 1, 0, 0, 0),
                hihatSteps = listOf(1, 0, 0, 1, 0, 0, 1, 0, 1, 0, 0, 1, 0, 0, 1, 0),
                effects = AudioEffectsConfig(reverbMix = 0.65f, echoMix = 0.45f, brightness = 0.72f, drumsVolume = 0.65f)
            )
        ),
        CatalogStarterTrack(
            id = "catalog_neon_hyperdrive",
            title = "Néon Hyperdrive",
            artistName = "DJ Solaris",
            genre = "Électro",
            mood = "Club",
            coverStyle = "cyber",
            likesCount = 1790,
            playsCount = 21300,
            lyrics = "Vitesse lumière dans la cabine,\nChaque fréquence monte en adrénaline,\nDrop imminent sur la foule en fusion !",
            blueprint = MusicBlueprint(
                bpm = 128,
                bars = 8,
                musicalKey = "Fm",
                synthPreset = SynthPreset.DEEP_BASS,
                chordRoots = listOf(53, 49, 56, 51),
                melodyNotes = listOf(65, 68, 72, 77, 75, 72, 68, 72, 65, 68, 72, 80, 79, 75, 72, 68),
                bassNotes = listOf(41, 0, 41, 41, 37, 0, 37, 37, 44, 0, 44, 44, 39, 0, 39, 41),
                kickSteps = listOf(1, 0, 0, 0, 1, 0, 0, 0, 1, 0, 0, 0, 1, 0, 0, 0),
                snareSteps = listOf(0, 0, 0, 0, 1, 0, 0, 0, 0, 0, 0, 0, 1, 0, 1, 0),
                hihatSteps = listOf(0, 0, 1, 0, 0, 0, 1, 0, 0, 0, 1, 0, 0, 1, 1, 1),
                effects = AudioEffectsConfig(reverbMix = 0.30f, echoMix = 0.25f, brightness = 0.95f, bassBoost = 0.65f)
            )
        )
    )
}
