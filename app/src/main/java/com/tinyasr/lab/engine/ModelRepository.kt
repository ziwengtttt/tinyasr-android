package com.tinyasr.lab.engine

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext
import java.io.BufferedInputStream
import java.io.File
import java.io.FileOutputStream
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL
import java.util.zip.GZIPInputStream
import kotlin.coroutines.coroutineContext

class ModelRepository(private val context: Context) {

    private val modelsDir: File = File(context.filesDir, "models").apply { mkdirs() }

    fun vadFile(): File = File(modelsDir, ModelCatalog.VAD_FILE)
    fun lidFile(): File = File(modelsDir, ModelCatalog.LID_FILE)
    fun paraFile(): File = File(modelsDir, ModelCatalog.PARA_FILE)
    fun packFile(pack: ModelPack): File = File(modelsDir, pack.fileName)

    fun isPackInstalled(pack: ModelPack): Boolean {
        val f = packFile(pack)
        return f.exists() && f.length() > 1_000_000L
    }

    fun installedPackIds(): Set<String> =
        ModelCatalog.packs.filter { isPackInstalled(it) }.map { it.id }.toSet()

    fun totalStorageBytes(): Long =
        modelsDir.listFiles()?.sumOf { it.length() } ?: 0L

    fun areCoreAssetsReady(): Boolean =
        vadFile().let { it.exists() && it.length() > 100_000L } &&
            lidFile().let { it.exists() && it.length() > 500_000L } &&
            paraFile().let { it.exists() && it.length() > 100_000L } &&
            ModelCatalog.packs.first { it.bundled }.let { isPackInstalled(it) }

    suspend fun ensureCoreModelsExtracted(onStatus: (String) -> Unit) = withContext(Dispatchers.IO) {
        val bundledItems = listOf(
            "Silero VAD" to ModelCatalog.VAD_FILE,
            "TinyLID (78 languages)" to ModelCatalog.LID_FILE,
            "TinyPAR (paragraphing)" to ModelCatalog.PARA_FILE,
            "中文" to "zh.tzf"
        )
        for ((label, outName) in bundledItems) {
            val dest = File(modelsDir, outName)
            if (dest.exists() && dest.length() > 100_000L) continue
            onStatus("Preparing $label for offline use…")
            val assetStream = runCatching { context.assets.open("models/$outName") }
                .getOrElse { context.assets.open("models/$outName.gz") }
            assetStream.use { raw ->
                extractStreamToFile(raw, dest)
            }
        }
    }

    suspend fun downloadPack(
        pack: ModelPack,
        onProgress: (Float) -> Unit
    ): Result<File> = withContext(Dispatchers.IO) {
        val dest = packFile(pack)
        val tmpGz = File(modelsDir, "${pack.gzFileName}.part")
        try {
            val url = URL(pack.hfUrl)
            val conn = (url.openConnection() as HttpURLConnection).apply {
                connectTimeout = 20_000
                readTimeout = 30_000
                instanceFollowRedirects = true
                setRequestProperty("User-Agent", "TinyASRLab-Android/1.0")
            }
            conn.connect()
            if (conn.responseCode !in 200..299) {
                throw IllegalStateException("HTTP ${conn.responseCode} downloading ${pack.fileName}")
            }
            val total = conn.contentLengthLong.coerceAtLeast((pack.downloadSizeMiB * 1024 * 1024).toLong())
            conn.inputStream.use { input ->
                FileOutputStream(tmpGz).use { out ->
                    val buf = ByteArray(64 * 1024)
                    var readTotal = 0L
                    while (true) {
                        if (!coroutineContext.isActive) {
                            throw kotlinx.coroutines.CancellationException("Download cancelled")
                        }
                        val n = input.read(buf)
                        if (n <= 0) break
                        out.write(buf, 0, n)
                        readTotal += n
                        onProgress((readTotal.toFloat() / total.toFloat()).coerceIn(0f, 0.9f))
                    }
                }
            }
            conn.disconnect()

            onProgress(0.92f)
            tmpGz.inputStream().use { raw ->
                gunzipToFile(raw, dest)
            }
            tmpGz.delete()
            onProgress(1f)
            Result.success(dest)
        } catch (e: Exception) {
            tmpGz.delete()
            Result.failure(e)
        }
    }

    fun deletePack(pack: ModelPack): Boolean {
        if (pack.bundled) return false
        return packFile(pack).delete()
    }

    private fun extractStreamToFile(rawStream: InputStream, dest: File) {
        val pb = java.io.PushbackInputStream(BufferedInputStream(rawStream, 64 * 1024), 2)
        val header = ByteArray(2)
        val read = pb.read(header)
        if (read > 0) pb.unread(header, 0, read)
        val isGzip = read == 2 && header[0] == 0x1f.toByte() && header[1] == 0x8b.toByte()
        if (isGzip) {
            gunzipToFile(pb, dest)
            return
        }
        val tmp = File(dest.parentFile, "${dest.name}.tmp")
        try {
            FileOutputStream(tmp).use { out ->
                val buf = ByteArray(64 * 1024)
                while (true) {
                    val n = pb.read(buf)
                    if (n <= 0) break
                    out.write(buf, 0, n)
                }
            }
            if (dest.exists()) dest.delete()
            check(tmp.renameTo(dest)) { "Failed to finalize ${dest.name}" }
        } catch (e: Exception) {
            tmp.delete()
            throw e
        }
    }

    private fun gunzipToFile(rawStream: InputStream, dest: File) {
        val tmp = File(dest.parentFile, "${dest.name}.tmp")
        try {
            GZIPInputStream(BufferedInputStream(rawStream, 64 * 1024), 64 * 1024).use { gz ->
                FileOutputStream(tmp).use { out ->
                    val buf = ByteArray(64 * 1024)
                    while (true) {
                        val n = gz.read(buf)
                        if (n <= 0) break
                        out.write(buf, 0, n)
                    }
                }
            }
            if (dest.exists()) dest.delete()
            check(tmp.renameTo(dest)) { "Failed to finalize ${dest.name}" }
        } catch (e: Exception) {
            tmp.delete()
            throw e
        }
    }
}
