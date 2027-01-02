package com.nuvio.app.features.media

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.ContentValues
import android.content.Context
import android.content.pm.ServiceInfo
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaMuxer
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.ForegroundInfo
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.nuvio.app.R
import com.nuvio.app.core.ui.NuvioToastController
import com.nuvio.mobilemedia.MobileMedia
import com.nuvio.mobilemedia.youtube.VideoDownloadRefused
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.nio.ByteBuffer
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import nuvio.composeapp.generated.resources.Res
import nuvio.composeapp.generated.resources.video_download_channel
import nuvio.composeapp.generated.resources.video_download_done
import nuvio.composeapp.generated.resources.video_download_failed
import org.jetbrains.compose.resources.getString

private const val CHANNEL = "video_saves"
private const val CHUNK = 5L * 1024 * 1024
private const val MAX_LINES = 1080

/** Saves a YouTube video: picture and sound come apart, and are joined into one MP4 in Movies/Aluvio. */
internal class VideoSaveWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result = withContext(Dispatchers.IO) {
        val videoId = inputData.getString("id") ?: return@withContext Result.failure()
        val title = inputData.getString("title").orEmpty().ifBlank { videoId }
        val notificationId = videoId.hashCode()
        val folder = File(applicationContext.cacheDir, "video-save-$videoId").apply { mkdirs() }
        channel()
        try {
            setForeground(foreground(notificationId, title, 0))
            val links = MobileMedia.videoDownload(applicationContext, inputData.getInt("profile", 0), videoId)
            val choice = links.choices.firstOrNull { it.height <= MAX_LINES } ?: links.choices.lastOrNull()
                ?: throw IOException("no links")
            val total = choice.videoBytes + choice.audioBytes
            var done = 0L
            var shown = 0
            suspend fun progress(bytes: Long) {
                done += bytes
                val percent = if (total > 0) (done * 100 / total).toInt().coerceAtMost(99) else 0
                if (percent >= shown + 5) {
                    shown = percent
                    setForeground(foreground(notificationId, title, percent))
                }
            }
            val picture = File(folder, "picture.mp4")
            val sound = File(folder, "sound.m4a")
            fetch(choice.videoUrl, choice.videoBytes, links.userAgent, picture) { progress(it) }
            fetch(choice.audioUrl, choice.audioBytes, links.userAgent, sound) { progress(it) }
            val joined = File(folder, "video.mp4")
            join(listOf(picture, sound), joined)
            publish(joined, title.replace(Regex("[\\\\/:*?\"<>|\\p{Cntrl}]"), " ").trim().take(80).ifBlank { videoId })
            finished(notificationId, title, getString(Res.string.video_download_done))
            Result.success()
        } catch (error: CancellationException) {
            throw error
        } catch (error: Exception) {
            // A cut connection is worth two more tries; a refusal by YouTube is not.
            if (error is IOException && error !is VideoDownloadRefused && runAttemptCount < 2) return@withContext Result.retry()
            finished(notificationId, title, getString(Res.string.video_download_failed))
            Result.failure()
        } finally {
            folder.deleteRecursively()
        }
    }

    /** In ranges: YouTube throttles a single long request. */
    private suspend fun fetch(url: String, size: Long, userAgent: String, into: File, progress: suspend (Long) -> Unit) {
        into.outputStream().use { output ->
            var from = 0L
            do {
                val connection = URL(url).openConnection() as HttpURLConnection
                try {
                    connection.connectTimeout = 20_000
                    connection.readTimeout = 30_000
                    connection.setRequestProperty("User-Agent", userAgent)
                    if (size > 0) connection.setRequestProperty("Range", "bytes=$from-${minOf(from + CHUNK, size) - 1}")
                    val status = connection.responseCode
                    // A server that ignores the range would be appended over and over.
                    if (status != (if (size > 0) 206 else 200)) throw IOException("HTTP $status")
                    val read = connection.inputStream.use { it.copyTo(output) }
                    if (read <= 0) throw IOException("empty answer")
                    from += read
                    progress(read)
                } finally {
                    connection.disconnect()
                }
                kotlin.coroutines.coroutineContext.ensureActive()
            } while (from < size)
        }
    }

    private fun join(parts: List<File>, into: File) {
        val muxer = MediaMuxer(into.path, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
        val extractors = parts.map { file -> MediaExtractor().apply { setDataSource(file.path); selectTrack(0) } }
        try {
            val tracks = extractors.map { muxer.addTrack(it.getTrackFormat(0)) }
            muxer.start()
            val buffer = ByteBuffer.allocate(8 * 1024 * 1024)
            val info = MediaCodec.BufferInfo()
            val open = extractors.indices.toMutableList()
            while (open.isNotEmpty()) {
                // Whichever is furthest behind goes next, so picture and sound stay interleaved.
                val index = open.minBy { extractors[it].sampleTime }
                val extractor = extractors[index]
                val size = extractor.readSampleData(buffer, 0)
                if (size < 0) {
                    open.remove(index)
                    continue
                }
                val key = if (extractor.sampleFlags and MediaExtractor.SAMPLE_FLAG_SYNC != 0) MediaCodec.BUFFER_FLAG_KEY_FRAME else 0
                info.set(0, size, extractor.sampleTime, key)
                muxer.writeSampleData(tracks[index], buffer, info)
                extractor.advance()
            }
            muxer.stop()
        } finally {
            extractors.forEach { it.release() }
            muxer.release()
        }
    }

    private fun publish(file: File, name: String) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
            // shortcut: before Android 10 it stays in the app's own folder; MediaStore paths need a permission there.
            file.copyTo(File(applicationContext.getExternalFilesDir(Environment.DIRECTORY_MOVIES), "$name.mp4"), overwrite = true)
            return
        }
        val resolver = applicationContext.contentResolver
        val values = ContentValues().apply {
            put(MediaStore.Video.Media.DISPLAY_NAME, "$name.mp4")
            put(MediaStore.Video.Media.MIME_TYPE, "video/mp4")
            put(MediaStore.Video.Media.RELATIVE_PATH, "${Environment.DIRECTORY_MOVIES}/Aluvio")
            put(MediaStore.Video.Media.IS_PENDING, 1)
        }
        val uri = resolver.insert(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, values) ?: throw IOException("no gallery")
        try {
            resolver.openOutputStream(uri)?.use { output -> file.inputStream().use { it.copyTo(output) } }
                ?: throw IOException("no output")
            resolver.update(uri, ContentValues().apply { put(MediaStore.Video.Media.IS_PENDING, 0) }, null, null)
        } catch (error: Exception) {
            resolver.delete(uri, null, null)
            throw error
        }
    }

    private suspend fun channel() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        NotificationManagerCompat.from(applicationContext).createNotificationChannel(
            NotificationChannel(CHANNEL, getString(Res.string.video_download_channel), NotificationManager.IMPORTANCE_LOW),
        )
    }

    private fun notification(title: String) = NotificationCompat.Builder(applicationContext, CHANNEL)
        .setSmallIcon(R.drawable.ic_notification_small)
        .setContentTitle(title)
        .setOnlyAlertOnce(true)

    private fun foreground(id: Int, title: String, percent: Int): ForegroundInfo {
        val built = notification(title).setOngoing(true).setProgress(100, percent, percent == 0).build()
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ForegroundInfo(id, built, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
        } else {
            ForegroundInfo(id, built)
        }
    }

    private fun finished(id: Int, title: String, text: String) {
        val notifications = NotificationManagerCompat.from(applicationContext)
        // Without the permission the app itself says how it ended.
        if (!notifications.areNotificationsEnabled()) return NuvioToastController.show("$title: $text")
        // Another id: the ongoing one is removed when the work ends.
        runCatching { notifications.notify(id + 1, notification(title).setContentText(text).build()) }
    }

    companion object {
        fun start(context: Context, profile: Int, videoId: String, title: String) {
            val request = OneTimeWorkRequestBuilder<VideoSaveWorker>()
                .setInputData(workDataOf("id" to videoId, "title" to title, "profile" to profile))
                // The "Only on Wi-Fi" switch of the other downloads.
                .setConstraints(
                    Constraints.Builder().setRequiredNetworkType(
                        if (MobileMedia.downloadsNeedWifi(context)) NetworkType.UNMETERED else NetworkType.CONNECTED,
                    ).build(),
                )
                .build()
            WorkManager.getInstance(context).enqueueUniqueWork("save-video-$videoId", ExistingWorkPolicy.KEEP, request)
        }
    }
}
