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
import java.net.URLEncoder

object AliCloudApiClient {
    var baseUrl: String = "https://ali-office-render.onrender.com"
    var apiKey: String = ""

    suspend fun uploadAndConvert(
        context: Context,
        endpointPath: String,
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

            downloadResponseFile(context, conn, fileName, outputExt)
        }
    }

    suspend fun uploadTwoFilesAndConvert(
        context: Context,
        endpointPath: String,
        firstFieldName: String,
        firstUri: Uri,
        firstFileName: String,
        secondFieldName: String,
        secondUri: Uri,
        secondFileName: String,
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
                out.writeBytes("Content-Disposition: form-data; name=\"$firstFieldName\"; filename=\"$firstFileName\"\r\n")
                out.writeBytes("Content-Type: application/octet-stream\r\n\r\n")
                context.contentResolver.openInputStream(firstUri)?.use { it.copyTo(out) }
                    ?: throw IllegalStateException("Cannot read first file")
                out.writeBytes("\r\n")

                out.writeBytes("--$boundary\r\n")
                out.writeBytes("Content-Disposition: form-data; name=\"$secondFieldName\"; filename=\"$secondFileName\"\r\n")
                out.writeBytes("Content-Type: application/octet-stream\r\n\r\n")
                context.contentResolver.openInputStream(secondUri)?.use { it.copyTo(out) }
                    ?: throw IllegalStateException("Cannot read second file")
                out.writeBytes("\r\n--$boundary--\r\n")
                out.flush()
            }

            downloadResponseFile(context, conn, firstFileName, outputExt)
        }
    }

    suspend fun postFormAndDownload(
        context: Context,
        endpointPath: String,
        fields: Map<String, String>,
        outputBaseName: String,
        outputExt: String
    ): Result<File> = withContext(Dispatchers.IO) {
        runCatching {
            val url = URL("${baseUrl.trimEnd('/')}$endpointPath")
            val body = fields.entries.joinToString("&") { (k, v) ->
                "${URLEncoder.encode(k, "UTF-8")}=${URLEncoder.encode(v, "UTF-8")}"
            }.toByteArray(Charsets.UTF_8)

            val conn = (url.openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                doOutput = true
                connectTimeout = 30000
                readTimeout = 180000
                setRequestProperty("Content-Type", "application/x-www-form-urlencoded; charset=UTF-8")
                if (apiKey.isNotBlank()) setRequestProperty("X-API-Key", apiKey)
            }

            conn.outputStream.use { it.write(body); it.flush() }
            downloadResponseFile(context, conn, outputBaseName, outputExt)
        }
    }

    private fun downloadResponseFile(
        context: Context,
        conn: HttpURLConnection,
        fileName: String,
        outputExt: String
    ): File {
        val code = conn.responseCode
        if (code !in 200..299) {
            val err = conn.errorStream?.bufferedReader()?.use { it.readText() } ?: "HTTP $code"
            conn.disconnect()
            throw IllegalStateException("Server error ($code): $err")
        }

        val dir = context.getExternalFilesDir(null) ?: context.filesDir
        val safeName = fileName.substringBeforeLast('.').replace(Regex("[^\\p{L}\\p{N}_-]+"), "_").ifBlank { "output" }
        val target = File(dir, "${safeName}_cloud.$outputExt")
        conn.inputStream.use { input ->
            FileOutputStream(target).use { output -> input.copyTo(output) }
        }
        conn.disconnect()
        return target
    }
}
