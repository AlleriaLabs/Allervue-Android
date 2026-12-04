package com.allerix.app

import android.app.DownloadManager
import android.content.Context
import android.os.Environment
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import java.io.IOException
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.concurrent.TimeUnit
import java.io.FileOutputStream
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import java.io.File

@Serializable
data class DownloadedSubtitle(
    val file: String, val language: String = "", val title: String = "", val codec: String = "", val isDefault: Boolean = false
)

@Serializable
data class DownloadRec(
    val id: String, val title: String, val file: String, val dmId: Long, val runtimeTicks: Long = 0L,
    val cover: String = "", val subtitles: List<DownloadedSubtitle> = emptyList(),
    val status: Int = DownloadManager.STATUS_PENDING, val downloadedBytes: Long = 0L,
    val totalBytes: Long = 0L, val failureReason: Int = 0
)

data class DlState(val status: Int, val done: Long, val total: Long, val reason: Int = 0)

/** Private, in-app offline downloads with persisted byte progress. No system download notification is created. */
object Downloads {
    private val json = Json { ignoreUnknownKeys = true }
    private val ser = ListSerializer(DownloadRec.serializer())
    private val client = OkHttpClient.Builder().readTimeout(0, TimeUnit.MILLISECONDS).build()

    // App-specific storage requires no storage or notification permission.
    fun requiredPermissions(): List<String> = emptyList()

    fun reasonText(reason: Int): String = when (reason) {
        in 100..599 -> "server said HTTP $reason"
        1001 -> "can't write the file (storage)"
        1002 -> "unexpected server response"
        1004 -> "connection error while downloading"
        1005 -> "too many redirects"
        1006 -> "not enough storage space"
        1007 -> "storage not available"
        1008 -> "can't resume"
        1009 -> "file already exists"
        else -> "code $reason"
    }

    private fun prefs(ctx: Context) = ctx.getSharedPreferences("downloads", Context.MODE_PRIVATE)

    fun list(ctx: Context): List<DownloadRec> = runCatching {
        json.decodeFromString(ser, prefs(ctx).getString("list", "[]") ?: "[]")
    }.getOrDefault(emptyList())

    private fun save(ctx: Context, l: List<DownloadRec>) {
        prefs(ctx).edit().putString("list", json.encodeToString(ser, l)).apply()
    }

    fun state(ctx: Context, rec: DownloadRec): DlState {
        // Keep records created by older app versions readable.
        if (rec.dmId > 0L) {
            val dm = ctx.getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager
            val c = runCatching { dm.query(DownloadManager.Query().setFilterById(rec.dmId)) }.getOrNull()
            c?.use {
                if (it.moveToFirst()) return DlState(
                    it.getInt(it.getColumnIndexOrThrow(DownloadManager.COLUMN_STATUS)),
                    it.getLong(it.getColumnIndexOrThrow(DownloadManager.COLUMN_BYTES_DOWNLOADED_SO_FAR)),
                    it.getLong(it.getColumnIndexOrThrow(DownloadManager.COLUMN_TOTAL_SIZE_BYTES)),
                    it.getInt(it.getColumnIndexOrThrow(DownloadManager.COLUMN_REASON))
                )
            }
            val legacyFile = File(rec.file)
            return if (legacyFile.exists() && legacyFile.length() > 0L)
                DlState(DownloadManager.STATUS_SUCCESSFUL, legacyFile.length(), legacyFile.length())
            else DlState(DownloadManager.STATUS_FAILED, 0L, 0L, 1004)
        }
        val f = File(rec.file)
        if (rec.status == DownloadManager.STATUS_SUCCESSFUL && f.exists()) {
            return DlState(DownloadManager.STATUS_SUCCESSFUL, f.length(), f.length())
        }
        return DlState(rec.status, rec.downloadedBytes, rec.totalBytes, rec.failureReason)
    }

    fun subtitles(ctx: Context, id: String): List<DownloadedSubtitle> =
        list(ctx).firstOrNull { it.id == id }?.subtitles.orEmpty().filter { File(it.file).exists() }

    private fun subtitleExtension(codec: String?): String = when (codec?.lowercase()) {
        "ass", "ssa" -> "ass"
        "webvtt", "vtt" -> "vtt"
        else -> "srt"
    }

    private fun saveSubtitleList(ctx: Context, id: String, subtitles: List<DownloadedSubtitle>) {
        save(ctx, list(ctx).map { if (it.id == id) it.copy(subtitles = subtitles) else it })
    }

    fun remove(ctx: Context, rec: DownloadRec) {
        WorkManager.getInstance(ctx).cancelUniqueWork(workName(rec.id))
        if (rec.dmId > 0L) {
            val dm = ctx.getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager
            runCatching { dm.remove(rec.dmId) }
        }
        runCatching { File(rec.file).delete() }
        runCatching { File(rec.file + ".part").delete() }
        rec.subtitles.forEach { runCatching { File(it.file).delete() } }
        runCatching { coverFile(ctx, rec.id).delete() }
        ctx.getSharedPreferences("offline_pos", Context.MODE_PRIVATE).edit().remove("pos_${rec.id}").apply()
        save(ctx, list(ctx).filter { it.id != rec.id })
    }

    // ---- cover images are saved locally so they show even without internet
    private fun coverFile(ctx: Context, id: String): File {
        val dir = File(ctx.filesDir, "covers")
        dir.mkdirs()
        return File(dir, "$id.jpg")
    }

    private suspend fun saveCover(ctx: Context, item: Item): String {
        return try {
            val bytes = Api.fetchBytes(Api.landscape(item))
            if (bytes.isEmpty()) "" else {
                val f = coverFile(ctx, item.id)
                f.writeBytes(bytes)
                f.absolutePath
            }
        } catch (e: Exception) { "" }
    }

    /** Fetches covers for downloads that don't have one yet (e.g. made before covers were saved). */
    suspend fun ensureCovers(ctx: Context): Boolean {
        val current = list(ctx)
        var changed = false
        val updated = current.map { r ->
            if (r.cover.isNotEmpty() && File(r.cover).exists()) r else {
                val c = try { saveCover(ctx, Api.item(r.id)) } catch (e: Exception) { "" }
                if (c.isNotEmpty()) { changed = true; r.copy(cover = c) } else r
            }
        }
        if (changed) save(ctx, updated)
        return changed
    }

    // ---- where you left off in a downloaded video (works without internet)
    fun position(ctx: Context, id: String): Long =
        ctx.getSharedPreferences("offline_pos", Context.MODE_PRIVATE).getLong("pos_$id", 0L)

    fun savePosition(ctx: Context, id: String, posMs: Long, durMs: Long) {
        val e = ctx.getSharedPreferences("offline_pos", Context.MODE_PRIVATE).edit()
        if (durMs > 0 && posMs > durMs - 30_000) e.remove("pos_$id")
        else if (posMs >= 5_000) e.putLong("pos_$id", posMs)
        e.apply()
    }

    private fun workName(id: String) = "allervue-offline-$id"

    /** Queue a persistent private download; WorkManager survives process death and applies network constraints. */
    suspend fun start(ctx: Context, item: Item): String {
        try {
            val existing = list(ctx).firstOrNull { it.id == item.id }
            if (existing != null) {
                val current = state(ctx, existing)
                if (current.status == DownloadManager.STATUS_SUCCESSFUL) return "Already downloaded"
                if (existing.dmId == 0L &&
                    (current.status == DownloadManager.STATUS_PENDING || current.status == DownloadManager.STATUS_RUNNING)
                ) return "Download already in progress"
                // Stop any older system DownloadManager transfer and replace it with
                // the silent in-app downloader so no system notification is posted.
                remove(ctx, existing)
            }
            val full = Api.item(item.id)
            val source = full.mediaSources?.firstOrNull() ?: return "No downloadable media source found"
            val container = source.container ?: "mkv"
            val ext = when {
                container.contains("mp4", true) -> "mp4"
                container.contains("matroska", true) || container.contains("mkv", true) -> "mkv"
                container.contains("webm", true) -> "webm"
                else -> container.substringBefore(',').ifBlank { "mkv" }
            }
            val title = (item.seriesName?.plus(" · ") ?: "") + item.name
            val dir = ctx.getExternalFilesDir(Environment.DIRECTORY_MOVIES) ?: return "Storage unavailable"
            if (!dir.exists()) dir.mkdirs()
            val target = File(dir, "allerix_" + item.id + "." + ext)
            val rec = DownloadRec(
                id = item.id, title = title, file = target.absolutePath, dmId = 0L,
                runtimeTicks = full.runTimeTicks ?: item.runTimeTicks ?: 0L,
                status = DownloadManager.STATUS_PENDING
            )
            save(ctx, list(ctx).filterNot { it.id == item.id } + rec)
            val wifiOnly = prefs(ctx).getBoolean("wifi_only", true)
            val constraints = Constraints.Builder()
                .setRequiredNetworkType(if (wifiOnly) NetworkType.UNMETERED else NetworkType.CONNECTED)
                .build()
            val request = OneTimeWorkRequestBuilder<AllervueOfflineDownloadWorker>()
                .setInputData(workDataOf(AllervueOfflineDownloadWorker.ITEM_ID to item.id))
                .setConstraints(constraints)
                .setBackoffCriteria(androidx.work.BackoffPolicy.EXPONENTIAL, 30, TimeUnit.SECONDS)
                .addTag(workName(item.id))
                .build()
            WorkManager.getInstance(ctx).enqueueUniqueWork(
                workName(item.id), ExistingWorkPolicy.REPLACE, request
            )
            return "Download started"
        } catch (e: Exception) {
            return "Couldn't start download (" + e.message + ")"
        }
    }

    private fun update(ctx: Context, id: String, transform: (DownloadRec) -> DownloadRec) {
        synchronized(this) {
            save(ctx, list(ctx).map { if (it.id == id) transform(it) else it })
        }
    }

    internal suspend fun performQueuedDownload(ctx: Context, id: String) {
        val rec = list(ctx).firstOrNull { it.id == id } ?: throw IllegalStateException("Download record not found")
        Api.load(ctx)
        val full = Api.item(id)
        downloadMedia(ctx, rec)
        if (list(ctx).firstOrNull { it.id == id }?.status == DownloadManager.STATUS_SUCCESSFUL) {
            runCatching { saveSubtitles(ctx, full) }
            runCatching { saveCover(ctx, full) }.getOrNull()?.takeIf { it.isNotEmpty() }?.let { cover ->
                update(ctx, id) { it.copy(cover = cover) }
            }
        }
    }

    private suspend fun downloadMedia(ctx: Context, rec: DownloadRec) {
        val part = File(rec.file + ".part")
        val target = File(rec.file)
        try {
            update(ctx, rec.id) { it.copy(status = DownloadManager.STATUS_RUNNING, failureReason = 0) }
            val url = Api.base + "/Items/" + rec.id + "/Download?api_key=" + Api.token
            val auth = Api.authHeader()
            val request = Request.Builder().url(url)
                .header("Authorization", auth)
                .header("X-Emby-Authorization", auth)
                .build()
            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    if (response.code == 408 || response.code == 429 || response.code >= 500) {
                        throw IOException("Temporary server response HTTP ${response.code}")
                    }
                    throw IllegalStateException("HTTP " + response.code)
                }
                val body = response.body ?: throw IllegalStateException("Empty server response")
                val total = body.contentLength().coerceAtLeast(0L)
                update(ctx, rec.id) { it.copy(totalBytes = total, status = DownloadManager.STATUS_RUNNING) }
                part.parentFile?.mkdirs()
                body.byteStream().use { input ->
                    FileOutputStream(part).use { output ->
                        val buffer = ByteArray(128 * 1024)
                        var done = 0L
                        var lastSaved = 0L
                        while (true) {
                            val count = input.read(buffer)
                            if (count < 0) break
                            output.write(buffer, 0, count)
                            done += count
                            if (done - lastSaved >= 512 * 1024L) {
                                val progress = done
                                update(ctx, rec.id) { it.copy(downloadedBytes = progress, totalBytes = total, status = DownloadManager.STATUS_RUNNING) }
                                lastSaved = done
                            }
                        }
                        output.flush()
                        val progress = done
                        update(ctx, rec.id) { it.copy(downloadedBytes = progress, totalBytes = total, status = DownloadManager.STATUS_RUNNING) }
                    }
                }
            }
            if (target.exists()) target.delete()
            if (!part.renameTo(target)) {
                part.copyTo(target, overwrite = true)
                part.delete()
            }
            val length = target.length()
            update(ctx, rec.id) {
                it.copy(status = DownloadManager.STATUS_SUCCESSFUL, downloadedBytes = length,
                    totalBytes = length, failureReason = 0)
            }
        } catch (e: Exception) {
            runCatching { part.delete() }
            update(ctx, rec.id) {
                it.copy(status = DownloadManager.STATUS_FAILED, failureReason = 1004)
            }
            throw e
        }
    }

    private suspend fun saveSubtitles(ctx: Context, full: Item) {
        val source = full.mediaSources?.firstOrNull() ?: return
        val subtitleDir = File(ctx.filesDir, "download_subtitles").apply { mkdirs() }
        val savedSubs = ArrayList<DownloadedSubtitle>()
        source.streams?.filter { it.type == "Subtitle" && it.isText }?.forEach { stream ->
            runCatching {
                val ext = subtitleExtension(stream.codec)
                val bytes = Api.fetchBytes(Api.subtitleUrl(full.id, source.id, stream.index, ext))
                val text = Api.decodeText(bytes)
                if (bytes.isNotEmpty() && SubParser.parse(text) != null) {
                    val sidecar = File(subtitleDir, full.id + "_" + stream.index + "." + ext)
                    sidecar.writeBytes(bytes)
                    savedSubs += DownloadedSubtitle(
                        sidecar.absolutePath, stream.language.orEmpty(),
                        stream.title ?: stream.language ?: "Subtitle", stream.codec.orEmpty(), stream.isDefault
                    )
                }
            }
        }
        update(ctx, full.id) { it.copy(subtitles = savedSubs) }
    }
}


/** Persistent background worker for offline media. It reloads the signed-in session after process recreation. */
class AllervueOfflineDownloadWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {
    override suspend fun doWork(): Result {
        val itemId = inputData.getString(ITEM_ID) ?: return Result.failure()
        return try {
            Downloads.performQueuedDownload(applicationContext, itemId)
            Result.success()
        } catch (error: IOException) {
            if (runAttemptCount < 5) Result.retry() else Result.failure()
        } catch (error: Exception) {
            Result.failure()
        }
    }

    companion object {
        const val ITEM_ID = "allervue_item_id"
    }
}
