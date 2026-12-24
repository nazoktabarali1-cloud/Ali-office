package com.office.suite.ui

import android.content.Context
import android.content.Intent
import android.graphics.Canvas
import android.graphics.Paint
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaFormat
import android.media.MediaMuxer
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import com.office.suite.AppPalette
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.xmlpull.v1.XmlPullParser
import org.xmlpull.v1.XmlPullParserFactory
import java.io.ByteArrayInputStream
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream
import java.util.zip.ZipEntry

private val Phase5Accent = Color(0xFFC43E1C)

object SlidesPhase5Engine {

    /**
     * خواندن متن اسلایدها از فایل‌های PPTX یا ODP
     */
    suspend fun importPresentation(
        context: Context,
        uri: Uri,
        fallbackTitle: String
    ): Result<ProPresentation> = withContext(Dispatchers.IO) {
        runCatching {
            val extractedSlides = mutableListOf<ProSlide>()
            val slideXmlMap = sortedMapOf<Int, ByteArray>()
            var odpContentBytes: ByteArray? = null

            context.contentResolver.openInputStream(uri)?.use { stream ->
                ZipInputStream(stream).use { zip ->
                    var entry = zip.nextEntry
                    while (entry != null) {
                        val name = entry.name.lowercase()
                        if (name.startsWith("ppt/slides/slide") && name.endsWith(".xml")) {
                            val num = name.removePrefix("ppt/slides/slide")
                                .removeSuffix(".xml")
                                .toIntOrNull() ?: (slideXmlMap.size + 1)
                            slideXmlMap[num] = zip.readBytes()
                        } else if (name == "content.xml") {
                            odpContentBytes = zip.readBytes()
                        }
                        zip.closeEntry()
                        entry = zip.nextEntry
                    }
                }
            } ?: throw IllegalStateException("Cannot open presentation stream")

            // حالت PPTX
            if (slideXmlMap.isNotEmpty()) {
                slideXmlMap.values.forEachIndexed { idx, bytes ->
                    val texts = parseXmlTextNodes(bytes, targetTagLocalName = "t")
                    val title = texts.firstOrNull()?.take(80) ?: "Slide ${idx + 1}"
                    val body = if (texts.size > 1) texts.drop(1).joinToString("\n") else ""
                    extractedSlides.add(
                        ProSlide(
                            title = title,
                            body = body,
                            layout = if (idx == 0) SlideLayoutType.TITLE else SlideLayoutType.TITLE_CONTENT,
                            themeId = "amoled"
                        )
                    )
                }
            } else if (odpContentBytes != null) {
                // حالت ODP
                val odpPages = parseOdpPages(odpContentBytes!!)
                odpPages.forEachIndexed { idx, lines ->
                    val title = lines.firstOrNull()?.take(80) ?: "Slide ${idx + 1}"
                    val body = if (lines.size > 1) lines.drop(1).joinToString("\n") else ""
                    extractedSlides.add(
                        ProSlide(
                            title = title,
                            body = body,
                            layout = if (idx == 0) SlideLayoutType.TITLE else SlideLayoutType.TITLE_CONTENT,
                            themeId = "corporate"
                        )
                    )
                }
            }

            if (extractedSlides.isEmpty()) {
                throw IllegalStateException("No readable slide content found (PPTX/ODP)")
            }

            ProPresentation(
                title = fallbackTitle.removeSuffix(".pptx").removeSuffix(".odp").ifBlank { "Imported Slides" },
                aspect = SlideAspect.WIDE_16_9,
                slides = extractedSlides
            )
        }
    }

    private fun parseXmlTextNodes(bytes: ByteArray, targetTagLocalName: String): List<String> {
        val result = mutableListOf<String>()
        val factory = XmlPullParserFactory.newInstance().apply { isNamespaceAware = true }
        val parser = factory.newPullParser()
        parser.setInput(ByteArrayInputStream(bytes), "UTF-8")

        var event = parser.eventType
        while (event != XmlPullParser.END_DOCUMENT) {
            if (event == XmlPullParser.START_TAG && parser.name.equals(targetTagLocalName, ignoreCase = true)) {
                val txt = parser.nextText()?.trim().orEmpty()
                if (txt.isNotEmpty()) result.add(txt)
            }
            event = parser.next()
        }
        return result
    }

    private fun parseOdpPages(bytes: ByteArray): List<List<String>> {
        val pages = mutableListOf<MutableList<String>>()
        val factory = XmlPullParserFactory.newInstance().apply { isNamespaceAware = true }
        val parser = factory.newPullParser()
        parser.setInput(ByteArrayInputStream(bytes), "UTF-8")

        var currentLines: MutableList<String>? = null
        var event = parser.eventType
        while (event != XmlPullParser.END_DOCUMENT) {
            when (event) {
                XmlPullParser.START_TAG -> {
                    when (parser.name.lowercase()) {
                        "page" -> {
                            currentLines = mutableListOf()
                            pages.add(currentLines!!)
                        }
                        "p", "span" -> {
                            val txt = parser.nextText()?.trim().orEmpty()
                            if (txt.isNotEmpty()) currentLines?.add(txt)
                        }
                    }
                }
                XmlPullParser.END_TAG -> {
                    if (parser.name.equals("page", ignoreCase = true)) {
                        currentLines = null
                    }
                }
            }
            event = parser.next()
        }
        return pages.filter { it.isNotEmpty() }
    }

    /**
     * خروجی سبک JSON/ZIP به‌عنوان بسته قابل اشتراک‌گذاری و بازیابی آفلاین
     */
    fun exportPresentationBundleZip(
        context: Context,
        pres: ProPresentation
    ): Result<File> = runCatching {
        val safe = pres.title.replace(Regex("[^\\p{L}\\p{N}_-]+"), "_").ifBlank { "Presentation" }
        val outFile = File(context.getExternalFilesDir(null) ?: context.filesDir, "${safe}_bundle.zip")
        ZipOutputStream(FileOutputStream(outFile)).use { zip ->
            zip.putNextEntry(ZipEntry("presentation.json"))
            zip.write(SlidesPhase1Engine.toJson(pres).toByteArray(Charsets.UTF_8))
            zip.closeEntry()
        }
        outFile
    }

    /**
     * تبدیل ارائه به ویدیوی واقعی MP4 با MediaCodec + MediaMuxer
     */
    suspend fun exportPresentationToMp4(
        context: Context,
        pres: ProPresentation,
        secondsPerSlide: Int = 3,
        isRtl: Boolean = true
    ): Result<File> = withContext(Dispatchers.IO) {
        runCatching {
            val width = 1280
            val height = 720
            val fps = 10
            val bitRate = 2_000_000
            val framesPerSlide = (secondsPerSlide.coerceIn(1, 15)) * fps

            val safe = pres.title.replace(Regex("[^\\p{L}\\p{N}_-]+"), "_").ifBlank { "Presentation" }
            val outFile = File(context.getExternalFilesDir(null) ?: context.filesDir, "$safe.mp4")

            val format = MediaFormat.createVideoFormat(MediaFormat.MIMETYPE_VIDEO_AVC, width, height).apply {
                setInteger(MediaFormat.KEY_COLOR_FORMAT, MediaCodecInfo.CodecCapabilities.COLOR_FormatSurface)
                setInteger(MediaFormat.KEY_BIT_RATE, bitRate)
                setInteger(MediaFormat.KEY_FRAME_RATE, fps)
                setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, 1)
            }

            val encoder = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_VIDEO_AVC)
            encoder.configure(format, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
            val inputSurface = encoder.createInputSurface()
            encoder.start()

            val muxer = MediaMuxer(outFile.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
            val bufferInfo = MediaCodec.BufferInfo()
            var trackIndex = -1
            var muxerStarted = false

            fun drainEncoder(endOfStream: Boolean) {
                if (endOfStream) encoder.signalEndOfInputStream()
                while (true) {
                    val outIndex = encoder.dequeueOutputBuffer(bufferInfo, 10_000L)
                    when {
                        outIndex == MediaCodec.INFO_TRY_AGAIN_LATER -> {
                            if (!endOfStream) break
                        }
                        outIndex == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                            if (muxerStarted) throw IllegalStateException("Muxer format changed twice")
                            trackIndex = muxer.addTrack(encoder.outputFormat)
                            muxer.start()
                            muxerStarted = true
                        }
                        outIndex >= 0 -> {
                            val encodedData = encoder.getOutputBuffer(outIndex) ?: continue
                            if ((bufferInfo.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG) != 0) {
                                bufferInfo.size = 0
                            }
                            if (bufferInfo.size != 0 && muxerStarted) {
                                encodedData.position(bufferInfo.offset)
                                encodedData.limit(bufferInfo.offset + bufferInfo.size)
                                muxer.writeSampleData(trackIndex, encodedData, bufferInfo)
                            }
                            encoder.releaseOutputBuffer(outIndex, false)
                            if ((bufferInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) break
                        }
                    }
                }
            }

            try {
                pres.slides.forEachIndexed { idx, slide ->
                    val theme = SlidesPhase1Engine.themeById(slide.themeId)
                    val bgInt = slide.customBgHex?.let { Color(it).toArgb() } ?: theme.bgColor.toArgb()

                    repeat(framesPerSlide) {
                        val canvas: Canvas = inputSurface.lockCanvas(null)
                        try {
                            canvas.drawColor(bgInt)

                            val accentPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                                color = theme.accentColor.toArgb()
                            }
                            canvas.drawRect(0f, 0f, width.toFloat(), 14f, accentPaint)

                            val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                                color = theme.titleColor.toArgb()
                                textSize = 54f
                                isFakeBoldText = true
                                textAlign = if (isRtl) Paint.Align.RIGHT else Paint.Align.LEFT
                            }
                            val bodyPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                                color = theme.bodyColor.toArgb()
                                textSize = 34f
                                textAlign = if (isRtl) Paint.Align.RIGHT else Paint.Align.LEFT
                            }
                            val numPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                                color = theme.bodyColor.toArgb()
                                alpha = 180
                                textSize = 22f
                                textAlign = Paint.Align.CENTER
                            }

                            val startX = if (isRtl) width - 80f else 80f
                            canvas.drawText(slide.title, startX, 170f, titlePaint)

                            var y = 265f
                            slide.body.split("\n").forEach { line ->
                                if (y < height - 90f) {
                                    canvas.drawText(line, startX, y, bodyPaint)
                                    y += 52f
                                }
                            }

                            if (slide.showSlideNumber) {
                                canvas.drawText("${idx + 1} / ${pres.slides.size}", width / 2f, height - 34f, numPaint)
                            }
                        } finally {
                            inputSurface.unlockCanvasAndPost(canvas)
                        }
                        drainEncoder(false)
                    }
                }
                drainEncoder(true)
            } finally {
                encoder.stop()
                encoder.release()
                inputSurface.release()
                if (muxerStarted) muxer.stop()
                muxer.release()
            }

            outFile
        }
    }

    /**
     * همگام‌سازی سبک با سرور ابری (با HttpURLConnection بدون کتابخانه اضافه)
     */
    suspend fun syncPresentationToServer(
        endpointUrl: String,
        pres: ProPresentation
    ): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val url = URL(endpointUrl)
            val conn = (url.openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                doOutput = true
                connectTimeout = 10_000
                readTimeout = 15_000
                setRequestProperty("Content-Type", "application/json; charset=UTF-8")
            }
            val payload = SlidesPhase1Engine.toJson(pres).toByteArray(Charsets.UTF_8)
            conn.outputStream.use { it.write(payload) }
            val code = conn.responseCode
            conn.disconnect()
            if (code in 200..299) "Synced ($code)" else throw IllegalStateException("HTTP $code")
        }
    }

    /**
     * اشتراک‌گذاری فایل خروجی (PDF / MP4 / ZIP)
     */
    fun shareFile(context: Context, file: File, mimeType: String, chooserTitle: String) {
        val uri = runCatching {
            FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        }.getOrElse { Uri.fromFile(file) }

        val intent = Intent(Intent.ACTION_SEND).apply {
            type = mimeType
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(intent, chooserTitle))
    }
}

/**
 * دیالوگ خروجی ویدیو MP4، اشتراک‌گذاری و همگام‌سازی ابری (فاز ۵)
 */
@Composable
fun SlidePhase5ExportSyncDialog(
    presentation: ProPresentation,
    palette: AppPalette,
    isRtl: Boolean,
    defaultSyncUrl: String = "https://ali-office.onrender.com/api/slides/sync",
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var secondsPerSlide by remember { mutableStateOf(3f) }
    var syncUrl by remember { mutableStateOf(defaultSyncUrl) }
    var busy by remember { mutableStateOf(false) }
    var statusText by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = { if (!busy) onDismiss() },
        containerColor = palette.card,
        title = {
            Text(
                text = if (isRtl) "خروجی MP4، بسته و همگام‌سازی (فاز ۵)" else "MP4 Export & Sync (Phase 5)",
                color = palette.text,
                fontWeight = FontWeight.Bold,
                fontSize = 15.sp
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = (if (isRtl) "زمان هر اسلاید در ویدیو: " else "Seconds per slide: ") + "${secondsPerSlide.toInt()}s",
                    color = palette.textMuted,
                    fontSize = 12.sp
                )
                Slider(
                    value = secondsPerSlide,
                    onValueChange = { secondsPerSlide = it },
                    valueRange = 1f..10f,
                    colors = SliderDefaults.colors(thumbColor = Phase5Accent, activeTrackColor = Phase5Accent)
                )

                Button(
                    enabled = !busy,
                    onClick = {
                        busy = true
                        statusText = if (isRtl) "در حال ساخت ویدیو MP4..." else "Encoding MP4..."
                        scope.launch {
                            SlidesPhase5Engine.exportPresentationToMp4(
                                context = context,
                                pres = presentation,
                                secondsPerSlide = secondsPerSlide.toInt(),
                                isRtl = isRtl
                            ).onSuccess { file ->
                                statusText = if (isRtl) "ذخیره شد: ${file.name}" else "Saved: ${file.name}"
                                SlidesPhase5Engine.shareFile(context, file, "video/mp4", if (isRtl) "اشتراک‌گذاری ویدیو" else "Share MP4")
                            }.onFailure {
                                statusText = "Error: ${it.message}"
                            }
                            busy = false
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = Phase5Accent),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(if (isRtl) "ساخت و اشتراک‌گذاری ویدیو MP4" else "Export & Share MP4")
                }

                OutlinedButton(
                    enabled = !busy,
                    onClick = {
                        SlidesPhase5Engine.exportPresentationBundleZip(context, presentation)
                            .onSuccess { file ->
                                statusText = if (isRtl) "بسته ذخیره شد: ${file.name}" else "Saved: ${file.name}"
                                SlidesPhase5Engine.shareFile(context, file, "application/zip", if (isRtl) "اشتراک‌گذاری بسته" else "Share Bundle")
                            }
                            .onFailure { statusText = "Error: ${it.message}" }
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(if (isRtl) "خروجی بسته آفلاین (ZIP)" else "Export Offline Bundle (ZIP)", color = palette.text)
                }

                HorizontalDivider(color = palette.border)

                OutlinedTextField(
                    value = syncUrl,
                    onValueChange = { syncUrl = it },
                    label = { Text(if (isRtl) "آدرس همگام‌سازی ابری" else "Cloud Sync Endpoint") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                OutlinedButton(
                    enabled = !busy && syncUrl.isNotBlank(),
                    onClick = {
                        busy = true
                        statusText = if (isRtl) "در حال ارسال به سرور..." else "Syncing..."
                        scope.launch {
                            SlidesPhase5Engine.syncPresentationToServer(syncUrl.trim(), presentation)
                                .onSuccess {
                                    statusText = it
                                    Toast.makeText(context, it, Toast.LENGTH_SHORT).show()
                                }
                                .onFailure { statusText = "Error: ${it.message}" }
                            busy = false
                        }
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(if (isRtl) "همگام‌سازی با سرور" else "Sync Now", color = palette.text)
                }

                if (busy) LinearProgressIndicator(modifier = Modifier.fillMaxWidth(), color = Phase5Accent)
                if (statusText.isNotBlank()) {
                    Text(statusText, color = palette.textMuted, fontSize = 11.5.sp)
                }
            }
        },
        confirmButton = {
            TextButton(enabled = !busy, onClick = onDismiss) {
                Text(if (isRtl) "بستن" else "Close", color = palette.textMuted)
            }
        }
    )
}
