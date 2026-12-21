package softromeda.shaftoli

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.OpenableColumns
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.RequestBody.Companion.toRequestBody
import softromeda.shaftoli.api.Resume
import java.io.File
import java.io.IOException

/** Uploading a resume PDF from the phone, and opening someone's resume in a PDF viewer. */
object ResumeFiles {
    /** The backend's default limit. */
    const val MAX_BYTES = 5L * 1024 * 1024

    class TooLargeException : IOException()

    /** Reads the PDF the user picked and uploads it. */
    suspend fun upload(context: Context, uri: Uri): Resume {
        val resolver = context.contentResolver
        var name = "resume.pdf"
        var size = -1L
        resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE), null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) {
                cursor.getString(0)?.let { name = it }
                if (!cursor.isNull(1)) size = cursor.getLong(1)
            }
        }
        if (size > MAX_BYTES) throw TooLargeException()
        val bytes = withContext(Dispatchers.IO) {
            resolver.openInputStream(uri)?.use { it.readBytes() } ?: throw IOException("Cannot read $uri")
        }
        if (bytes.size > MAX_BYTES) throw TooLargeException()
        return context.api.uploadResume(name, bytes.toRequestBody("application/pdf".toMediaType()))
    }

    /** Downloads a user's resume to the app's cache and opens it in the phone's PDF viewer. */
    suspend fun open(context: Context, userId: Long, fileName: String) {
        val dir = File(context.cacheDir, "resumes").apply { mkdirs() }
        val safeName = fileName.replace(Regex("[^\\p{L}\\p{N}._ -]"), "_").ifBlank { "resume.pdf" }
        val file = File(dir, "$userId-$safeName")
        withContext(Dispatchers.IO) { dir.listFiles()?.forEach { if (it.name.startsWith("$userId-")) it.delete() } }
        context.api.downloadResume(userId, file)
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.files", file)
        val view = Intent(Intent.ACTION_VIEW)
            .setDataAndType(uri, "application/pdf")
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        // A chooser never fails by itself, so check first that some app can show a PDF.
        if (view.resolveActivity(context.packageManager) == null) throw NoViewerException()
        try {
            context.startActivity(Intent.createChooser(view, context.getString(R.string.open_resume)))
        } catch (e: ActivityNotFoundException) {
            throw NoViewerException()
        }
    }

    class NoViewerException : IOException()

    fun errorMessage(context: Context, error: Throwable): String = when (error) {
        is TooLargeException -> context.getString(R.string.resume_too_large)
        is NoViewerException -> context.getString(R.string.no_pdf_viewer)
        is softromeda.shaftoli.api.ApiException -> when (error.code) {
            softromeda.shaftoli.api.ApiException.NOT_A_PDF -> context.getString(R.string.resume_not_pdf)
            softromeda.shaftoli.api.ApiException.FILE_TOO_LARGE -> context.getString(R.string.resume_too_large)
            else -> Account.errorMessage(context, error)
        }
        else -> Account.errorMessage(context, error)
    }
}
