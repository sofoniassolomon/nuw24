package et.digihealth.app

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.MediaStore
import android.webkit.CookieManager
import android.webkit.MimeTypeMap
import android.webkit.URLUtil
import android.webkit.ValueCallback
import android.webkit.WebChromeClient
import android.widget.Toast
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

/** Picks files for <input type="file"> (gallery, documents, or a new photo) and hands the result back to the web page. */
class FileChooser(private val ctx: Context) {
    private var callback: ValueCallback<Array<Uri>>? = null
    private var cameraFile: File? = null
    private var cameraUri: Uri? = null

    /** Returns the intent to launch, or null if nothing can be shown (the page's callback is then cancelled). */
    fun start(cb: ValueCallback<Array<Uri>>, params: WebChromeClient.FileChooserParams): Intent? {
        callback?.onReceiveValue(null)
        callback = cb
        cameraFile = null
        cameraUri = null
        cleanOldFiles(File(ctx.cacheDir, "uploads"))

        val tokens = (params.acceptTypes ?: emptyArray()).flatMap { it.split(',') }.map { it.trim().lowercase() }.filter { it.isNotEmpty() }
        val mimes = ArrayList<String>()
        var unknown = false
        for (t in tokens) {
            val m = when {
                t.contains('/') -> t
                t.startsWith(".") -> MimeTypeMap.getSingletonInstance().getMimeTypeFromExtension(t.substring(1))
                else -> null
            }
            if (m == null) unknown = true else if (m !in mimes) mimes.add(m)
        }
        val content = Intent(Intent.ACTION_GET_CONTENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE)
            // A type the phone does not know (such as .dcm for DICOM) means "show everything"; the server still checks the file.
            when {
                unknown || mimes.isEmpty() -> type = "*/*"
                mimes.size == 1 -> type = mimes[0]
                else -> {
                    type = "*/*"
                    putExtra(Intent.EXTRA_MIME_TYPES, mimes.toTypedArray())
                }
            }
            putExtra(Intent.EXTRA_ALLOW_MULTIPLE, params.mode == WebChromeClient.FileChooserParams.MODE_OPEN_MULTIPLE)
        }
        val wantsImages = tokens.isEmpty() || mimes.any { it.startsWith("image/") } || params.isCaptureEnabled
        val initial = ArrayList<Intent>()
        if (wantsImages) cameraIntent()?.let { initial.add(it) }
        return Intent.createChooser(content, ctx.getString(R.string.choose_file)).apply {
            if (initial.isNotEmpty()) putExtra(Intent.EXTRA_INITIAL_INTENTS, initial.toTypedArray())
        }
    }

    private fun cameraIntent(): Intent? {
        val camera = Intent(MediaStore.ACTION_IMAGE_CAPTURE)
        if (camera.resolveActivity(ctx.packageManager) == null) return null
        return try {
            val dir = File(ctx.cacheDir, "uploads").apply { mkdirs() }
            val file = File.createTempFile("photo_", ".jpg", dir)
            val uri = FileProvider.getUriForFile(ctx, "${ctx.packageName}.files", file)
            cameraFile = file
            cameraUri = uri
            camera.putExtra(MediaStore.EXTRA_OUTPUT, uri)
            camera.addFlags(Intent.FLAG_GRANT_WRITE_URI_PERMISSION or Intent.FLAG_GRANT_READ_URI_PERMISSION)
            camera
        } catch (e: Exception) {
            null
        }
    }

    fun cancel() {
        callback?.onReceiveValue(null)
        callback = null
    }

    fun onResult(resultCode: Int, data: Intent?) {
        val cb = callback ?: return
        callback = null
        var result: Array<Uri>? = null
        if (resultCode == Activity.RESULT_OK) {
            val clip = data?.clipData
            val single = data?.data
            val photo = cameraFile
            val photoUri = cameraUri
            if (clip != null && clip.itemCount > 0) {
                result = Array(clip.itemCount) { clip.getItemAt(it).uri }
            } else if (single != null) {
                result = arrayOf(single)
            } else if (photo != null && photoUri != null && photo.length() > 0) {
                result = arrayOf(photoUri)
            }
        }
        cb.onReceiveValue(result)
        cameraFile = null
        cameraUri = null
    }
}

private fun cleanOldFiles(dir: File, maxAgeMs: Long = 60 * 60 * 1000L) {
    val cutoff = System.currentTimeMillis() - maxAgeMs
    dir.listFiles()?.forEach { if (it.lastModified() < cutoff) it.delete() }
}

/** Downloads a file the website sends (a PDF, a data export, a DICOM image) and offers it to a viewer app. Files are temporary. */
object Downloader {
    suspend fun fetchAndOpen(ctx: Context, url: String, userAgent: String, disposition: String?, mime: String?) {
        Toast.makeText(ctx, R.string.downloading, Toast.LENGTH_SHORT).show()
        val result = withContext(Dispatchers.IO) { download(ctx, url, userAgent, disposition, mime) }
        if (result == null) {
            Toast.makeText(ctx, R.string.download_failed, Toast.LENGTH_LONG).show()
            return
        }
        val (file, type) = result
        val uri = FileProvider.getUriForFile(ctx, "${ctx.packageName}.files", file)
        val view = Intent(Intent.ACTION_VIEW).setDataAndType(uri, type).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        try {
            ctx.startActivity(Intent.createChooser(view, ctx.getString(R.string.open_file)).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION))
        } catch (e: ActivityNotFoundException) {
            val send = Intent(Intent.ACTION_SEND).setType(type).putExtra(Intent.EXTRA_STREAM, uri).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            try {
                ctx.startActivity(Intent.createChooser(send, file.name))
            } catch (e2: ActivityNotFoundException) {
                Toast.makeText(ctx, R.string.cannot_open_link, Toast.LENGTH_LONG).show()
            }
        }
    }

    private fun download(ctx: Context, url: String, userAgent: String, disposition: String?, mime: String?): Pair<File, String>? {
        var conn: HttpURLConnection? = null
        return try {
            val dir = File(ctx.cacheDir, "downloads").apply { mkdirs() }
            cleanOldFiles(dir)
            conn = URL(url).openConnection() as HttpURLConnection
            conn.connectTimeout = 15_000
            conn.readTimeout = 60_000
            conn.setRequestProperty("User-Agent", userAgent)
            CookieManager.getInstance().getCookie(url)?.let { conn.setRequestProperty("Cookie", it) }
            if (conn.responseCode !in 200..299) return null
            val serverType = conn.contentType?.substringBefore(';')?.trim()
            val name = URLUtil.guessFileName(url, disposition, mime ?: serverType).replace(Regex("[^A-Za-z0-9._-]"), "_")
            val file = File(dir, name)
            conn.inputStream.use { input -> file.outputStream().use { out -> input.copyTo(out) } }
            var type = mime ?: serverType ?: "application/octet-stream"
            if (type == "application/octet-stream") {
                MimeTypeMap.getSingletonInstance().getMimeTypeFromExtension(file.extension.lowercase())?.let { type = it }
            }
            file to type
        } catch (e: Exception) {
            null
        } finally {
            conn?.disconnect()
        }
    }
}
