package dev.moddeck.features.whatsapp

import android.app.DownloadManager
import android.content.Context
import android.net.Uri
import androidx.core.content.edit
import java.io.File

/**
 * Downloads the on-device model with Android's DownloadManager. It runs in the system, so it
 * needs no extra permission, keeps going when Moddeck is closed, shows its own progress
 * notification, resumes after a dropped connection and can wait for Wi-Fi.
 *
 * The file arrives as `<name>.download` in [ChatSummarizer.modelDir] and is renamed to the
 * model's name once complete, so the summarizer never sees a partial file.
 */
object ModelDownload {
    /** Gemma 4 E2B for LiteRT-LM: Apache 2.0, published without a sign-in. */
    const val URL = "https://huggingface.co/litert-community/gemma-4-E2B-it-litert-lm/resolve/main/gemma-4-E2B-it.litertlm"
    const val PAGE = "https://huggingface.co/litert-community/gemma-4-E2B-it-litert-lm"
    const val FILE = "gemma-4-E2B-it.litertlm"
    const val NAME = "Gemma 4 E2B"
    const val SOURCE = "Hugging Face · litert-community"
    /** The published size, used before the server reports one. */
    const val SIZE = 2_588_147_712L
    /** Room to leave free on top of the model. */
    private const val MARGIN = 300L * 1024 * 1024

    sealed interface State {
        data object None : State
        /** [waiting] says why it's paused, e.g. "Waiting for Wi-Fi". */
        data class Running(val done: Long, val total: Long, val waiting: String?) : State
        data class Ready(val file: File) : State
        data class Failed(val reason: String) : State
    }

    private fun prefs(context: Context) = context.getSharedPreferences("model_download", Context.MODE_PRIVATE)
    private fun manager(context: Context) = context.getSystemService(DownloadManager::class.java)
    private fun partial(context: Context) = File(ChatSummarizer.modelDir(context), "$FILE.download")

    fun wifiOnly(context: Context) = prefs(context).getBoolean("wifi_only", true)
    fun setWifiOnly(context: Context, on: Boolean) = prefs(context).edit { putBoolean("wifi_only", on) }

    /** Starts the download. Returns an error to show, or null. */
    fun start(context: Context): String? {
        val dir = ChatSummarizer.modelDir(context).apply { mkdirs() }
        if (dir.usableSpace < SIZE + MARGIN) {
            return "Not enough space: needs ${gb(SIZE + MARGIN)}, ${gb(dir.usableSpace)} free"
        }
        cancel(context)
        partial(context).delete()
        val request = DownloadManager.Request(Uri.parse(URL))
            .setTitle(NAME)
            .setDescription("Model for WhatsApp summaries")
            .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE)
            .setDestinationUri(Uri.fromFile(partial(context)))
            .setAllowedOverMetered(!wifiOnly(context))
            .setAllowedOverRoaming(false)
        val id = runCatching { manager(context).enqueue(request) }.getOrElse { return "Couldn't start the download: ${it.message}" }
        prefs(context).edit { putLong("id", id) }
        return null
    }

    /** Stops the download and deletes what came in so far. */
    fun cancel(context: Context) {
        val id = prefs(context).getLong("id", -1)
        if (id >= 0) runCatching { manager(context).remove(id) }
        prefs(context).edit { remove("id") }
        partial(context).delete()
    }

    /** Forgets a failed download so the card goes back to its first state. */
    fun dismiss(context: Context) = cancel(context)

    /** Where the download stands. Moves a finished download into place as a side effect. */
    fun state(context: Context): State {
        val id = prefs(context).getLong("id", -1)
        if (id < 0) return ChatSummarizer.modelFile(context)?.let { State.Ready(it) } ?: State.None
        val cursor = runCatching { manager(context).query(DownloadManager.Query().setFilterById(id)) }.getOrNull()
        cursor?.use { c ->
            if (!c.moveToFirst()) {
                prefs(context).edit { remove("id") }
                return ChatSummarizer.modelFile(context)?.let { State.Ready(it) } ?: State.None
            }
            val status = c.getInt(c.getColumnIndexOrThrow(DownloadManager.COLUMN_STATUS))
            val reason = c.getInt(c.getColumnIndexOrThrow(DownloadManager.COLUMN_REASON))
            val done = c.getLong(c.getColumnIndexOrThrow(DownloadManager.COLUMN_BYTES_DOWNLOADED_SO_FAR))
            val total = c.getLong(c.getColumnIndexOrThrow(DownloadManager.COLUMN_TOTAL_SIZE_BYTES)).takeIf { it > 0 } ?: SIZE
            return when (status) {
                DownloadManager.STATUS_SUCCESSFUL -> finish(context)
                DownloadManager.STATUS_FAILED -> State.Failed(failure(reason))
                DownloadManager.STATUS_PAUSED -> State.Running(done, total, paused(reason))
                else -> State.Running(done, total, null)
            }
        }
        return State.Failed("Couldn't read the download's progress")
    }

    /** Makes sure a download that finished while Moddeck was closed is moved into place. */
    fun settle(context: Context) {
        if (prefs(context).getLong("id", -1) >= 0) state(context)
    }

    private fun finish(context: Context): State {
        val dir = ChatSummarizer.modelDir(context)
        val part = partial(context)
        val target = File(dir, FILE)
        prefs(context).edit { remove("id") }
        if (!part.exists()) return ChatSummarizer.modelFile(context)?.let { State.Ready(it) } ?: State.Failed("The downloaded file is missing")
        target.delete()
        if (!part.renameTo(target)) return State.Failed("Couldn't move the model into place")
        // Each model takes gigabytes: keep only this one.
        dir.listFiles { f -> f != target && (f.name.endsWith(".litertlm") || f.name.endsWith(".part")) }?.forEach { it.delete() }
        return State.Ready(target)
    }

    private fun paused(reason: Int) = when (reason) {
        DownloadManager.PAUSED_QUEUED_FOR_WIFI -> "Waiting for Wi-Fi"
        DownloadManager.PAUSED_WAITING_FOR_NETWORK -> "Waiting for a connection"
        DownloadManager.PAUSED_WAITING_TO_RETRY -> "Connection dropped, retrying soon"
        else -> "Paused by Android"
    }

    private fun failure(reason: Int) = when (reason) {
        DownloadManager.ERROR_INSUFFICIENT_SPACE -> "Not enough space: needs ${gb(SIZE + MARGIN)}"
        DownloadManager.ERROR_CANNOT_RESUME -> "The download couldn't resume"
        DownloadManager.ERROR_HTTP_DATA_ERROR -> "The connection broke off"
        DownloadManager.ERROR_TOO_MANY_REDIRECTS, DownloadManager.ERROR_UNHANDLED_HTTP_CODE -> "Hugging Face didn't send the file"
        DownloadManager.ERROR_DEVICE_NOT_FOUND, DownloadManager.ERROR_FILE_ERROR -> "Couldn't write the file to storage"
        in 400..599 -> "Hugging Face answered $reason"
        else -> "The download failed"
    }

    fun gb(bytes: Long) = "%.1f GB".format(bytes / 1e9)
    fun gb2(bytes: Long) = "%.2f".format(bytes / 1e9)
}
