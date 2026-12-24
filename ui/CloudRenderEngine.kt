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

object CloudRenderEngine {

    // آدرس سرویس Render خودتان را اینجا جایگزین کنید
    var baseUrl: String = "https://ali-office-render.onrender.com"

    /**
     * ارسال فایل آفیس (DOCX/DOC/XLSX/XLS/PPTX/PPT/ODT/ODS/ODP) به سرویس آنلاین LibreOffice
     * و دریافت فایل PDF باکیفیت دسکتاپ
     */
    suspend fun convertOfficeToPdfOnline(
        context: Context,
        uri: Uri,
        fileName: String
    ): Result<File> = withContext(Dispatchers.IO) {
        runCatching {
            val boundary = "----AliOfficeBoundary${System.currentTimeMillis()}"
            val lineEnd = "\r\n"
            val twoHyphens = "--"

            val endpoint = URL("${baseUrl.trimEnd('/')}/forms/libreoffice/convert")
            val conn = (endpoint.openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                doOutput = true
                doInput = true
                useCaches = false
                // تایم‌اوت بالا برای بیدار شدن سرویس Free روی Render
                connectTimeout = 90_000
                readTimeout = 120_000
                setRequestProperty("Content-Type", "multipart/form-data; boundary=$boundary")
            }

            try {
                DataOutputStream(conn.outputStream).use { out ->
                    out.writeBytes("$twoHyphens$boundary$lineEnd")
                    out.writeBytes("Content-Disposition: form-data; name=\"files\"; filename=\"$fileName\"$lineEnd")
                    out.writeBytes("Content-Type: application/octet-stream$lineEnd$lineEnd")

                    context.contentResolver.openInputStream(uri)?.use { input ->
                        input.copyTo(out)
                    } ?: throw IllegalStateException("Cannot read input file")

                    out.writeBytes("$lineEnd$twoHyphens$boundary$twoHyphens$lineEnd")
                    out.flush()
                }

                val code = conn.responseCode
                if (code !in 200..299) {
                    val errText = conn.errorStream?.bufferedReader()?.readText().orEmpty()
                    throw IllegalStateException("Render server HTTP $code: $errText")
                }

                val safeName = fileName
                    .substringBeforeLast('.')
                    .replace(Regex("[^\\p{L}\\p{N}_-]+"), "_")
                    .ifBlank { "rendered" }
                val outDir = context.getExternalFilesDir(null) ?: context.filesDir
                val outFile = File(outDir, "${safeName}_cloud.pdf")

                conn.inputStream.use { input ->
                    FileOutputStream(outFile).use { fos ->
                        input.copyTo(fos)
                    }
                }
                outFile
            } finally {
                conn.disconnect()
            }
        }
    }

    /**
     * بررسی سریع بیدار بودن سرویس (/health)
     */
    suspend fun pingHealth(): Boolean = withContext(Dispatchers.IO) {
        runCatching {
            val conn = (URL("${baseUrl.trimEnd('/')}/health").openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 10_000
                readTimeout = 10_000
            }
            try {
                conn.responseCode in 200..299
            } finally {
                conn.disconnect()
            }
        }.getOrDefault(false)
    }
}
