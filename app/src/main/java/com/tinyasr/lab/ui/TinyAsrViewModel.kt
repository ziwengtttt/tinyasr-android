package com.tinyasr.lab.ui

import android.app.Application
import android.media.MediaPlayer
import android.net.Uri
import android.os.Build
import android.provider.DocumentsContract
import android.provider.MediaStore
import android.provider.OpenableColumns
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.tinyasr.lab.engine.AsrEvent
import com.tinyasr.lab.engine.AsrJsonParser
import com.tinyasr.lab.engine.AudioPipeline
import com.tinyasr.lab.engine.ContextBiasing
import com.tinyasr.lab.engine.EngineSettings
import com.tinyasr.lab.engine.FileBenchmarkResult
import com.tinyasr.lab.engine.LidResult
import com.tinyasr.lab.engine.ModelCatalog
import com.tinyasr.lab.engine.ModelPack
import com.tinyasr.lab.engine.ModelRepository
import com.tinyasr.lab.engine.NotesRepository
import com.tinyasr.lab.engine.TinyAsrEngineManager
import com.tinyasr.lab.engine.VoiceNote
import com.tinyasr.lab.engine.WordToken
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.concurrent.atomic.AtomicBoolean

enum class AppTab { Live, Notes, Tools }
enum class ToolsSubTab { File, Detect }

data class LiveUiState(
    val isRecording: Boolean = false,
    val isFinalizing: Boolean = false,
    val autoDetectLanguage: Boolean = false,
    val selectedPackId: String = ModelCatalog.DEFAULT_PACK_ID,
    val selectedLangCode: String = "zh-Hans",
    val activeSessionLang: String? = null,
    val lidDetectedNote: String? = null,
    val committedWords: List<WordToken> = emptyList(),
    val partialOpen: List<WordToken> = emptyList(),
    val partialTail: List<WordToken> = emptyList(),
    val lastEouProb: Float? = null,
    val lastEouAt: Float? = null,
    val elapsedSec: Float = 0f,
    val avgPushMs: Float = 0f,
    val showTimestamps: Boolean = false,
    val waveform: List<Float> = List(48) { 0.04f },
    val hasLastRecording: Boolean = false,
    val lastSavedNoteId: String? = null
) {
    val formattedCommitted: String
        get() = AsrJsonParser.formatWords(committedWords)

    val formattedPartial: String
        get() = AsrJsonParser.formatWords(partialOpen + partialTail)

    val hasAnyText: Boolean
        get() = committedWords.isNotEmpty() || partialOpen.isNotEmpty() || partialTail.isNotEmpty()
}

data class NotesUiState(
    val notes: List<VoiceNote> = emptyList(),
    val searchQuery: String = "",
    val openedNoteId: String? = null,
    val playingNoteId: String? = null,
    val isPlaying: Boolean = false,
    val playbackPositionSec: Float = 0f,
    val playbackDurationSec: Float = 0f,
    val sortByOriginalTime: Boolean = false
) {
    val openedNote: VoiceNote?
        get() = notes.firstOrNull { it.id == openedNoteId }
}

data class FileUiState(
    val isTranscribing: Boolean = false,
    val statusText: String? = null,
    val progress: Float = 0f,
    val positionSec: Float = 0f,
    val autoDetectLanguage: Boolean = false,
    val streamingWords: List<WordToken> = emptyList(),
    val result: FileBenchmarkResult? = null,
    val showTimestamps: Boolean = false
)

data class LidUiState(
    val isRecording: Boolean = false,
    val isAnalyzing: Boolean = false,
    val recordedSec: Float = 0f,
    val exactMode: Boolean = false,
    val restrictToInstalled: Boolean = false,
    val waveform: List<Float> = List(36) { 0.04f },
    val result: LidResult? = null
)

data class ModelsUiState(
    val installedPackIds: Set<String> = emptySet(),
    val loadedPackId: String? = null,
    val downloadingProgress: Map<String, Float> = emptyMap(),
    val totalStorageBytes: Long = 0L,
    val searchQuery: String = ""
)

data class MainUiState(
    val isInitializing: Boolean = true,
    val initStatus: String = "正在准备 TinyASR 离线引擎…",
    val engineVersion: Int = 0,
    val bigCoreCount: Int = 0,
    val activeThreads: Int = 1,
    val loadedChunkMs: Int = 0,
    val currentTab: AppTab = AppTab.Live,
    val toolsSubTab: ToolsSubTab = ToolsSubTab.File,
    val settings: EngineSettings = EngineSettings(),
    val live: LiveUiState = LiveUiState(),
    val notes: NotesUiState = NotesUiState(),
    val file: FileUiState = FileUiState(),
    val lid: LidUiState = LidUiState(),
    val models: ModelsUiState = ModelsUiState(),
    val errorBanner: String? = null,
    val snackbarMessage: String? = null
)

class TinyAsrViewModel(application: Application) : AndroidViewModel(application) {

    private val appContext = application.applicationContext
    private val repository = ModelRepository(appContext)
    private val notesRepository = NotesRepository(appContext)
    private val engine = TinyAsrEngineManager(repository)
    private val lastRecordingFile = File(appContext.cacheDir, "last_recording.wav")

    private val _uiState = MutableStateFlow(MainUiState())
    val uiState: StateFlow<MainUiState> = _uiState.asStateFlow()

    private val liveKeepRecording = AtomicBoolean(false)
    private val lidKeepRecording = AtomicBoolean(false)

    private var liveJob: Job? = null
    private var fileJob: Job? = null
    private var lidJob: Job? = null
    private var playbackPollJob: Job? = null
    private var mediaPlayer: MediaPlayer? = null
    private var pendingSharedUri: Uri? = null
    private val downloadJobs = mutableMapOf<String, Job>()

    init {
        viewModelScope.launch {
            bootstrapEngine()
        }
    }

    private suspend fun bootstrapEngine() {
        try {
            val savedNotes = notesRepository.loadAll()
            _uiState.update { it.copy(notes = it.notes.copy(notes = savedNotes)) }

            repository.ensureCoreModelsExtracted { msg ->
                _uiState.update { it.copy(initStatus = msg) }
            }
            _uiState.update { it.copy(initStatus = "正在加载原生 INT4 Zipformer 引擎…") }
            val settings = _uiState.value.settings
            engine.initialize(settings)
            val defaultPack = ModelCatalog.packs.first { it.id == ModelCatalog.DEFAULT_PACK_ID }
            engine.ensurePackLoaded(defaultPack, settings)
            refreshModelInventory()
            _uiState.update { state ->
                val language = if (defaultPack.languages.any {
                        it.equals(state.live.selectedLangCode, ignoreCase = true)
                    }) state.live.selectedLangCode else defaultPack.languages.first()
                state.copy(
                    isInitializing = false,
                    engineVersion = engine.engineVersion,
                    bigCoreCount = engine.bigCoreCount,
                    activeThreads = engine.activeThreads,
                    loadedChunkMs = engine.loadedChunkMs,
                    live = state.live.copy(
                        selectedPackId = defaultPack.id,
                        selectedLangCode = language,
                        hasLastRecording = lastRecordingFile.exists()
                    )
                )
            }
            pendingSharedUri?.let { uri ->
                pendingSharedUri = null
                handleSharedAudioUri(uri)
            }
        } catch (e: Exception) {
            _uiState.update {
                it.copy(
                    isInitializing = false,
                    errorBanner = "初始化失败：${e.message}"
                )
            }
        }
    }

    fun selectTab(tab: AppTab) {
        _uiState.update { it.copy(currentTab = tab) }
    }

    fun selectToolsSubTab(subTab: ToolsSubTab) {
        _uiState.update { it.copy(toolsSubTab = subTab) }
    }

    fun handleSharedAudioUri(uri: Uri) {
        if (_uiState.value.isInitializing) {
            pendingSharedUri = uri
            return
        }
        _uiState.update {
            it.copy(
                currentTab = AppTab.Tools,
                toolsSubTab = ToolsSubTab.File,
                file = it.file.copy(autoDetectLanguage = false)
            )
        }
        transcribeAudioUri(uri)
    }

    fun dismissError() {
        _uiState.update { it.copy(errorBanner = null) }
    }

    fun clearSnackbar() {
        _uiState.update { it.copy(snackbarMessage = null) }
    }

    fun showMessage(msg: String) {
        _uiState.update { it.copy(snackbarMessage = msg) }
    }

    fun updateSettings(newSettings: EngineSettings) {
        _uiState.update { it.copy(settings = newSettings) }
        viewModelScope.launch {
            try {
                val currentPack = ModelCatalog.packs.firstOrNull {
                    it.id == (_uiState.value.models.loadedPackId ?: _uiState.value.live.selectedPackId)
                } ?: return@launch
                if (!_uiState.value.live.isRecording && !_uiState.value.file.isTranscribing) {
                    engine.ensurePackLoaded(currentPack, newSettings)
                    _uiState.update {
                        it.copy(
                            activeThreads = engine.activeThreads,
                            loadedChunkMs = engine.loadedChunkMs
                        )
                    }
                }
            } catch (e: Exception) {
                _uiState.update { it.copy(errorBanner = e.message) }
            }
        }
    }

    fun updateContextBiasing(biasing: ContextBiasing) {
        updateSettings(_uiState.value.settings.copy(contextBiasing = biasing))
    }

    // ---------------- LIVE VOICE NOTE RECORDING ----------------

    fun selectLiveLanguage(pack: ModelPack, langCode: String) {
        if (_uiState.value.live.isRecording) return
        viewModelScope.launch {
            try {
                engine.ensurePackLoaded(pack, _uiState.value.settings)
                refreshModelInventory()
                _uiState.update {
                    it.copy(
                        live = it.live.copy(
                            autoDetectLanguage = false,
                            selectedPackId = pack.id,
                            selectedLangCode = langCode,
                            lidDetectedNote = null
                        ),
                        loadedChunkMs = engine.loadedChunkMs
                    )
                }
            } catch (e: Exception) {
                _uiState.update { it.copy(errorBanner = e.message) }
            }
        }
    }

    fun setLiveAutoDetect(enabled: Boolean) {
        if (_uiState.value.live.isRecording) return
        _uiState.update {
            it.copy(live = it.live.copy(autoDetectLanguage = enabled, lidDetectedNote = null))
        }
    }

    fun toggleLiveTimestamps() {
        _uiState.update { it.copy(live = it.live.copy(showTimestamps = !it.live.showTimestamps)) }
    }

    fun clearLiveTranscript() {
        if (_uiState.value.live.isRecording) return
        _uiState.update {
            it.copy(
                live = it.live.copy(
                    committedWords = emptyList(),
                    partialOpen = emptyList(),
                    partialTail = emptyList(),
                    lastEouProb = null,
                    lastEouAt = null,
                    elapsedSec = 0f,
                    avgPushMs = 0f,
                    lidDetectedNote = null,
                    lastSavedNoteId = null
                )
            )
        }
    }

    fun toggleLiveRecording() {
        if (_uiState.value.live.isRecording) {
            stopLiveRecording()
        } else {
            startLiveRecording()
        }
    }

    private fun startLiveRecording() {
        if (_uiState.value.isInitializing || _uiState.value.live.isRecording || _uiState.value.live.isFinalizing) {
            return
        }
        stopPlayback()
        if (_uiState.value.lid.isRecording) stopLidRecording()

        liveKeepRecording.set(true)
        liveJob = viewModelScope.launch {
            val recordedChunks = mutableListOf<FloatArray>()
            val pendingLidBuffer = mutableListOf<FloatArray>()
            var pendingLidSamples = 0
            var sessionStarted = false
            var resolvedLang = _uiState.value.live.selectedLangCode
            var totalSamples = 0
            var pushCount = 0
            var pushTotalMs = 0.0

            val initialLive = _uiState.value.live
            val settings = _uiState.value.settings
            val autoDetect = initialLive.autoDetectLanguage

            _uiState.update {
                it.copy(
                    live = it.live.copy(
                        isRecording = true,
                        isFinalizing = false,
                        committedWords = emptyList(),
                        partialOpen = emptyList(),
                        partialTail = emptyList(),
                        lastEouProb = null,
                        lastEouAt = null,
                        elapsedSec = 0f,
                        avgPushMs = 0f,
                        activeSessionLang = if (autoDetect) null else initialLive.selectedLangCode,
                        lidDetectedNote = if (autoDetect) "正在聆听并检测语言…" else null,
                        lastSavedNoteId = null
                    ),
                    errorBanner = null
                )
            }

            try {
                if (!autoDetect) {
                    val pack = ModelCatalog.packs.first { it.id == initialLive.selectedPackId }
                    engine.ensurePackLoaded(pack, settings)
                    resolvedLang = engine.startLiveSession(initialLive.selectedLangCode, settings)
                    sessionStarted = true
                    refreshModelInventory()
                    _uiState.update { it.copy(live = it.live.copy(activeSessionLang = resolvedLang)) }
                }

                AudioPipeline.recordStream(shouldContinue = { liveKeepRecording.get() }) { chunk, rms ->
                    recordedChunks += chunk
                    totalSamples += chunk.size
                    val elapsed = totalSamples / AudioPipeline.SAMPLE_RATE.toFloat()

                    _uiState.update { st ->
                        val nextWave = st.live.waveform.drop(1) + rms.coerceIn(0.04f, 1f)
                        st.copy(live = st.live.copy(waveform = nextWave, elapsedSec = elapsed))
                    }

                    if (!sessionStarted) {
                        pendingLidBuffer += chunk
                        pendingLidSamples += chunk.size
                        if (pendingLidSamples >= AudioPipeline.SAMPLE_RATE * 22 / 10) {
                            val combined = concatChunks(pendingLidBuffer)
                            val installedIds = repository.installedPackIds()
                            val candidates = ModelCatalog.packs
                                .filter { it.id in installedIds }
                                .flatMap { it.languages }
                                .distinct()

                            val detected = engine.detectLanguageForCandidates(combined, candidates)
                            val (targetPack, targetLang, note) = if (detected != null) {
                                val (code, prob) = detected
                                val p = ModelCatalog.packForLanguage(code, installedIds)
                                    ?: ModelCatalog.packs.first { it.id == ModelCatalog.DEFAULT_PACK_ID }
                                val pct = (prob * 100f).toInt()
                                Triple(p, code, "TinyLID：${ModelCatalog.languageName(code)}（$pct%）")
                            } else {
                                val fallbackPack = ModelCatalog.packs.first { it.id == initialLive.selectedPackId }
                                Triple(
                                    fallbackPack,
                                    initialLive.selectedLangCode,
                                    "使用 ${ModelCatalog.languageName(initialLive.selectedLangCode)}"
                                )
                            }

                            engine.ensurePackLoaded(targetPack, settings)
                            resolvedLang = engine.startLiveSession(targetLang, settings)
                            sessionStarted = true
                            refreshModelInventory()

                            val t0 = System.nanoTime()
                            val events = engine.pushLiveAudio(combined)
                            val dtMs = (System.nanoTime() - t0) / 1e6
                            pushCount++
                            pushTotalMs += dtMs
                            pendingLidBuffer.clear()
                            _uiState.update {
                                it.copy(
                                    live = it.live.copy(
                                        selectedPackId = targetPack.id,
                                        selectedLangCode = resolvedLang,
                                        activeSessionLang = resolvedLang,
                                        lidDetectedNote = note,
                                        avgPushMs = (pushTotalMs / pushCount).toFloat()
                                    )
                                )
                            }
                            applyLiveEvents(events)
                        }
                    } else {
                        val t0 = System.nanoTime()
                        val events = engine.pushLiveAudio(chunk)
                        val dtMs = (System.nanoTime() - t0) / 1e6
                        pushCount++
                        pushTotalMs += dtMs
                        if (events.isNotEmpty()) {
                            applyLiveEvents(events)
                        }
                        _uiState.update {
                            it.copy(live = it.live.copy(avgPushMs = (pushTotalMs / pushCount).toFloat()))
                        }
                    }
                }

                // Graceful stop: finalize on the active coroutine (NonCancellable protects against sudden teardown)
                _uiState.update { it.copy(live = it.live.copy(isRecording = false, isFinalizing = true)) }
                withContext(NonCancellable) {
                    if (!sessionStarted && pendingLidBuffer.isNotEmpty()) {
                        val combined = concatChunks(pendingLidBuffer)
                        val pack = ModelCatalog.packs.first { it.id == _uiState.value.live.selectedPackId }
                        engine.ensurePackLoaded(pack, settings)
                        resolvedLang = engine.startLiveSession(_uiState.value.live.selectedLangCode, settings)
                        applyLiveEvents(engine.pushLiveAudio(combined))
                        sessionStarted = true
                    }
                    if (sessionStarted) {
                        val finalEvents = engine.finishLiveSession()
                        applyLiveEvents(finalEvents)
                    }

                    val fullPcm = if (recordedChunks.isNotEmpty()) concatChunks(recordedChunks) else null
                    if (fullPcm != null && fullPcm.size > AudioPipeline.SAMPLE_RATE / 2) {
                        AudioPipeline.savePcmAsWav(lastRecordingFile, fullPcm)
                    }

                    val finalWords = _uiState.value.live.committedWords
                    val hasMeaningfulAudio = fullPcm != null && fullPcm.size >= AudioPipeline.SAMPLE_RATE
                    if (finalWords.isNotEmpty() || hasMeaningfulAudio) {
                        val saved = notesRepository.saveNewNote(
                            pcm = fullPcm,
                            languageCode = resolvedLang,
                            sourceType = "LIVE",
                            beamWidth = settings.beamWidth,
                            words = finalWords
                        )
                        val allNotes = notesRepository.loadAll()
                        _uiState.update {
                            it.copy(
                                notes = it.notes.copy(notes = allNotes),
                                live = it.live.copy(lastSavedNoteId = saved.id),
                                snackbarMessage = "语音笔记已保存"
                            )
                        }
                    }
                }
            } catch (ce: CancellationException) {
                withContext(NonCancellable) {
                    engine.cancelLiveSession()
                }
                throw ce
            } catch (e: Exception) {
                withContext(NonCancellable) {
                    engine.cancelLiveSession()
                }
                _uiState.update {
                    it.copy(errorBanner = e.message ?: "实时录音失败")
                }
            } finally {
                liveKeepRecording.set(false)
                _uiState.update {
                    it.copy(
                        live = it.live.copy(
                            isRecording = false,
                            isFinalizing = false,
                            partialOpen = emptyList(),
                            partialTail = emptyList(),
                            waveform = List(48) { 0.04f },
                            hasLastRecording = lastRecordingFile.exists()
                        )
                    )
                }
            }
        }
    }

    private fun stopLiveRecording() {
        liveKeepRecording.set(false)
    }

    private fun applyLiveEvents(events: List<AsrEvent>) {
        if (events.isEmpty()) return
        _uiState.update { st ->
            var committed = st.live.committedWords
            var open = st.live.partialOpen
            var tail = st.live.partialTail
            var eouProb = st.live.lastEouProb
            var eouAt = st.live.lastEouAt

            for (ev in events) {
                when (ev) {
                    is AsrEvent.Commit -> committed = committed + ev.words
                    is AsrEvent.Replace -> committed = ev.words
                    is AsrEvent.Partial -> {
                        open = ev.open
                        tail = ev.tail
                    }
                    is AsrEvent.Eou -> {
                        eouProb = ev.probability
                        eouAt = ev.at
                    }
                }
            }
            st.copy(
                live = st.live.copy(
                    committedWords = committed,
                    partialOpen = open,
                    partialTail = tail,
                    lastEouProb = eouProb,
                    lastEouAt = eouAt
                )
            )
        }
    }

    // ---------------- VOICE NOTES LIBRARY & AUDIO PLAYBACK ----------------

    fun updateNotesSearch(query: String) {
        _uiState.update { it.copy(notes = it.notes.copy(searchQuery = query)) }
    }

    fun backfillOriginalTimes() {
        viewModelScope.launch {
            try {
                val targets = _uiState.value.notes.notes.filter {
                    it.sourceType == "FILE" && !it.sourceFileName.isNullOrBlank()
                }
                if (targets.isEmpty()) {
                    showMessage("没有可补全原时间的文件笔记")
                    return@launch
                }
                val byName = HashMap<String, MutableList<Long>>()
                val collection = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    MediaStore.Audio.Media.getContentUri(MediaStore.VOLUME_EXTERNAL)
                } else {
                    MediaStore.Audio.Media.EXTERNAL_CONTENT_URI
                }
                appContext.contentResolver.query(
                    collection,
                    arrayOf(MediaStore.MediaColumns.DISPLAY_NAME, MediaStore.MediaColumns.DATE_MODIFIED),
                    null, null, null
                )?.use { cursor ->
                    val nameIdx = cursor.getColumnIndex(MediaStore.MediaColumns.DISPLAY_NAME)
                    val dateIdx = cursor.getColumnIndex(MediaStore.MediaColumns.DATE_MODIFIED)
                    while (cursor.moveToNext()) {
                        if (nameIdx < 0 || dateIdx < 0) continue
                        val name = cursor.getString(nameIdx)
                            ?.substringBeforeLast('.')?.trim()?.lowercase() ?: continue
                        val raw = cursor.getLong(dateIdx)
                        if (raw <= 0L) continue
                        val ts = if (raw in 1..100_000_000_000L) raw * 1000L else raw
                        byName.getOrPut(name) { ArrayList() }.add(ts)
                    }
                }
                var updated = 0
                for (note in targets) {
                    val key = note.sourceFileName!!.substringBeforeLast('.')
                        .trim().lowercase()
                    val candidates = byName[key] ?: continue
                    val best = candidates.minByOrNull {
                        kotlin.math.abs(it - note.createdAtMs)
                    } ?: continue
                    if (note.sourceTimestampMs != best) {
                        notesRepository.updateSourceTimestamp(note, best)
                        updated++
                    }
                }
                val all = notesRepository.loadAll()
                _uiState.update { it.copy(notes = it.notes.copy(notes = all)) }
                showMessage(
                    if (updated > 0) "已补全 $updated 条笔记的原时间" else "没有匹配到原录音"
                )
            } catch (_: SecurityException) {
                showMessage("需要音频读取权限才能匹配原录音")
            } catch (e: Exception) {
                showMessage("补全原时间失败：${e.message}")
            }
        }
    }

    fun toggleNotesSort() {
        _uiState.update {
            it.copy(notes = it.notes.copy(sortByOriginalTime = !it.notes.sortByOriginalTime))
        }
    }

    fun openNote(noteId: String) {
        _uiState.update {
            it.copy(
                currentTab = AppTab.Notes,
                notes = it.notes.copy(openedNoteId = noteId)
            )
        }
    }

    fun closeOpenedNote() {
        stopPlayback()
        _uiState.update { it.copy(notes = it.notes.copy(openedNoteId = null)) }
    }

    fun renameNote(note: VoiceNote, newTitle: String) {
        viewModelScope.launch {
            notesRepository.updateTitle(note, newTitle)
            val all = notesRepository.loadAll()
            _uiState.update { it.copy(notes = it.notes.copy(notes = all)) }
            showMessage("标题已更新")
        }
    }

    fun deleteNote(noteId: String) {
        if (_uiState.value.notes.playingNoteId == noteId) {
            stopPlayback()
        }
        viewModelScope.launch {
            notesRepository.deleteNote(noteId)
            val all = notesRepository.loadAll()
            _uiState.update {
                it.copy(
                    notes = it.notes.copy(
                        notes = all,
                        openedNoteId = if (it.notes.openedNoteId == noteId) null else it.notes.openedNoteId
                    )
                )
            }
            showMessage("笔记已删除")
        }
    }

    fun deleteNotes(noteIds: List<String>) {
        if (noteIds.isEmpty()) return
        if (_uiState.value.notes.playingNoteId in noteIds) stopPlayback()
        viewModelScope.launch {
            for (id in noteIds) notesRepository.deleteNote(id)
            val all = notesRepository.loadAll()
            _uiState.update {
                it.copy(
                    notes = it.notes.copy(
                        notes = all,
                        openedNoteId = it.notes.openedNoteId?.takeIf { id -> id !in noteIds }
                    )
                )
            }
            showMessage("已删除 ${noteIds.size} 条笔记")
        }
    }

    fun togglePlayNote(note: VoiceNote) {
        val path = note.audioFilePath
        if (path.isNullOrBlank() || !File(path).exists()) {
            showMessage("这条笔记没有保存音频文件")
            return
        }
        val current = _uiState.value.notes
        if (current.playingNoteId == note.id && mediaPlayer != null) {
            val mp = mediaPlayer!!
            if (mp.isPlaying) {
                mp.pause()
                playbackPollJob?.cancel()
                _uiState.update { it.copy(notes = it.notes.copy(isPlaying = false)) }
            } else {
                mp.start()
                startPlaybackPolling()
                _uiState.update { it.copy(notes = it.notes.copy(isPlaying = true)) }
            }
            return
        }

        startNewNotePlayback(note, startAtSec = 0f)
    }

    fun seekNoteTo(note: VoiceNote, targetSec: Float, autoPlay: Boolean = true) {
        val path = note.audioFilePath
        if (path.isNullOrBlank() || !File(path).exists()) return

        if (_uiState.value.notes.playingNoteId == note.id && mediaPlayer != null) {
            val mp = mediaPlayer!!
            val targetMs = (targetSec * 1000f).toInt().coerceIn(0, mp.duration.coerceAtLeast(0))
            mp.seekTo(targetMs)
            _uiState.update { it.copy(notes = it.notes.copy(playbackPositionSec = targetMs / 1000f)) }
            if (autoPlay && !mp.isPlaying) {
                mp.start()
                startPlaybackPolling()
                _uiState.update { it.copy(notes = it.notes.copy(isPlaying = true)) }
            }
        } else {
            startNewNotePlayback(note, startAtSec = targetSec)
        }
    }

    private fun startNewNotePlayback(note: VoiceNote, startAtSec: Float) {
        val path = note.audioFilePath ?: return
        stopPlayback()
        try {
            val mp = MediaPlayer().apply {
                setDataSource(path)
                prepare()
                val seekMs = (startAtSec * 1000f).toInt().coerceIn(0, duration.coerceAtLeast(0))
                if (seekMs > 0) seekTo(seekMs)
                setOnCompletionListener {
                    playbackPollJob?.cancel()
                    _uiState.update {
                        it.copy(
                            notes = it.notes.copy(
                                isPlaying = false,
                                playbackPositionSec = 0f
                            )
                        )
                    }
                }
                start()
            }
            mediaPlayer = mp
            _uiState.update {
                it.copy(
                    notes = it.notes.copy(
                        playingNoteId = note.id,
                        isPlaying = true,
                        playbackPositionSec = startAtSec,
                        playbackDurationSec = (mp.duration / 1000f).coerceAtLeast(note.audioDurationSec)
                    )
                )
            }
            startPlaybackPolling()
        } catch (e: Exception) {
            showMessage("播放失败：${e.message}")
            stopPlayback()
        }
    }

    private fun startPlaybackPolling() {
        playbackPollJob?.cancel()
        playbackPollJob = viewModelScope.launch {
            while (isActive) {
                val mp = mediaPlayer ?: break
                if (!mp.isPlaying) break
                val posSec = mp.currentPosition / 1000f
                _uiState.update { it.copy(notes = it.notes.copy(playbackPositionSec = posSec)) }
                delay(50)
            }
        }
    }

    fun stopPlayback() {
        playbackPollJob?.cancel()
        playbackPollJob = null
        mediaPlayer?.let { mp ->
            try {
                if (mp.isPlaying) mp.stop()
            } catch (_: Exception) {
            }
            mp.release()
        }
        mediaPlayer = null
        _uiState.update {
            it.copy(
                notes = it.notes.copy(
                    playingNoteId = null,
                    isPlaying = false,
                    playbackPositionSec = 0f,
                    playbackDurationSec = 0f
                )
            )
        }
    }

    // ---------------- FILE TRANSCRIPTION & BENCHMARK ----------------

    fun setFileAutoDetect(enabled: Boolean) {
        _uiState.update { it.copy(file = it.file.copy(autoDetectLanguage = enabled)) }
    }

    fun toggleFileTimestamps() {
        _uiState.update { it.copy(file = it.file.copy(showTimestamps = !it.file.showTimestamps)) }
    }

    fun transcribeLastRecording() {
        if (!lastRecordingFile.exists()) {
            showMessage("请先在「录音」页录一条语音笔记。")
            return
        }
        transcribeAudioUri(Uri.fromFile(lastRecordingFile), "上次录音（WAV）")
    }

    fun transcribeAudioUri(uri: Uri, overrideName: String? = null) {
        if (_uiState.value.file.isTranscribing || _uiState.value.isInitializing) return
        if (_uiState.value.live.isRecording) stopLiveRecording()
        fileJob = viewModelScope.launch {
            transcribeOne(uri, overrideName, 1, 1)
        }
    }

    fun transcribeAudioUris(uris: List<Uri>) {
        if (uris.isEmpty()) return
        if (_uiState.value.file.isTranscribing || _uiState.value.isInitializing) return
        if (uris.size == 1) {
            transcribeAudioUri(uris[0])
            return
        }
        if (_uiState.value.live.isRecording) stopLiveRecording()
        fileJob = viewModelScope.launch {
            var ok = 0
            var failed = 0
            for ((index, uri) in uris.withIndex()) {
                if (transcribeOne(uri, null, index + 1, uris.size)) ok++ else failed++
            }
            _uiState.update {
                it.copy(
                    file = it.file.copy(isTranscribing = false, statusText = null),
                    snackbarMessage = "批量转写完成：成功 $ok 个，失败 $failed 个"
                )
            }
        }
    }

    private suspend fun transcribeOne(
        uri: Uri,
        overrideName: String?,
        batchIndex: Int,
        batchTotal: Int
    ): Boolean {
            val fileName = overrideName ?: resolveDisplayName(uri)
            val settings = _uiState.value.settings

            val batchPrefix = if (batchTotal > 1) "第 $batchIndex/$batchTotal 个 · " else ""
            _uiState.update {
                it.copy(
                    file = it.file.copy(
                        isTranscribing = true,
                        statusText = batchPrefix + "正在解码为 16 kHz 单声道…",
                        progress = 0f,
                        positionSec = 0f,
                        streamingWords = emptyList(),
                        result = null
                    ),
                    errorBanner = null
                )
            }

            var wavFile: File? = null
            try {
                val wavOut = File(appContext.cacheDir, "import_${System.currentTimeMillis()}_${batchIndex}.wav")
                wavFile = wavOut
                val duration = AudioPipeline.decodeAudioToWav16k(appContext, uri, wavOut) { progress, decodedSec ->
                    _uiState.update { st ->
                        st.copy(
                            file = st.file.copy(
                                progress = progress.coerceIn(0f, 1f),
                                positionSec = decodedSec
                            )
                        )
                    }
                }
                require(duration > 0f) { "音频文件中没有音频数据。" }
                val sourceTimestampMs = sourceTimestampForUri(uri, fileName)

                val targetPack = ModelCatalog.packs.first { it.id == _uiState.value.live.selectedPackId }
                val targetLang = _uiState.value.live.selectedLangCode

                _uiState.update {
                    it.copy(
                        file = it.file.copy(
                            statusText = batchPrefix + "正在运行全上下文 Zipformer（${ModelCatalog.languageName(targetLang)}，beam=${settings.beamWidth}）…"
                        )
                    )
                }

                engine.ensurePackLoaded(targetPack, settings)
                refreshModelInventory()

                val benchmark = engine.transcribeFileWav(
                    fileName = fileName,
                    wavFile = wavOut,
                    langCode = targetLang,
                    detectedByLid = false,
                    lidConfidence = null,
                    settings = settings
                ) { progress, posSec, words ->
                    _uiState.update {
                        it.copy(
                            file = it.file.copy(
                                progress = progress,
                                positionSec = posSec,
                                streamingWords = words
                            )
                        )
                    }
                }

                // Automatically save imported transcription to Notes so it's searchable & playable
                notesRepository.saveNewNote(
                    pcm = null,
                    languageCode = benchmark.languageCode,
                    sourceType = "FILE",
                    sourceFileName = benchmark.fileName,
                    realtimeFactor = benchmark.realtimeFactor,
                    beamWidth = benchmark.beamWidth,
                    words = benchmark.words,
                    sourceTimestampMs = sourceTimestampMs,
                    audioWavFile = wavOut
                )
                val allNotes = notesRepository.loadAll()

                _uiState.update {
                    it.copy(
                        notes = it.notes.copy(notes = allNotes),
                        file = it.file.copy(
                            isTranscribing = false,
                            statusText = null,
                            progress = 1f,
                            result = benchmark
                        ),
                        snackbarMessage = if (batchTotal > 1) it.snackbarMessage else "转写结果已保存到笔记"
                    )
                }
                return true
            } catch (ce: CancellationException) {
                _uiState.update {
                    it.copy(file = it.file.copy(isTranscribing = false, statusText = null))
                }
                throw ce
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(
                        file = it.file.copy(isTranscribing = false, statusText = null),
                        errorBanner = "文件转写失败：${e.message}"
                    )
                }
                return false
            } finally {
                wavFile?.delete()
            }
    }

    fun cancelFileTranscription() {
        fileJob?.cancel()
        fileJob = null
    }

    // ---------------- TINYLID LAB ----------------

    fun setLidExactMode(exact: Boolean) {
        _uiState.update { it.copy(lid = it.lid.copy(exactMode = exact)) }
    }

    fun setLidRestrictToInstalled(restrict: Boolean) {
        _uiState.update { it.copy(lid = it.lid.copy(restrictToInstalled = restrict)) }
    }

    fun toggleLidRecording() {
        if (_uiState.value.lid.isRecording) {
            stopLidRecording()
        } else {
            startLidRecording()
        }
    }

    private fun startLidRecording() {
        if (_uiState.value.isInitializing || _uiState.value.lid.isRecording || _uiState.value.lid.isAnalyzing) {
            return
        }
        stopPlayback()
        if (_uiState.value.live.isRecording) stopLiveRecording()

        lidKeepRecording.set(true)
        lidJob = viewModelScope.launch {
            val chunks = mutableListOf<FloatArray>()
            var totalSamples = 0
            _uiState.update {
                it.copy(
                    lid = it.lid.copy(
                        isRecording = true,
                        isAnalyzing = false,
                        recordedSec = 0f,
                        result = null
                    ),
                    errorBanner = null
                )
            }
            try {
                AudioPipeline.recordStream(shouldContinue = { lidKeepRecording.get() }) { pcm, rms ->
                    chunks += pcm
                    totalSamples += pcm.size
                    val sec = totalSamples / AudioPipeline.SAMPLE_RATE.toFloat()
                    _uiState.update { st ->
                        val nextWave = st.lid.waveform.drop(1) + rms.coerceIn(0.04f, 1f)
                        st.copy(lid = st.lid.copy(waveform = nextWave, recordedSec = sec))
                    }
                    if (sec >= 10f) {
                        lidKeepRecording.set(false)
                    }
                }

                if (chunks.isNotEmpty()) {
                    analyzeLidPcm(concatChunks(chunks))
                } else {
                    _uiState.update {
                        it.copy(lid = it.lid.copy(isRecording = false, isAnalyzing = false))
                    }
                }
            } catch (ce: CancellationException) {
                _uiState.update {
                    it.copy(lid = it.lid.copy(isRecording = false, isAnalyzing = false))
                }
                throw ce
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(
                        lid = it.lid.copy(isRecording = false, isAnalyzing = false),
                        errorBanner = "语言检测采集失败：${e.message}"
                    )
                }
            } finally {
                lidKeepRecording.set(false)
            }
        }
    }

    private fun stopLidRecording() {
        lidKeepRecording.set(false)
    }

    fun analyzeLidAudioUri(uri: Uri) {
        if (_uiState.value.lid.isRecording || _uiState.value.lid.isAnalyzing) return
        viewModelScope.launch {
            _uiState.update {
                it.copy(lid = it.lid.copy(isAnalyzing = true, result = null), errorBanner = null)
            }
            try {
                val pcm = AudioPipeline.decodeAudioToMono16k(appContext, uri)
                analyzeLidPcm(pcm)
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(
                        lid = it.lid.copy(isAnalyzing = false),
                        errorBanner = "语言检测解码失败：${e.message}"
                    )
                }
            }
        }
    }

    private suspend fun analyzeLidPcm(pcm: FloatArray) {
        _uiState.update {
            it.copy(
                lid = it.lid.copy(
                    isRecording = false,
                    isAnalyzing = true,
                    waveform = List(36) { 0.04f }
                )
            )
        }
        try {
            val lidState = _uiState.value.lid
            val restrict = if (lidState.restrictToInstalled) {
                val installedIds = repository.installedPackIds()
                ModelCatalog.packs
                    .filter { it.id in installedIds }
                    .flatMap { it.languages }
                    .distinct()
            } else null

            val result = engine.runLidLab(
                pcm = pcm,
                exactMode = lidState.exactMode,
                restrictCandidates = restrict
            )
            _uiState.update {
                it.copy(lid = it.lid.copy(isAnalyzing = false, result = result))
            }
        } catch (e: Exception) {
            _uiState.update {
                it.copy(
                    lid = it.lid.copy(isAnalyzing = false),
                    errorBanner = "TinyLID 错误：${e.message}"
                )
            }
        }
    }

    fun jumpToLiveWithDetectedLanguage(langCode: String) {
        val installedIds = repository.installedPackIds()
        val pack = ModelCatalog.packForLanguage(langCode, installedIds)
        if (pack != null) {
            val matchedCode = pack.languages.firstOrNull {
                it.equals(langCode, ignoreCase = true) ||
                    it.substringBefore('-').equals(langCode.substringBefore('-'), ignoreCase = true)
            } ?: pack.languages.first()
            selectLiveLanguage(pack, matchedCode)
            selectTab(AppTab.Live)
            showMessage("已切换到 ${ModelCatalog.languageName(matchedCode)}")
        } else {
            showMessage("当前仅内置中文模型，${ModelCatalog.languageName(langCode)} 未安装")
        }
    }

    // ---------------- MODEL MANAGER ----------------

    fun updateModelSearch(query: String) {
        _uiState.update { it.copy(models = it.models.copy(searchQuery = query)) }
    }

    fun downloadModelPack(pack: ModelPack) {
        if (downloadJobs.containsKey(pack.id)) return
        downloadJobs[pack.id] = viewModelScope.launch {
            _uiState.update {
                it.copy(models = it.models.copy(downloadingProgress = it.models.downloadingProgress + (pack.id to 0.01f)))
            }
            val result = repository.downloadPack(pack) { progress ->
                _uiState.update {
                    it.copy(models = it.models.copy(downloadingProgress = it.models.downloadingProgress + (pack.id to progress)))
                }
            }
            downloadJobs.remove(pack.id)
            _uiState.update {
                it.copy(models = it.models.copy(downloadingProgress = it.models.downloadingProgress - pack.id))
            }
            result.onSuccess {
                refreshModelInventory()
                showMessage("${pack.displayName} 已可用于离线识别")
            }.onFailure { err ->
                if (err !is CancellationException) {
                    _uiState.update { it.copy(errorBanner = "下载失败：${err.message}") }
                }
            }
        }
    }

    fun cancelModelDownload(packId: String) {
        downloadJobs.remove(packId)?.cancel()
        _uiState.update {
            it.copy(models = it.models.copy(downloadingProgress = it.models.downloadingProgress - packId))
        }
    }

    fun deleteModelPack(pack: ModelPack) {
        if (pack.bundled) return
        if (_uiState.value.models.loadedPackId == pack.id) {
            val defaultPack = ModelCatalog.packs.first { it.bundled }
            selectLiveLanguage(defaultPack, defaultPack.languages.first())
        }
        if (repository.deletePack(pack)) {
            refreshModelInventory()
            showMessage("已移除 ${pack.displayName}")
        }
    }

    fun activateModelPack(pack: ModelPack) {
        selectLiveLanguage(pack, pack.languages.first())
        selectTab(AppTab.Live)
        showMessage("已加载 ${pack.displayName}")
    }

    private fun refreshModelInventory() {
        _uiState.update {
            it.copy(
                models = it.models.copy(
                    installedPackIds = repository.installedPackIds(),
                    loadedPackId = engine.loadedPackId,
                    totalStorageBytes = repository.totalStorageBytes()
                )
            )
        }
    }

    private fun concatChunks(chunks: List<FloatArray>): FloatArray {
        val total = chunks.sumOf { it.size }
        val out = FloatArray(total)
        var offset = 0
        for (c in chunks) {
            c.copyInto(out, offset)
            offset += c.size
        }
        return out
    }

    private fun sourceTimestampForUri(uri: Uri, fallbackName: String): Long? {
        if (uri.scheme == "file") {
            return uri.path?.let { path -> File(path).lastModified().takeIf { it > 0L } }
        }
        if (uri.scheme != "content") return null
        var value: Long? = null
        val columns = listOf(
            MediaStore.MediaColumns.DATE_MODIFIED,
            DocumentsContract.Document.COLUMN_LAST_MODIFIED
        )
        for (column in columns) {
            if (value != null) break
            value = runCatching {
                appContext.contentResolver.query(
                    uri, arrayOf(column), null, null, null
                )?.use { cursor ->
                    if (cursor.moveToFirst()) {
                        val idx = cursor.getColumnIndex(column)
                        if (idx >= 0 && !cursor.isNull(idx)) {
                            val raw = cursor.getLong(idx)
                            if (raw > 0L) {
                                if (raw in 1..100_000_000_000L) raw * 1000 else raw
                            } else null
                        } else null
                    } else null
                }
            }.getOrNull()
        }
        if (value == null) {
            val match = Regex("(20\\d{12})").find(fallbackName)
            if (match != null) {
                value = runCatching {
                    java.text.SimpleDateFormat("yyyyMMddHHmmss", java.util.Locale.US)
                        .parse(match.groupValues[1])?.time
                }.getOrNull()
            }
        }
        return value
    }

    private fun resolveDisplayName(uri: Uri): String {
        if (uri.scheme == "content") {
            appContext.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
                val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (idx >= 0 && cursor.moveToFirst()) {
                    cursor.getString(idx)?.let { return it }
                }
            }
        }
        return uri.lastPathSegment?.substringAfterLast('/') ?: "音频文件"
    }

    override fun onCleared() {
        liveKeepRecording.set(false)
        lidKeepRecording.set(false)
        stopPlayback()
        liveJob?.cancel()
        fileJob?.cancel()
        lidJob?.cancel()
        downloadJobs.values.forEach { it.cancel() }
        engine.release()
        super.onCleared()
    }
}
