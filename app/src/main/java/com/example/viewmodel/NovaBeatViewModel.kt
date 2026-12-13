package com.example.viewmodel

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.util.Log
import androidx.core.content.FileProvider
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.audio.AudioPlayerManager
import com.example.audio.CatalogPresets
import com.example.audio.MusicBlueprint
import com.example.audio.NovaSynthEngine
import com.example.audio.PlayerUiState
import com.example.core.NetworkMonitor
import com.example.data.local.CatalogTrackEntity
import com.example.data.local.LocalMusicRepository
import com.example.data.local.OfflineTrackEntity
import com.example.data.local.StudioPreferences
import com.example.data.local.ThemePreferencesRepository
import com.example.data.local.TrackCommentEntity
import com.example.data.remote.AiMusicGeneratorRepository
import com.example.ui.theme.StudioThemeId
import com.example.ui.theme.VisualizerStyle
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID

sealed interface AiGenUiState {
    data object Idle : AiGenUiState
    data class Generating(val stageLabel: String, val streamedChars: Int = 0) : AiGenUiState
    data class Ready(val track: OfflineTrackEntity) : AiGenUiState
    data class Error(val message: String) : AiGenUiState
}

data class EditorDraftState(
    val trackId: String = "edit_${UUID.randomUUID().toString().replace("-", "").take(12)}",
    val title: String = "Nouveau Beat Studio",
    val artistName: String = "Créateur NovaBeat",
    val genre: String = "Électro",
    val mood: String = "Moderne",
    val coverStyle: String = "cyber",
    val lyrics: String = "",
    val prompt: String = "",
    val blueprint: MusicBlueprint = MusicBlueprint(),
    val isRendering: Boolean = false,
    val lastRenderedPeaks: List<Float> = emptyList(),
    val lastStatusMessage: String? = null
)

class NovaBeatViewModel(
    private val appContext: Context,
    private val localRepo: LocalMusicRepository,
    private val themePrefs: ThemePreferencesRepository,
    private val aiRepo: AiMusicGeneratorRepository,
    private val networkMonitor: NetworkMonitor
) : ViewModel() {

    companion object {
        private const val TAG = "NovaBeatVM"
        private const val STOP_TIMEOUT_MS = 5000L
    }

    val playerManager = AudioPlayerManager(viewModelScope)
    val playerState: StateFlow<PlayerUiState> = playerManager.state

    val preferences: StateFlow<StudioPreferences> = themePrefs.preferencesFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), StudioPreferences())

    val isOnline: StateFlow<Boolean> = networkMonitor.isOnlineFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), networkMonitor.isCurrentlyOnline())

    val localTracks: StateFlow<List<OfflineTrackEntity>> = localRepo.allLocalTracks
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), emptyList())

    val catalogTracks: StateFlow<List<CatalogTrackEntity>> = localRepo.catalogTracks
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), emptyList())

    private val _aiState = MutableStateFlow<AiGenUiState>(AiGenUiState.Idle)
    val aiState: StateFlow<AiGenUiState> = _aiState.asStateFlow()

    private val _editorState = MutableStateFlow(EditorDraftState())
    val editorState: StateFlow<EditorDraftState> = _editorState.asStateFlow()

    private val _activeComments = MutableStateFlow<List<TrackCommentEntity>>(emptyList())
    val activeComments: StateFlow<List<TrackCommentEntity>> = _activeComments.asStateFlow()

    private val _commentsTrackId = MutableStateFlow<String?>(null)
    val commentsTrackId: StateFlow<String?> = _commentsTrackId.asStateFlow()

    private val _toastMessage = MutableStateFlow<String?>(null)
    val toastMessage: StateFlow<String?> = _toastMessage.asStateFlow()

    private var commentsJob: Job? = null

    init {
        viewModelScope.launch {
            localRepo.ensurePopularCatalogSeeded()
            seedStarterOfflineIfEmpty()
        }
    }

    private suspend fun seedStarterOfflineIfEmpty() {
        val starter = CatalogPresets.popularTracks.firstOrNull() ?: return
        if (localRepo.getLocalTrack(starter.id) == null) {
            try {
                val rendered = NovaSynthEngine.renderBlueprintToWav(
                    context = appContext,
                    trackId = starter.id,
                    blueprint = starter.blueprint
                )
                val entity = OfflineTrackEntity(
                    id = starter.id,
                    title = starter.title,
                    artistName = starter.artistName,
                    genre = starter.genre,
                    mood = starter.mood,
                    coverStyle = starter.coverStyle,
                    bpm = starter.blueprint.bpm,
                    musicalKey = starter.blueprint.musicalKey,
                    durationSeconds = (rendered.durationMs / 1000L).toInt().coerceAtLeast(4),
                    lyrics = starter.lyrics,
                    prompt = "Catalogue Populaire NovaBeat",
                    compositionJson = starter.blueprint.toJson(),
                    wavFilePath = rendered.wavFile.absolutePath,
                    waveformCsv = rendered.waveformPeaks.joinToString(","),
                    isOfflineSaved = true,
                    isAiCreated = false,
                    isFavorite = true
                )
                localRepo.saveLocalTrack(entity)
            } catch (e: Exception) {
                Log.w(TAG, "Starter offline cache failed", e)
            }
        }
    }

    fun clearToast() {
        _toastMessage.value = null
    }

    fun showToast(msg: String) {
        _toastMessage.value = msg
    }

    fun generateAiTrack(prompt: String, genre: String, bpm: Int, bars: Int) {
        if (!isOnline.value || preferences.value.offlineOnlyMode) {
            _aiState.value = AiGenUiState.Error(
                "Mode hors-ligne actif. Désactivez le mode hors-ligne ou reconnectez-vous pour composer avec l'IA."
            )
            return
        }

        val prefs = preferences.value
        val currentArtist = prefs.artistName
        val customApiKey = if (prefs.useCustomApiKey && prefs.customGeminiApiKey.isNotBlank()) {
            prefs.customGeminiApiKey
        } else {
            null
        }
        viewModelScope.launch {
            _aiState.value = AiGenUiState.Generating(
                if (customApiKey != null) "Composition avec votre clé Gemini..." else "Composition Gemini en cours...",
                0
            )
            try {
                val proposal = aiRepo.composeTrack(
                    prompt = prompt,
                    preferredGenre = genre,
                    targetBpm = bpm,
                    bars = bars,
                    customApiKey = customApiKey,
                    onStreamProgress = { chars ->
                        _aiState.value = AiGenUiState.Generating(
                            stageLabel = "Génération harmonique & paroles...",
                            streamedChars = chars
                        )
                    }
                )

                _aiState.value = AiGenUiState.Generating("Synthèse audio studio HD (WAV)...", 100)
                val newId = "ai_${UUID.randomUUID().toString().replace("-", "").take(14)}"
                val rendered = NovaSynthEngine.renderBlueprintToWav(
                    context = appContext,
                    trackId = newId,
                    blueprint = proposal.blueprint
                )

                val durationSec = (rendered.durationMs / 1000L).toInt().coerceAtLeast(4)
                val entity = OfflineTrackEntity(
                    id = newId,
                    title = proposal.title,
                    artistName = currentArtist,
                    genre = proposal.genre,
                    mood = proposal.mood,
                    coverStyle = proposal.coverStyle,
                    bpm = proposal.blueprint.bpm,
                    musicalKey = proposal.blueprint.musicalKey,
                    durationSeconds = durationSec,
                    lyrics = proposal.lyrics,
                    prompt = prompt.ifBlank { "$genre $bpm BPM" },
                    compositionJson = proposal.blueprint.toJson(),
                    wavFilePath = rendered.wavFile.absolutePath,
                    waveformCsv = rendered.waveformPeaks.joinToString(","),
                    isOfflineSaved = true,
                    isAiCreated = true,
                    isFavorite = false
                )
                localRepo.saveLocalTrack(entity)

                _aiState.value = AiGenUiState.Ready(entity)
                playOfflineTrack(entity)
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "AI composition timed out", e)
                _aiState.value = AiGenUiState.Error("La composition IA a expiré. Veuillez réessayer.")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "AI composition failed", e)
                _aiState.value = AiGenUiState.Error(
                    e.localizedMessage ?: "Échec de la génération IA."
                )
            }
        }
    }

    fun playOfflineTrack(track: OfflineTrackEntity) {
        viewModelScope.launch {
            var file = File(track.wavFilePath)
            var peaks = parseWaveform(track.waveformCsv)
            if (!file.exists()) {
                val bp = MusicBlueprint.fromJson(track.compositionJson)
                val rendered = NovaSynthEngine.renderBlueprintToWav(appContext, track.id, bp)
                file = rendered.wavFile
                peaks = rendered.waveformPeaks
                localRepo.saveLocalTrack(
                    track.copy(
                        wavFilePath = file.absolutePath,
                        waveformCsv = peaks.joinToString(",")
                    )
                )
            }
            playerManager.playFile(
                trackId = track.id,
                title = track.title,
                artistName = track.artistName,
                genre = track.genre,
                coverStyle = track.coverStyle,
                bpm = track.bpm,
                lyrics = track.lyrics,
                waveformPeaks = peaks,
                wavFile = file
            )
        }
    }

    fun playCatalogTrack(track: CatalogTrackEntity) {
        viewModelScope.launch {
            val cached = localRepo.getLocalTrack(track.id)
            if (cached != null && File(cached.wavFilePath).exists()) {
                playOfflineTrack(cached)
            } else {
                val bp = MusicBlueprint.fromJson(track.compositionJson)
                val rendered = NovaSynthEngine.renderBlueprintToWav(
                    context = appContext,
                    trackId = track.id,
                    blueprint = bp,
                    outputDirName = "offline_tracks"
                )
                val entity = OfflineTrackEntity(
                    id = track.id,
                    title = track.title,
                    artistName = track.artistName,
                    genre = track.genre,
                    mood = track.mood,
                    coverStyle = track.coverStyle,
                    bpm = bp.bpm,
                    musicalKey = bp.musicalKey,
                    durationSeconds = (rendered.durationMs / 1000L).toInt().coerceAtLeast(4),
                    lyrics = track.lyrics,
                    prompt = "Catalogue NovaBeat",
                    compositionJson = track.compositionJson,
                    wavFilePath = rendered.wavFile.absolutePath,
                    waveformCsv = rendered.waveformPeaks.joinToString(","),
                    isOfflineSaved = cached?.isOfflineSaved ?: false,
                    isAiCreated = false,
                    isFavorite = cached?.isFavorite ?: false,
                    publishedCatalogId = track.id
                )
                localRepo.saveLocalTrack(entity)
                playOfflineTrack(entity)
            }
            localRepo.incrementPlayCount(track.id)
        }
    }

    fun downloadTrackOffline(track: CatalogTrackEntity) {
        viewModelScope.launch {
            val existing = localRepo.getLocalTrack(track.id)
            if (existing != null && File(existing.wavFilePath).exists()) {
                localRepo.setOfflineSaved(track.id, true)
                showToast("« ${track.title} » disponible hors-ligne !")
            } else {
                val bp = MusicBlueprint.fromJson(track.compositionJson)
                val rendered = NovaSynthEngine.renderBlueprintToWav(appContext, track.id, bp)
                val entity = OfflineTrackEntity(
                    id = track.id,
                    title = track.title,
                    artistName = track.artistName,
                    genre = track.genre,
                    mood = track.mood,
                    coverStyle = track.coverStyle,
                    bpm = bp.bpm,
                    musicalKey = bp.musicalKey,
                    durationSeconds = (rendered.durationMs / 1000L).toInt().coerceAtLeast(4),
                    lyrics = track.lyrics,
                    prompt = "Téléchargé du catalogue",
                    compositionJson = track.compositionJson,
                    wavFilePath = rendered.wavFile.absolutePath,
                    waveformCsv = rendered.waveformPeaks.joinToString(","),
                    isOfflineSaved = true,
                    isAiCreated = false,
                    isFavorite = false,
                    publishedCatalogId = track.id
                )
                localRepo.saveLocalTrack(entity)
                showToast("« ${track.title} » téléchargée pour l'écoute hors-ligne !")
            }
        }
    }

    fun toggleOfflineSaved(track: OfflineTrackEntity) {
        viewModelScope.launch {
            val next = !track.isOfflineSaved
            localRepo.setOfflineSaved(track.id, next)
            showToast(if (next) "Ajouté au mode hors-ligne" else "Retiré du cache hors-ligne")
        }
    }

    fun deleteOfflineTrack(track: OfflineTrackEntity) {
        viewModelScope.launch {
            if (playerState.value.trackId == track.id) {
                playerManager.stop()
            }
            try {
                File(track.wavFilePath).delete()
            } catch (_: Exception) {
            }
            localRepo.deleteLocalTrack(track.id)
            showToast("Piste supprimée")
        }
    }

    // --- Social & Catalog Actions ---

    fun toggleLikeCatalogTrack(track: CatalogTrackEntity) {
        viewModelScope.launch {
            localRepo.toggleCatalogLike(track)
        }
    }

    fun openComments(trackId: String) {
        _commentsTrackId.value = trackId
        commentsJob?.cancel()
        commentsJob = viewModelScope.launch {
            localRepo.observeComments(trackId).collect { list ->
                _activeComments.value = list
            }
        }
    }

    fun closeComments() {
        commentsJob?.cancel()
        _commentsTrackId.value = null
        _activeComments.value = emptyList()
    }

    fun submitComment(trackId: String, text: String) {
        viewModelScope.launch {
            localRepo.addComment(trackId, preferences.value.artistName, text)
        }
    }

    fun publishOfflineTrackToCatalog(track: OfflineTrackEntity) {
        viewModelScope.launch {
            localRepo.publishTrackToCatalog(track, preferences.value.artistName)
            showToast("« ${track.title} » publiée dans le catalogue social !")
        }
    }

    fun shareTrackViaAndroidSheet(
        context: Context,
        trackId: String,
        title: String,
        artistName: String,
        genre: String,
        bpm: Int,
        blueprint: MusicBlueprint
    ) {
        viewModelScope.launch {
            try {
                val shareDir = File(context.cacheDir, "shared_audio").apply { if (!exists()) mkdirs() }
                val safeTitle = title.replace(Regex("[^a-zA-Z0-9_\\-]"), "_").ifBlank { "novabeat_track" }
                val destWav = File(shareDir, "${safeTitle}.wav")

                val existing = localRepo.getLocalTrack(trackId)
                val sourceWav = if (existing != null && File(existing.wavFilePath).exists()) {
                    File(existing.wavFilePath)
                } else {
                    NovaSynthEngine.renderBlueprintToWav(context, trackId, blueprint).wavFile
                }

                withContext(Dispatchers.IO) {
                    sourceWav.copyTo(destWav, overwrite = true)
                }

                val contentUri: Uri = FileProvider.getUriForFile(
                    context,
                    "${context.packageName}.fileprovider",
                    destWav
                )

                val shareIntent = Intent(Intent.ACTION_SEND).apply {
                    type = "audio/wav"
                    putExtra(Intent.EXTRA_STREAM, contentUri)
                    putExtra(
                        Intent.EXTRA_TEXT,
                        "Écoute « $title » ($genre • $bpm BPM) créée sur NovaBeat par $artistName !"
                    )
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
                context.startActivity(Intent.createChooser(shareIntent, "Partager la piste audio"))
            } catch (e: Exception) {
                Log.e(TAG, "Failed to share WAV", e)
                showToast("Impossible de partager le fichier audio")
            }
        }
    }

    // --- Integrated Audio Editor ---

    fun loadOfflineTrackIntoEditor(track: OfflineTrackEntity) {
        val bp = MusicBlueprint.fromJson(track.compositionJson)
        _editorState.value = EditorDraftState(
            trackId = track.id,
            title = track.title,
            artistName = track.artistName,
            genre = track.genre,
            mood = track.mood,
            coverStyle = track.coverStyle,
            lyrics = track.lyrics,
            prompt = track.prompt,
            blueprint = bp,
            lastRenderedPeaks = parseWaveform(track.waveformCsv)
        )
    }

    fun loadCatalogTrackIntoEditor(track: CatalogTrackEntity) {
        val newRemixId = "remix_${UUID.randomUUID().toString().replace("-", "").take(12)}"
        _editorState.value = EditorDraftState(
            trackId = newRemixId,
            title = "${track.title} (Remix)",
            artistName = preferences.value.artistName,
            genre = track.genre,
            mood = track.mood,
            coverStyle = track.coverStyle,
            lyrics = track.lyrics,
            prompt = "Remix de ${track.artistName}",
            blueprint = MusicBlueprint.fromJson(track.compositionJson),
            lastStatusMessage = "Piste chargée pour remix dans l'éditeur"
        )
    }

    fun updateEditorDraft(transform: (EditorDraftState) -> EditorDraftState) {
        _editorState.value = transform(_editorState.value)
    }

    fun toggleSequencerStep(lane: Int, stepIdx: Int) {
        val current = _editorState.value
        val bp = current.blueprint
        val nextBp = when (lane) {
            0 -> {
                val scale = listOf(69, 72, 74, 76, 79, 81)
                val updated = bp.melodyNotes.toMutableList()
                val cur = updated[stepIdx]
                updated[stepIdx] = if (cur == 0) scale[stepIdx % scale.size] else 0
                bp.copy(melodyNotes = updated)
            }
            1 -> {
                val bassScale = listOf(36, 38, 40, 41, 43, 45)
                val updated = bp.bassNotes.toMutableList()
                updated[stepIdx] = if (updated[stepIdx] == 0) bassScale[(stepIdx / 4) % bassScale.size] else 0
                bp.copy(bassNotes = updated)
            }
            2 -> {
                val updated = bp.kickSteps.toMutableList()
                updated[stepIdx] = if (updated[stepIdx] == 0) 1 else 0
                bp.copy(kickSteps = updated)
            }
            else -> {
                val updated = bp.snareSteps.toMutableList()
                updated[stepIdx] = if (updated[stepIdx] == 0) 1 else 0
                bp.copy(snareSteps = updated)
            }
        }
        _editorState.value = current.copy(blueprint = nextBp, lastStatusMessage = null)
    }

    fun toggleHiHatStep(stepIdx: Int) {
        val current = _editorState.value
        val updated = current.blueprint.hihatSteps.toMutableList()
        updated[stepIdx] = if (updated[stepIdx] == 0) 1 else 0
        _editorState.value = current.copy(
            blueprint = current.blueprint.copy(hihatSteps = updated),
            lastStatusMessage = null
        )
    }

    fun previewEditorMix() {
        val draft = _editorState.value
        viewModelScope.launch {
            _editorState.value = draft.copy(isRendering = true, lastStatusMessage = "Rendu audio en cours...")
            val rendered = NovaSynthEngine.renderBlueprintToWav(
                context = appContext,
                trackId = "${draft.trackId}_preview",
                blueprint = draft.blueprint
            )
            _editorState.value = _editorState.value.copy(
                isRendering = false,
                lastRenderedPeaks = rendered.waveformPeaks,
                lastStatusMessage = "Aperçu prêt (${rendered.durationMs / 1000}s)"
            )
            playerManager.playFile(
                trackId = "${draft.trackId}_preview",
                title = "${draft.title} (Aperçu)",
                artistName = draft.artistName,
                genre = draft.genre,
                coverStyle = draft.coverStyle,
                bpm = draft.blueprint.bpm,
                lyrics = draft.lyrics,
                waveformPeaks = rendered.waveformPeaks,
                wavFile = rendered.wavFile
            )
        }
    }

    fun saveEditorTrack(publishToSocial: Boolean = false) {
        val draft = _editorState.value
        val artist = preferences.value.artistName
        viewModelScope.launch {
            _editorState.value = draft.copy(isRendering = true, lastStatusMessage = "Exportation studio WAV...")
            val rendered = NovaSynthEngine.renderBlueprintToWav(
                context = appContext,
                trackId = draft.trackId,
                blueprint = draft.blueprint
            )
            val durationSec = (rendered.durationMs / 1000L).toInt().coerceAtLeast(4)
            val entity = OfflineTrackEntity(
                id = draft.trackId,
                title = draft.title.ifBlank { "Beat Studio" },
                artistName = artist,
                genre = draft.genre,
                mood = draft.mood,
                coverStyle = draft.coverStyle,
                bpm = draft.blueprint.bpm,
                musicalKey = draft.blueprint.musicalKey,
                durationSeconds = durationSec,
                lyrics = draft.lyrics,
                prompt = draft.prompt.ifBlank { "Édité dans NovaBeat Studio" },
                compositionJson = draft.blueprint.toJson(),
                wavFilePath = rendered.wavFile.absolutePath,
                waveformCsv = rendered.waveformPeaks.joinToString(","),
                isOfflineSaved = true,
                isAiCreated = true,
                isFavorite = false
            )
            localRepo.saveLocalTrack(entity)

            if (publishToSocial) {
                localRepo.publishTrackToCatalog(entity, artist)
            }

            _editorState.value = _editorState.value.copy(
                isRendering = false,
                lastRenderedPeaks = rendered.waveformPeaks,
                lastStatusMessage = if (publishToSocial) "Enregistrée hors-ligne & publiée !" else "Enregistrée hors-ligne !"
            )
            showToast(_editorState.value.lastStatusMessage ?: "Sauvegardée")
            playOfflineTrack(entity)
        }
    }

    // --- Theme & Studio Preferences ---

    fun selectTheme(themeId: StudioThemeId) {
        viewModelScope.launch {
            themePrefs.setTheme(themeId)
        }
    }

    fun selectVisualizerStyle(style: VisualizerStyle) {
        viewModelScope.launch {
            themePrefs.setVisualizerStyle(style)
        }
    }

    fun setOfflineOnlyMode(enabled: Boolean) {
        viewModelScope.launch {
            themePrefs.setOfflineOnlyMode(enabled)
        }
    }

    fun setHapticBeat(enabled: Boolean) {
        viewModelScope.launch {
            themePrefs.setHapticBeat(enabled)
        }
    }

    fun setArtistName(name: String) {
        viewModelScope.launch {
            themePrefs.setArtistName(name)
            showToast("Nom d'artiste mis à jour")
        }
    }

    fun setCustomGeminiApiKey(apiKey: String) {
        viewModelScope.launch {
            val trimmed = apiKey.trim()
            themePrefs.setCustomGeminiApiKey(trimmed)
            showToast(
                if (trimmed.isNotEmpty()) {
                    "Clé API Gemini enregistrée et activée"
                } else {
                    "Clé API personnelle supprimée (mode intégré actif)"
                }
            )
        }
    }

    fun setUseCustomApiKey(enabled: Boolean) {
        viewModelScope.launch {
            themePrefs.setUseCustomApiKey(enabled)
            showToast(
                if (enabled) "Utilisation de votre clé API Gemini activée"
                else "Utilisation du moteur Gemini intégré"
            )
        }
    }

    private fun parseWaveform(csv: String): List<Float> {
        if (csv.isBlank()) return List(48) { 0.35f }
        return csv.split(",").mapNotNull { it.toFloatOrNull() }.ifEmpty { List(48) { 0.35f } }
    }
}
