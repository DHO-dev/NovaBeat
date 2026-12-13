package com.example.data.remote

import android.util.Log
import com.example.audio.AudioEffectsConfig
import com.example.audio.MusicBlueprint
import com.example.audio.SynthPreset
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.util.concurrent.TimeUnit

data class GeneratedTrackProposal(
    val title: String,
    val genre: String,
    val mood: String,
    val coverStyle: String,
    val lyrics: String,
    val blueprint: MusicBlueprint
)

private class PersonalApiKeyException(
    val httpCode: Int,
    override val message: String
) : Exception(message)

class AiMusicGeneratorRepository {

    companion object {
        private const val TAG = "AiMusicRepo"
        private const val PRIMARY_MODEL = "gemini-4-hydrogen"
        private const val FALLBACK_MODEL = "gemini-3.5-flash-lite"
        private const val PRIMARY_TIMEOUT_MS = 25_000L
        private const val FALLBACK_TIMEOUT_MS = 35_000L
        private const val SYSTEM_PROMPT_TEXT =
            "Tu es un compositeur et producteur de musique électronique professionnel sur NovaBeat. " +
                "Tu génères des compositions musicales cohérentes harmoniquement (accords, basse et mélodie " +
                "dans la même gamme musicale, groove rythmique musical sur 16 pas) et des paroles inspirantes en français. " +
                "Utilise 0 pour les silences dans melodyNotes et bassNotes, et uniquement 0 ou 1 pour les pas de batterie."
        private val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()
        private val TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:429|503|504)\\b")
        private val NON_TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:400|401|403)\\b")
        private val TRANSIENT_PHRASES = listOf(
            "unavailable", "overloaded", "high demand",
            "resource exhausted", "resource_exhausted",
            "quota", "rate limit", "too many requests", "deadline exceeded"
        )
    }

    private val httpClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(35, TimeUnit.SECONDS)
            .writeTimeout(15, TimeUnit.SECONDS)
            .build()
    }

    private val musicSchema = Schema.obj(
        properties = mapOf(
            "title" to Schema.string(description = "Creative French or international song title, max 60 chars"),
            "genre" to Schema.string(description = "Musical genre such as Synthwave, Lo-Fi, Afro-Pop, Electro, Drill, Ambient"),
            "mood" to Schema.string(description = "Short 1-2 word mood label in French"),
            "coverStyle" to Schema.enumeration(
                values = listOf("cyber", "lofi", "aurora"),
                description = "Visual album artwork preset"
            ),
            "synthPreset" to Schema.enumeration(
                values = listOf("NEON_SYNTH", "WARM_LOFI", "DEEP_BASS", "AURORA_PAD", "AFRO_PLUCK"),
                description = "Synthesizer timbre preset"
            ),
            "bpm" to Schema.integer(description = "Tempo in BPM between 70 and 160"),
            "musicalKey" to Schema.string(description = "Musical key such as Am, Cm, Dm7, Em, Fm, G"),
            "lyrics" to Schema.string(description = "4 to 8 poetic lines of song lyrics in French matching the user prompt"),
            "chordRoots" to Schema.array(
                items = Schema.integer(),
                description = "Exactly 4 MIDI root note numbers between 45 and 62"
            ),
            "melodyNotes" to Schema.array(
                items = Schema.integer(),
                description = "Exactly 16 integers for 16th-note melody steps; 0 for rest or MIDI note 60..84 in key"
            ),
            "bassNotes" to Schema.array(
                items = Schema.integer(),
                description = "Exactly 16 integers for 16th-note bass steps; 0 for rest or MIDI note 33..52"
            ),
            "kickSteps" to Schema.array(
                items = Schema.integer(),
                description = "Exactly 16 binary values (0 or 1) for kick drum pattern"
            ),
            "snareSteps" to Schema.array(
                items = Schema.integer(),
                description = "Exactly 16 binary values (0 or 1) for snare drum pattern"
            ),
            "hihatSteps" to Schema.array(
                items = Schema.integer(),
                description = "Exactly 16 binary values (0 or 1) for hi-hat pattern"
            )
        )
    )

    private val sharedSystemInstruction = content {
        text(SYSTEM_PROMPT_TEXT)
    }

    private fun buildConfig(level: ThinkingLevel) = generationConfig {
        responseMimeType = "application/json"
        responseSchema = musicSchema
        maxOutputTokens = 4096
        thinkingConfig = thinkingConfig {
            thinkingLevel = level
        }
    }

    private val primaryModel: GenerativeModel by lazy {
        Firebase.ai.generativeModel(
            modelName = PRIMARY_MODEL,
            generationConfig = buildConfig(ThinkingLevel.LOW),
            systemInstruction = sharedSystemInstruction
        )
    }

    private val fallbackModel: GenerativeModel by lazy {
        Firebase.ai.generativeModel(
            modelName = FALLBACK_MODEL,
            generationConfig = buildConfig(ThinkingLevel.MINIMAL),
            systemInstruction = sharedSystemInstruction
        )
    }

    private fun isTransientAiFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) return true
        if (e is ServerException) {
            val msg = e.message.orEmpty().lowercase()
            if ("app check" in msg || NON_TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(msg)) return false
            return TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(msg) ||
                TRANSIENT_PHRASES.any { it in msg }
        }
        return false
    }

    private suspend fun <T> runWithFallback(block: suspend (GenerativeModel) -> T): T {
        try {
            return withTimeout(PRIMARY_TIMEOUT_MS) { block(primaryModel) }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary AI model timed out; failing over to $FALLBACK_MODEL", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientAiFailure(e)) throw e
            Log.w(TAG, "Primary AI model hit transient error; failing over", e)
        }
        return withTimeout(FALLBACK_TIMEOUT_MS) { block(fallbackModel) }
    }

    suspend fun composeTrack(
        prompt: String,
        preferredGenre: String,
        targetBpm: Int,
        bars: Int,
        customApiKey: String? = null,
        onStreamProgress: (Int) -> Unit = {}
    ): GeneratedTrackProposal {
        val fullPrompt = buildString {
            appendLine("Compose une piste musicale originale selon cette demande :")
            appendLine("Description : ${prompt.ifBlank { "Ambiance moderne futuriste et dansante" }}")
            appendLine("Genre souhaité : $preferredGenre")
            appendLine("Tempo cible : environ $targetBpm BPM")
            appendLine("Respecte strictement 4 notes dans chordRoots et 16 entiers dans melodyNotes, bassNotes, kickSteps, snareSteps et hihatSteps.")
        }

        val cleanKey = customApiKey?.trim().orEmpty()
        val jsonText = if (cleanKey.isNotEmpty()) {
            composeWithPersonalApiKey(fullPrompt, cleanKey, onStreamProgress)
        } else {
            runWithFallback { model ->
                val buffer = StringBuilder()
                var charCount = 0
                model.generateContentStream(fullPrompt).collect { chunk ->
                    val delta = chunk.text
                    if (!delta.isNullOrEmpty()) {
                        buffer.append(delta)
                        charCount += delta.length
                        onStreamProgress(charCount)
                    }
                }
                buffer.toString()
            }
        }

        require(jsonText.isNotBlank()) { "Le modèle IA a retourné une réponse vide." }
        return parseProposal(jsonText, preferredGenre, targetBpm, bars)
    }

    private suspend fun composeWithPersonalApiKey(
        fullPrompt: String,
        apiKey: String,
        onStreamProgress: (Int) -> Unit
    ): String {
        try {
            return withTimeout(PRIMARY_TIMEOUT_MS) {
                callGeminiRestApi(
                    modelName = PRIMARY_MODEL,
                    thinkingLevel = "LOW",
                    fullPrompt = fullPrompt,
                    apiKey = apiKey,
                    onProgress = onStreamProgress
                )
            }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Personal API primary model timed out; falling back to $FALLBACK_MODEL", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: PersonalApiKeyException) {
            val isTransient = e.httpCode in setOf(404, 429, 500, 503, 504)
            if (!isTransient) throw e
            Log.w(TAG, "Personal API primary model returned HTTP ${e.httpCode}; falling back", e)
        }
        return withTimeout(FALLBACK_TIMEOUT_MS) {
            callGeminiRestApi(
                modelName = FALLBACK_MODEL,
                thinkingLevel = "MINIMAL",
                fullPrompt = fullPrompt,
                apiKey = apiKey,
                onProgress = onStreamProgress
            )
        }
    }

    private suspend fun callGeminiRestApi(
        modelName: String,
        thinkingLevel: String,
        fullPrompt: String,
        apiKey: String,
        onProgress: (Int) -> Unit
    ): String = withContext(Dispatchers.IO) {
        val payload = buildRestPayload(fullPrompt, thinkingLevel).toString()
        val request = Request.Builder()
            .url("https://generativelanguage.googleapis.com/v1beta/models/$modelName:generateContent")
            .addHeader("x-goog-api-key", apiKey)
            .addHeader("Content-Type", "application/json")
            .post(payload.toRequestBody(JSON_MEDIA_TYPE))
            .build()

        onProgress(15)
        httpClient.newCall(request).execute().use { response ->
            val rawBody = response.body?.string().orEmpty()
            if (!response.isSuccessful) {
                val apiError = extractRestErrorMessage(rawBody)
                val friendly = when (response.code) {
                    400, 401, 403 -> "Clé API Gemini invalide ou non autorisée (${response.code}) : $apiError"
                    429 -> "Quota de votre clé API Gemini dépassé (429) : $apiError"
                    else -> "Erreur API Gemini (${response.code}) : $apiError"
                }
                throw PersonalApiKeyException(response.code, friendly)
            }
            val text = extractRestCandidateText(rawBody)
            if (text.isBlank()) {
                throw IOException("L'API Gemini a renvoyé une réponse vide.")
            }
            onProgress(text.length)
            text
        }
    }

    private fun extractRestErrorMessage(rawBody: String): String {
        return try {
            JSONObject(rawBody).optJSONObject("error")?.optString("message")
                ?.takeIf { it.isNotBlank() } ?: "Vérifiez votre clé API."
        } catch (_: Exception) {
            "Vérifiez votre clé API."
        }
    }

    private fun extractRestCandidateText(rawBody: String): String {
        val root = JSONObject(rawBody)
        val candidates = root.optJSONArray("candidates") ?: return ""
        if (candidates.length() == 0) return ""
        val parts = candidates.getJSONObject(0)
            .optJSONObject("content")
            ?.optJSONArray("parts") ?: return ""
        val sb = StringBuilder()
        for (i in 0 until parts.length()) {
            val part = parts.getJSONObject(i)
            if (!part.optBoolean("thought", false)) {
                sb.append(part.optString("text", ""))
            }
        }
        return sb.toString()
    }

    private fun buildRestPayload(fullPrompt: String, thinkingLevel: String): JSONObject {
        fun stringProp(desc: String, enumValues: List<String>? = null) = JSONObject().apply {
            put("type", "STRING")
            put("description", desc)
            if (enumValues != null) {
                put("enum", JSONArray(enumValues))
            }
        }

        fun intProp(desc: String) = JSONObject().apply {
            put("type", "INTEGER")
            put("description", desc)
        }

        fun intArrayProp(desc: String) = JSONObject().apply {
            put("type", "ARRAY")
            put("description", desc)
            put("items", JSONObject().put("type", "INTEGER"))
        }

        val props = JSONObject().apply {
            put("title", stringProp("Creative French or international song title, max 60 chars"))
            put("genre", stringProp("Musical genre such as Synthwave, Lo-Fi, Afro-Pop, Electro, Drill, Ambient"))
            put("mood", stringProp("Short 1-2 word mood label in French"))
            put("coverStyle", stringProp("Visual album artwork preset", listOf("cyber", "lofi", "aurora")))
            put("synthPreset", stringProp("Synthesizer timbre preset", listOf("NEON_SYNTH", "WARM_LOFI", "DEEP_BASS", "AURORA_PAD", "AFRO_PLUCK")))
            put("bpm", intProp("Tempo in BPM between 70 and 160"))
            put("musicalKey", stringProp("Musical key such as Am, Cm, Dm7, Em, Fm, G"))
            put("lyrics", stringProp("4 to 8 poetic lines of song lyrics in French matching the user prompt"))
            put("chordRoots", intArrayProp("Exactly 4 MIDI root note numbers between 45 and 62"))
            put("melodyNotes", intArrayProp("Exactly 16 integers for 16th-note melody steps; 0 for rest or MIDI note 60..84 in key"))
            put("bassNotes", intArrayProp("Exactly 16 integers for 16th-note bass steps; 0 for rest or MIDI note 33..52"))
            put("kickSteps", intArrayProp("Exactly 16 binary values (0 or 1) for kick drum pattern"))
            put("snareSteps", intArrayProp("Exactly 16 binary values (0 or 1) for snare drum pattern"))
            put("hihatSteps", intArrayProp("Exactly 16 binary values (0 or 1) for hi-hat pattern"))
        }

        val required = JSONArray(
            listOf(
                "title", "genre", "mood", "coverStyle", "synthPreset",
                "bpm", "musicalKey", "lyrics", "chordRoots",
                "melodyNotes", "bassNotes", "kickSteps", "snareSteps", "hihatSteps"
            )
        )

        val schema = JSONObject().apply {
            put("type", "OBJECT")
            put("properties", props)
            put("required", required)
        }

        return JSONObject().apply {
            put(
                "systemInstruction",
                JSONObject().put("parts", JSONArray().put(JSONObject().put("text", SYSTEM_PROMPT_TEXT)))
            )
            put(
                "contents",
                JSONArray().put(
                    JSONObject()
                        .put("role", "user")
                        .put("parts", JSONArray().put(JSONObject().put("text", fullPrompt)))
                )
            )
            put(
                "generationConfig",
                JSONObject().apply {
                    put("responseMimeType", "application/json")
                    put("responseSchema", schema)
                    put("maxOutputTokens", 4096)
                    put("thinkingConfig", JSONObject().put("thinkingLevel", thinkingLevel))
                }
            )
        }
    }

    private fun JSONArray?.toSizedIntList(
        expectedSize: Int,
        fallback: List<Int>,
        minVal: Int,
        maxVal: Int,
        allowZero: Boolean = true
    ): List<Int> {
        if (this == null || length() == 0) return fallback
        return List(expectedSize) { i ->
            val raw = if (i < length()) optInt(i, fallback[i % fallback.size]) else fallback[i % fallback.size]
            if (allowZero && raw == 0) 0 else raw.coerceIn(minVal, maxVal)
        }
    }

    private fun parseProposal(
        jsonString: String,
        preferredGenre: String,
        targetBpm: Int,
        bars: Int
    ): GeneratedTrackProposal {
        val obj = JSONObject(jsonString)
        val defaults = MusicBlueprint()
        val title = obj.optString("title", "Création NovaBeat").ifBlank { "Création NovaBeat" }.take(80)
        val genre = obj.optString("genre", preferredGenre).ifBlank { preferredGenre }.take(40)
        val mood = obj.optString("mood", "Moderne").ifBlank { "Moderne" }.take(40)
        val coverStyle = obj.optString("coverStyle", "cyber").let {
            if (it in listOf("cyber", "lofi", "aurora")) it else "cyber"
        }
        val synthPreset = SynthPreset.fromId(obj.optString("synthPreset"))
        val bpm = obj.optInt("bpm", targetBpm).coerceIn(60, 180)
        val musicalKey = obj.optString("musicalKey", "Am").ifBlank { "Am" }.take(20)
        val lyrics = obj.optString("lyrics", "").take(3000)

        val chordRoots = obj.optJSONArray("chordRoots").toSizedIntList(4, defaults.chordRoots, 40, 66, allowZero = false)
        val melodyNotes = obj.optJSONArray("melodyNotes").toSizedIntList(16, defaults.melodyNotes, 55, 88, allowZero = true)
        val bassNotes = obj.optJSONArray("bassNotes").toSizedIntList(16, defaults.bassNotes, 31, 55, allowZero = true)
        val kickSteps = obj.optJSONArray("kickSteps").toSizedIntList(16, defaults.kickSteps, 0, 1).map { if (it > 0) 1 else 0 }
        val snareSteps = obj.optJSONArray("snareSteps").toSizedIntList(16, defaults.snareSteps, 0, 1).map { if (it > 0) 1 else 0 }
        val hihatSteps = obj.optJSONArray("hihatSteps").toSizedIntList(16, defaults.hihatSteps, 0, 1).map { if (it > 0) 1 else 0 }

        val blueprint = MusicBlueprint(
            bpm = bpm,
            bars = bars.coerceIn(4, 12),
            musicalKey = musicalKey,
            synthPreset = synthPreset,
            chordRoots = chordRoots,
            melodyNotes = melodyNotes,
            bassNotes = bassNotes,
            kickSteps = kickSteps,
            snareSteps = snareSteps,
            hihatSteps = hihatSteps,
            effects = AudioEffectsConfig(
                reverbMix = if (synthPreset == SynthPreset.AURORA_PAD || synthPreset == SynthPreset.WARM_LOFI) 0.48f else 0.32f,
                echoMix = 0.28f,
                brightness = if (synthPreset == SynthPreset.WARM_LOFI) 0.62f else 0.86f
            )
        )

        return GeneratedTrackProposal(
            title = title,
            genre = genre,
            mood = mood,
            coverStyle = coverStyle,
            lyrics = lyrics,
            blueprint = blueprint
        )
    }
}
