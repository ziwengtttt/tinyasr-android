package com.tinyasr.lab.engine

import kotlinx.coroutines.asCoroutineDispatcher
import java.io.File
import java.io.FileInputStream
import kotlinx.coroutines.withContext
import java.util.concurrent.Executors

/**
 * Serializes native TinyASR / TinyLID operations on a single worker thread pinned to the device's
 * big CPU cluster, matching tinyasr.h's Android threading guidance so worker pool threads inherit
 * the big-core affinity mask.
 */
class TinyAsrEngineManager(private val repository: ModelRepository) {

    private val nativeDispatcher = Executors.newSingleThreadExecutor { runnable ->
        Thread(runnable, "TinyASR-Native").apply {
            priority = Thread.MAX_PRIORITY - 1
        }
    }.asCoroutineDispatcher()

    @Volatile
    var engineVersion: Int = 0
        private set

    @Volatile
    var bigCoreCount: Int = 0
        private set

    @Volatile
    var activeThreads: Int = 1
        private set

    @Volatile
    var loadedPackId: String? = null
        private set

    @Volatile
    var loadedChunkMs: Int = 0
        private set

    @Volatile
    var loadedModelLangs: List<String> = emptyList()
        private set

    private var asrHandle: Long = 0L
    private var lidHandle: Long = 0L
    private var lidLangs: List<String> = emptyList()
    private var currentSessionHandle: Long = 0L
    private var paraActive: Boolean = false

    suspend fun initialize(settings: EngineSettings): Unit = withContext(nativeDispatcher) {
        engineVersion = TinyAsrNative.nativeVersion()
        bigCoreCount = TinyAsrNative.nativePinToBigCores()
        activeThreads = resolveThreads(settings.threadCount)

        if (lidHandle == 0L && repository.lidFile().exists()) {
            lidHandle = TinyAsrNative.nativeLidLoadFile(
                repository.lidFile().absolutePath,
                repository.vadFile().absolutePath
            )
            TinyAsrNative.nativeLidSetThreads(lidHandle, activeThreads)
            lidLangs = TinyAsrNative.nativeLidLanguages(lidHandle).toList()
        }
    }

    suspend fun ensurePackLoaded(pack: ModelPack, settings: EngineSettings) = withContext(nativeDispatcher) {
        val targetThreads = resolveThreads(settings.threadCount)
        if (asrHandle != 0L && loadedPackId == pack.id) {
            if (activeThreads != targetThreads) {
                activeThreads = targetThreads
                TinyAsrNative.nativeSetThreads(asrHandle, activeThreads)
                if (lidHandle != 0L) TinyAsrNative.nativeLidSetThreads(lidHandle, activeThreads)
            }
            if (paraActive != settings.enableParagraphing) {
                applyPara(settings.enableParagraphing)
            }
            return@withContext
        }

        closeLiveSessionInternal()
        if (asrHandle != 0L) {
            TinyAsrNative.nativeFreeModels(asrHandle)
            asrHandle = 0L
            loadedPackId = null
        }

        val packFile = repository.packFile(pack)
        require(packFile.exists()) { "Model pack ${pack.displayName} is not downloaded yet." }

        asrHandle = TinyAsrNative.nativeLoadModelsFile(
            packFile.absolutePath,
            repository.vadFile().absolutePath
        )
        activeThreads = targetThreads
        TinyAsrNative.nativeSetThreads(asrHandle, activeThreads)
        applyPara(settings.enableParagraphing)
        loadedPackId = pack.id
        loadedChunkMs = TinyAsrNative.nativeChunkMs(asrHandle)
        loadedModelLangs = TinyAsrNative.nativeModelLangs(asrHandle).toList()
    }

    private fun applyPara(enabled: Boolean) {
        if (asrHandle == 0L) return
        val path = if (enabled && repository.paraFile().exists()) repository.paraFile().absolutePath else null
        paraActive = TinyAsrNative.nativeSetParaFile(asrHandle, path) && path != null
    }

    suspend fun startLiveSession(langCode: String, settings: EngineSettings): String =
        withContext(nativeDispatcher) {
            require(asrHandle != 0L) { "No ASR model loaded" }
            closeLiveSessionInternal()
            currentSessionHandle = TinyAsrNative.nativeSessionNew(
                asrHandle,
                langCode,
                settings.beamWidth,
                settings.lowCpuMode
            )
            val ctx = settings.contextBiasing
            if (ctx.isActive) {
                TinyAsrNative.nativeSessionSetContext(
                    currentSessionHandle,
                    ctx.title.ifBlank { null },
                    ctx.description.ifBlank { null },
                    ctx.caption.ifBlank { null },
                    ctx.score
                )
            }
            TinyAsrNative.nativeSessionLang(currentSessionHandle)
        }

    suspend fun pushLiveAudio(pcm: FloatArray): List<AsrEvent> = withContext(nativeDispatcher) {
        if (currentSessionHandle == 0L) return@withContext emptyList()
        val json = TinyAsrNative.nativeSessionPush(currentSessionHandle, pcm, pcm.size)
        AsrJsonParser.parseEvents(json)
    }

    suspend fun finishLiveSession(): List<AsrEvent> = withContext(nativeDispatcher) {
        if (currentSessionHandle == 0L) return@withContext emptyList()
        val json = TinyAsrNative.nativeSessionFinish(currentSessionHandle)
        closeLiveSessionInternal()
        AsrJsonParser.parseEvents(json)
    }

    suspend fun cancelLiveSession() = withContext(nativeDispatcher) {
        closeLiveSessionInternal()
    }

    private fun closeLiveSessionInternal() {
        if (currentSessionHandle != 0L) {
            TinyAsrNative.nativeSessionFree(currentSessionHandle)
            currentSessionHandle = 0L
        }
    }

    suspend fun detectLanguageForCandidates(
        pcm: FloatArray,
        candidates: List<String>
    ): Pair<String, Float>? = withContext(nativeDispatcher) {
        if (lidHandle == 0L || pcm.isEmpty()) return@withContext null
        val candStr = if (candidates.isEmpty()) null else candidates.joinToString(",")
        val raw = TinyAsrNative.nativeLidDetect(lidHandle, pcm, candStr) ?: return@withContext null
        val sep = raw.lastIndexOf('|')
        if (sep <= 0) return@withContext null
        val code = raw.substring(0, sep)
        val prob = raw.substring(sep + 1).toFloatOrNull() ?: 0f
        code to prob
    }

    suspend fun runLidLab(
        pcm: FloatArray,
        exactMode: Boolean,
        restrictCandidates: List<String>?
    ): LidResult = withContext(nativeDispatcher) {
        require(lidHandle != 0L) { "TinyLID model is not loaded" }
        val totalAudioSec = pcm.size / AudioPipeline.SAMPLE_RATE.toFloat()
        val t0 = System.nanoTime()

        val speechOnly = TinyAsrNative.nativeLidExtractSpeech(lidHandle, pcm)
        val speechAudioSec = speechOnly.size / AudioPipeline.SAMPLE_RATE.toFloat()
        val targetPcm = if (speechOnly.size >= 1600) speechOnly else pcm

        val restrictStr = restrictCandidates?.takeIf { it.isNotEmpty() }?.joinToString(",")
        val probs = TinyAsrNative.nativeLidPredict(
            lidHandle,
            targetPcm,
            AudioPipeline.SAMPLE_RATE,
            exactMode,
            restrictStr
        )
        val elapsedMs = (System.nanoTime() - t0) / 1_000_000L

        val preds = probs.indices
            .mapNotNull { i ->
                val code = lidLangs.getOrNull(i) ?: return@mapNotNull null
                val p = probs[i]
                if (p <= 0.0001f) null
                else LidPrediction(code, ModelCatalog.languageName(code), p)
            }
            .sortedByDescending { it.probability }
            .take(8)

        LidResult(
            predictions = preds,
            totalAudioSec = totalAudioSec,
            speechAudioSec = speechAudioSec,
            inferenceMs = elapsedMs,
            exactMode = exactMode,
            restrictedToInstalled = !restrictStr.isNullOrEmpty()
        )
    }

    suspend fun transcribeFile(
        fileName: String,
        pcm: FloatArray,
        langCode: String,
        detectedByLid: Boolean,
        lidConfidence: Float?,
        settings: EngineSettings,
        onProgress: (progress: Float, positionSec: Float, partialWords: List<WordToken>) -> Unit
    ): FileBenchmarkResult = withContext(nativeDispatcher) {
        require(asrHandle != 0L) { "No ASR model loaded" }
        val t0 = System.nanoTime()
        val fHandle = TinyAsrNative.nativeFileNew(asrHandle, langCode, settings.beamWidth)
        try {
            val ctx = settings.contextBiasing
            if (ctx.isActive) {
                TinyAsrNative.nativeFileSetContext(
                    fHandle,
                    ctx.title.ifBlank { null },
                    ctx.description.ifBlank { null },
                    ctx.caption.ifBlank { null },
                    ctx.score
                )
            }

            val allWords = mutableListOf<WordToken>()
            val chunkSamples = AudioPipeline.SAMPLE_RATE * 2 // push 2 seconds per iteration
            var offset = 0
            while (offset < pcm.size) {
                val len = minOf(chunkSamples, pcm.size - offset)
                TinyAsrNative.nativeFilePush(fHandle, pcm, offset, len)
                offset += len
                while (true) {
                    val piece = TinyAsrNative.nativeFileNext(fHandle) ?: break
                    val parsed = AsrJsonParser.parseWordListJson(piece)
                    if (parsed.isNotEmpty()) {
                        allWords += parsed
                    }
                }
                val progress = TinyAsrNative.nativeFileProgress(fHandle).coerceIn(0f, 1f)
                val pos = TinyAsrNative.nativeFilePosition(fHandle).coerceAtLeast(0f)
                onProgress(progress, pos, allWords.toList())
            }

            TinyAsrNative.nativeFileFinish(fHandle)
            while (true) {
                val piece = TinyAsrNative.nativeFileNext(fHandle) ?: break
                val parsed = AsrJsonParser.parseWordListJson(piece)
                if (parsed.isNotEmpty()) {
                    allWords += parsed
                }
            }
            val elapsedSec = (System.nanoTime() - t0) / 1e9f
            val durationSec = pcm.size / AudioPipeline.SAMPLE_RATE.toFloat()
            onProgress(1f, durationSec, allWords.toList())

            FileBenchmarkResult(
                fileName = fileName,
                languageCode = langCode,
                detectedByLid = detectedByLid,
                lidConfidence = lidConfidence,
                words = allWords,
                formattedText = AsrJsonParser.formatWords(allWords),
                audioDurationSec = durationSec,
                decodeTimeSec = elapsedSec,
                beamWidth = settings.beamWidth,
                paragraphingEnabled = paraActive
            )
        } finally {
            TinyAsrNative.nativeFileFree(fHandle)
        }
    }

    suspend fun transcribeFileWav(
        fileName: String,
        wavFile: File,
        langCode: String,
        detectedByLid: Boolean,
        lidConfidence: Float?,
        settings: EngineSettings,
        onProgress: (progress: Float, positionSec: Float, partialWords: List<WordToken>) -> Unit
    ): FileBenchmarkResult = withContext(nativeDispatcher) {
        require(asrHandle != 0L) { "No ASR model loaded" }
        val t0 = System.nanoTime()
        val fHandle = TinyAsrNative.nativeFileNew(asrHandle, langCode, settings.beamWidth)
        try {
            val ctx = settings.contextBiasing
            if (ctx.isActive) {
                TinyAsrNative.nativeFileSetContext(
                    fHandle,
                    ctx.title.ifBlank { null },
                    ctx.description.ifBlank { null },
                    ctx.caption.ifBlank { null },
                    ctx.score
                )
            }

            val totalFrames = ((wavFile.length() - 44L).coerceAtLeast(0L) / 2L).toInt()
            val durationSec = totalFrames / AudioPipeline.SAMPLE_RATE.toFloat()
            val allWords = mutableListOf<WordToken>()
            val readBuf = ByteArray(64 * 1024)
            var framesDone = 0
            FileInputStream(wavFile).use { input ->
                var skipped = 0L
                while (skipped < 44L) {
                    val n = input.skip(44L - skipped)
                    if (n <= 0L) break
                    skipped += n
                }
                while (framesDone < totalFrames) {
                    val want = minOf(readBuf.size, (totalFrames - framesDone) * 2)
                    var got = 0
                    while (got < want) {
                        val n = input.read(readBuf, got, want - got)
                        if (n <= 0) break
                        got += n
                    }
                    if (got < 2) break
                    val frames = got / 2
                    val chunk = FloatArray(frames)
                    for (i in 0 until frames) {
                        val v = (readBuf[2 * i].toInt() and 0xFF) or (readBuf[2 * i + 1].toInt() shl 8)
                        chunk[i] = v.toShort() / 32768f
                    }
                    TinyAsrNative.nativeFilePush(fHandle, chunk, 0, frames)
                    framesDone += frames
                    while (true) {
                        val piece = TinyAsrNative.nativeFileNext(fHandle) ?: break
                        val parsed = AsrJsonParser.parseWordListJson(piece)
                        if (parsed.isNotEmpty()) allWords += parsed
                    }
                    val progress = if (totalFrames > 0) framesDone.toFloat() / totalFrames else 0f
                    onProgress(
                        progress.coerceIn(0f, 1f),
                        framesDone / AudioPipeline.SAMPLE_RATE.toFloat(),
                        allWords.toList()
                    )
                }
            }
            TinyAsrNative.nativeFileFinish(fHandle)
            while (true) {
                val piece = TinyAsrNative.nativeFileNext(fHandle) ?: break
                val parsed = AsrJsonParser.parseWordListJson(piece)
                if (parsed.isNotEmpty()) allWords += parsed
            }
            val elapsedSec = (System.nanoTime() - t0) / 1e9f
            onProgress(1f, durationSec, allWords.toList())

            FileBenchmarkResult(
                fileName = fileName,
                languageCode = langCode,
                detectedByLid = detectedByLid,
                lidConfidence = lidConfidence,
                words = allWords,
                formattedText = AsrJsonParser.formatWords(allWords),
                audioDurationSec = durationSec,
                decodeTimeSec = elapsedSec,
                beamWidth = settings.beamWidth,
                paragraphingEnabled = paraActive
            )
        } finally {
            TinyAsrNative.nativeFileFree(fHandle)
        }
    }

    private fun resolveThreads(requested: Int): Int {
        if (requested > 0) return requested.coerceIn(1, 8)
        if (bigCoreCount > 0) return bigCoreCount.coerceIn(1, 8)
        return Runtime.getRuntime().availableProcessors().coerceIn(1, 8)
    }

    fun release() {
        nativeDispatcher.executor.execute {
            closeLiveSessionInternal()
            if (asrHandle != 0L) {
                TinyAsrNative.nativeFreeModels(asrHandle)
                asrHandle = 0L
            }
            if (lidHandle != 0L) {
                TinyAsrNative.nativeLidFree(lidHandle)
                lidHandle = 0L
            }
        }
        nativeDispatcher.close()
    }
}
