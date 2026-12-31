package com.tinyasr.lab.engine

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID

data class VoiceNote(
    val id: String,
    val title: String,
    val createdAtMs: Long,
    val languageCode: String,
    val audioDurationSec: Float,
    val sourceType: String, // "LIVE" or "FILE"
    val sourceFileName: String? = null,
    val realtimeFactor: Float? = null,
    val beamWidth: Int = 4,
    val formattedText: String,
    val words: List<WordToken>,
    val audioFilePath: String? = null,
    val sourceTimestampMs: Long = createdAtMs
)

class NotesRepository(context: Context) {
    private val notesDir = File(context.filesDir, "notes").apply { mkdirs() }

    fun audioFileFor(id: String): File = File(notesDir, "$id.wav")
    private fun metaFileFor(id: String): File = File(notesDir, "$id.json")

    suspend fun loadAll(): List<VoiceNote> = withContext(Dispatchers.IO) {
        val files = notesDir.listFiles { _, name -> name.endsWith(".json") } ?: return@withContext emptyList()
        files.mapNotNull { file ->
            runCatching { parseNote(file) }.getOrNull()
        }.sortedByDescending { it.createdAtMs }
    }

    suspend fun saveNewNote(
        pcm: FloatArray?,
        languageCode: String,
        sourceType: String,
        sourceFileName: String? = null,
        realtimeFactor: Float? = null,
        beamWidth: Int = 4,
        words: List<WordToken>,
        customTitle: String? = null,
        sourceTimestampMs: Long? = null,
        audioWavFile: File? = null
    ): VoiceNote = withContext(Dispatchers.IO) {
        val id = UUID.randomUUID().toString()
        val now = System.currentTimeMillis()
        val formattedText = AsrJsonParser.formatWords(words).trim()
        val wavFrames = if (audioWavFile != null && audioWavFile.exists()) {
            ((audioWavFile.length() - 44L).coerceAtLeast(0L) / 2L)
        } else 0L
        val durationSec = when {
            wavFrames > 0L -> wavFrames / AudioPipeline.SAMPLE_RATE.toFloat()
            pcm != null && pcm.isNotEmpty() -> pcm.size / AudioPipeline.SAMPLE_RATE.toFloat()
            else -> words.maxOfOrNull { it.end } ?: 0f
        }

        val audioFile = when {
            audioWavFile != null && audioWavFile.exists() ->
                audioFileFor(id).also { audioWavFile.copyTo(it, overwrite = true) }
            pcm != null && pcm.isNotEmpty() ->
                audioFileFor(id).also { AudioPipeline.savePcmAsWav(it, pcm) }
            else -> null
        }

        val title = customTitle?.takeIf { it.isNotBlank() }
            ?: generateTitle(formattedText, sourceFileName, now)

        val note = VoiceNote(
            id = id,
            title = title,
            createdAtMs = now,
            languageCode = languageCode,
            audioDurationSec = durationSec,
            sourceType = sourceType,
            sourceFileName = sourceFileName,
            realtimeFactor = realtimeFactor,
            beamWidth = beamWidth,
            formattedText = formattedText,
            words = words,
            audioFilePath = audioFile?.absolutePath,
            sourceTimestampMs = sourceTimestampMs ?: now
        )
        writeNoteJson(note)
        note
    }

    suspend fun updateSourceTimestamp(note: VoiceNote, timeMs: Long) = withContext(Dispatchers.IO) {
        writeNoteJson(note.copy(sourceTimestampMs = timeMs))
    }

    suspend fun updateTitle(note: VoiceNote, newTitle: String): VoiceNote = withContext(Dispatchers.IO) {
        val updated = note.copy(title = newTitle.trim().ifBlank { note.title })
        writeNoteJson(updated)
        updated
    }

    suspend fun deleteNote(id: String) = withContext(Dispatchers.IO) {
        metaFileFor(id).delete()
        audioFileFor(id).delete()
    }

    private fun generateTitle(text: String, sourceFileName: String?, timestampMs: Long): String {
        if (!sourceFileName.isNullOrBlank()) {
            return sourceFileName.substringBeforeLast('.')
        }
        val firstLine = text.lineSequence().firstOrNull { it.isNotBlank() }?.trim().orEmpty()
        if (firstLine.isNotEmpty()) {
            val words = firstLine.split(Regex("\\s+")).take(7)
            val snippet = words.joinToString(" ").trimEnd('.', ',', ';', ':')
            return if (snippet.length > 48) snippet.take(45) + "…" else snippet
        }
        val fmt = SimpleDateFormat("MMM d, HH:mm", Locale.getDefault())
        return "Voice Note • ${fmt.format(Date(timestampMs))}"
    }

    private fun writeNoteJson(note: VoiceNote) {
        val obj = JSONObject().apply {
            put("id", note.id)
            put("title", note.title)
            put("createdAtMs", note.createdAtMs)
            put("sourceTimestampMs", note.sourceTimestampMs)
            put("languageCode", note.languageCode)
            put("audioDurationSec", note.audioDurationSec.toDouble())
            put("sourceType", note.sourceType)
            if (note.sourceFileName != null) put("sourceFileName", note.sourceFileName)
            if (note.realtimeFactor != null) put("realtimeFactor", note.realtimeFactor.toDouble())
            put("beamWidth", note.beamWidth)
            put("formattedText", note.formattedText)
            if (note.audioFilePath != null) put("audioFilePath", note.audioFilePath)
            val wArr = JSONArray()
            for (w in note.words) {
                wArr.put(
                    JSONObject().apply {
                        put("text", w.text)
                        put("start", w.start.toDouble())
                        put("end", w.end.toDouble())
                        if (w.join) put("join", true)
                    }
                )
            }
            put("words", wArr)
        }
        val dest = metaFileFor(note.id)
        val tmp = File(notesDir, "${note.id}.json.tmp")
        tmp.writeText(obj.toString())
        if (dest.exists()) dest.delete()
        tmp.renameTo(dest)
    }

    private fun parseNote(file: File): VoiceNote {
        val obj = JSONObject(file.readText())
        val wArr = obj.optJSONArray("words")
        val words = mutableListOf<WordToken>()
        if (wArr != null) {
            for (i in 0 until wArr.length()) {
                val w = wArr.optJSONObject(i) ?: continue
                words += WordToken(
                    text = w.optString("text", ""),
                    start = w.optDouble("start", 0.0).toFloat(),
                    end = w.optDouble("end", 0.0).toFloat(),
                    join = w.optBoolean("join", false)
                )
            }
        }
        val audioPath = obj.optString("audioFilePath", "").takeIf { it.isNotBlank() && File(it).exists() }
        val createdMs = obj.getLong("createdAtMs")
        val sourceName = obj.optString("sourceFileName", "").takeIf { it.isNotBlank() }
        val fileTs = timestampFromFileName(sourceName)
        val storedTs = if (obj.has("sourceTimestampMs")) {
            obj.optLong("sourceTimestampMs", createdMs)
        } else createdMs
        val sourceTs = fileTs ?: storedTs
        return VoiceNote(
            id = obj.getString("id"),
            title = obj.getString("title"),
            createdAtMs = createdMs,
            languageCode = obj.optString("languageCode", "en"),
            audioDurationSec = obj.optDouble("audioDurationSec", 0.0).toFloat(),
            sourceType = obj.optString("sourceType", "LIVE"),
            sourceFileName = sourceName,
            realtimeFactor = if (obj.has("realtimeFactor")) obj.optDouble("realtimeFactor").toFloat() else null,
            beamWidth = obj.optInt("beamWidth", 4),
            formattedText = obj.optString("formattedText", AsrJsonParser.formatWords(words)),
            words = words,
            audioFilePath = audioPath,
            sourceTimestampMs = sourceTs
        )
    }

    private fun timestampFromFileName(name: String?): Long? {
        if (name.isNullOrBlank()) return null
        val match = Regex("(20\\d{12})").find(name) ?: return null
        return runCatching {
            SimpleDateFormat("yyyyMMddHHmmss", Locale.US).parse(match.groupValues[1])?.time
        }.getOrNull()
    }
}
