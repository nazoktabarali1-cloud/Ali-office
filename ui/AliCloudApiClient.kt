package com.office.suite.ui

import android.content.Context
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.DataOutputStream
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL

object AliCloudApiClient {
    // آدرس سرویس دیپلوی‌شده روی Render یا VPS
    var baseUrl: String = "https://ali-office-render.onrender.com"
    var apiKey: String = ""

    suspend fun uploadAndConvert(
        context: Context,
        endpointPath: String, // مثلاً "/convert/pdf-to/docx" یا "/pdf/pdfa" یا "/pdf/ocr"
        fileUri: Uri,
        fileName: String,
        outputExt: String,
        extraFields: Map<String, String> = emptyMap()
    ): Result<File> = withContext(Dispatchers.IO) {
        runCatching {
            val boundary = "----AliOfficeBoundary${System.currentTimeMillis()}"
            val url = URL("${baseUrl.trimEnd('/')}$endpointPath")
            val conn = (url.openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                doOutput = true
                connectTimeout = 30000
                readTimeout = 180000
                setRequestProperty("Content-Type", "multipart/form-data; boundary=$boundary")
                if (apiKey.isNotBlank()) setRequestProperty("X-API-Key", apiKey)
            }

            DataOutputStream(conn.outputStream).use { out ->
                extraFields.forEach { (k, v) ->
                    out.writeBytes("--$boundary\r\n")
                    out.writeBytes("Content-Disposition: form-data; name=\"$k\"\r\n\r\n")
                    out.write(v.toByteArray(Charsets.UTF_8))
                    out.writeBytes("\r\n")
                }
                out.writeBytes("--$boundary\r\n")
                out.writeBytes("Content-Disposition: form-data; name=\"file\"; filename=\"$fileName\"\r\n")
                out.writeBytes("Content-Type: application/octet-stream\r\n\r\n")
                context.contentResolver.openInputStream(fileUri)?.use { it.copyTo(out) }
                    ?: throw IllegalStateException("Cannot read input file")
                out.writeBytes("\r\n--$boundary--\r\n")
                out.flush()
            }

            val code = conn.responseCode
            if (code !in 200..299) {
                val err = conn.errorStream?.bufferedReader()?.use { it.readText() } ?: "HTTP $code"
                conn.disconnect()
                throw IllegalStateException("Server error ($code): $err")
            }

            val dir = context.getExternalFilesDir(null) ?: context.filesDir
            val safeName = fileName.substringBeforeLast('.').replace(Regex("[^\\p{L}\\p{N}_-]+"), "_")
            val target = File(dir, "${safeName}_cloud.$outputExt")
            conn.inputStream.use { input ->
                FileOutputStream(target).use { output -> input.copyTo(output) }
            }
            conn.disconnect()
            target
        }
    }
}
