package com.office.suite.ui

import android.content.Context
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.apache.poi.hslf.usermodel.HSLFSlideShow
import org.apache.poi.hslf.usermodel.HSLFTextShape
import org.apache.poi.xslf.usermodel.XMLSlideShow
import org.apache.poi.xslf.usermodel.XSLFTextShape
import org.openxmlformats.schemas.drawingml.x2006.main.CTSRgbColor
import java.io.File
import java.io.FileOutputStream
import java.util.Locale

object SlidesPoiEngine {

    /**
     * خواندن واقعی فایل‌های .pptx و .ppt با Apache POI
     */
    suspend fun importPresentation(
        context: Context,
        uri: Uri,
        fileName: String
    ): Result<ProPresentation> = withContext(Dispatchers.IO) {
        runCatching {
            val isLegacyPpt = fileName.lowercase(Locale.US).endsWith(".ppt") &&
                !fileName.lowercase(Locale.US).endsWith(".pptx")

            val extractedSlides = mutableListOf<ProSlide>()
            var detectedAspect = SlideAspect.WIDE_16_9

            context.contentResolver.openInputStream(uri)?.use { stream ->
                if (isLegacyPpt) {
                    HSLFSlideShow(stream).use { ppt ->
                        val size = ppt.pageSize
                        if (size != null && size.height > 0) {
                            val ratio = size.width.toFloat() / size.height.toFloat()
                            detectedAspect = if (ratio < 1.55f) SlideAspect.STANDARD_4_3 else SlideAspect.WIDE_16_9
                        }

                        ppt.slides.forEachIndexed { idx, slide ->
                            val texts = mutableListOf<String>()
                            var isBold = false
                            var isItalic = false
                            var isUnderline = false
                            var fontSize = 15

                            slide.shapes.forEach { shape ->
                                if (shape is HSLFTextShape) {
                                    val txt = shape.text?.trim().orEmpty()
                                    if (txt.isNotEmpty()) {
                                        texts.add(txt)
                                        val firstRun = shape.textParagraphs
                                            .firstOrNull()?.textRuns?.firstOrNull()
                                        if (firstRun != null && texts.size == 1) {
                                            isBold = firstRun.isBold
                                            isItalic = firstRun.isItalic
                                            isUnderline = firstRun.isUnderlined
                                            firstRun.fontSize?.toInt()?.let { fs ->
                                                if (fs in 10..36) fontSize = fs
                                            }
                                        }
                                    }
                                }
                            }

                            val title = texts.firstOrNull()?.take(120) ?: "Slide ${idx + 1}"
                            val body = if (texts.size > 1) texts.drop(1).joinToString("\n") else ""

                            extractedSlides.add(
                                ProSlide(
                                    title = title,
                                    body = body,
                                    layout = if (idx == 0) SlideLayoutType.TITLE else SlideLayoutType.TITLE_CONTENT,
                                    themeId = "amoled",
                                    fontSizeSp = fontSize,
                                    isBold = isBold,
                                    isItalic = isItalic,
                                    isUnderline = isUnderline
                                )
                            )
                        }
                    }
                } else {
                    XMLSlideShow(stream).use { pptx ->
                        val size = pptx.pageSize
                        if (size != null && size.height > 0) {
                            val ratio = size.width.toFloat() / size.height.toFloat()
                            detectedAspect = if (ratio < 1.55f) SlideAspect.STANDARD_4_3 else SlideAspect.WIDE_16_9
                        }

                        pptx.slides.forEachIndexed { idx, slide ->
                            val texts = mutableListOf<String>()
                            var isBold = false
                            var isItalic = false
                            var isUnderline = false
                            var fontSize = 15

                            slide.shapes.forEach { shape ->
                                if (shape is XSLFTextShape) {
                                    val txt = shape.text?.trim().orEmpty()
                                    if (txt.isNotEmpty()) {
                                        texts.add(txt)
                                        val firstRun = shape.textParagraphs
                                            .firstOrNull()?.textRuns?.firstOrNull()
                                        if (firstRun != null && texts.size == 1) {
                                            isBold = firstRun.isBold
                                            isItalic = firstRun.isItalic
                                            isUnderline = firstRun.isUnderlined
                                            firstRun.fontSize?.toInt()?.let { fs ->
                                                if (fs in 10..36) fontSize = fs
                                            }
                                        }
                                    }
                                }
                            }

                            // استخراج یادداشت‌های سخنران در صورت وجود
                            val speakerNotes = runCatching {
                                slide.notes?.textParagraphs
                                    ?.joinToString("\n") { p -> p.text.orEmpty().trim() }
                                    ?.trim()
                                    .orEmpty()
                            }.getOrDefault("")

                            val title = texts.firstOrNull()?.take(120) ?: "Slide ${idx + 1}"
                            val body = if (texts.size > 1) texts.drop(1).joinToString("\n") else ""

                            extractedSlides.add(
                                ProSlide(
                                    title = title,
                                    body = body,
                                    speakerNotes = speakerNotes,
                                    layout = if (idx == 0) SlideLayoutType.TITLE else SlideLayoutType.TITLE_CONTENT,
                                    themeId = "amoled",
                                    fontSizeSp = fontSize,
                                    isBold = isBold,
                                    isItalic = isItalic,
                                    isUnderline = isUnderline
                                )
                            )
                        }
                    }
                }
            } ?: throw IllegalStateException("Cannot open presentation stream")

            if (extractedSlides.isEmpty()) {
                throw IllegalStateException("No slides found in presentation")
            }

            val cleanTitle = fileName
                .removeSuffix(".pptx")
                .removeSuffix(".ppt")
                .ifBlank { "Imported Presentation" }

            ProPresentation(
                title = cleanTitle,
                aspect = detectedAspect,
                slides = extractedSlides
            )
        }
    }

    /**
     * ذخیره واقعی ارائه با فرمت استاندارد .pptx با Apache POI
     */
    suspend fun exportToPptx(
        context: Context,
        presentation: ProPresentation,
        isRtl: Boolean = true
    ): Result<File> = withContext(Dispatchers.IO) {
        runCatching {
            val pptx = XMLSlideShow()

            // تنظیم ابعاد استاندارد صفحه (EMU: 1 pt = 12700 EMU)
            val widthPt = if (presentation.aspect == SlideAspect.WIDE_16_9) 960L else 720L
            val heightPt = 540L
            pptx.ctPresentation.sldSz?.apply {
                cx = (widthPt * 12700L).toInt()
                cy = (heightPt * 12700L).toInt()
            }

            presentation.slides.forEachIndexed { idx, s ->
                val slide = pptx.createSlide()
                val theme = SlidesPhase1Engine.themeById(s.themeId)

                // رنگ پس‌زمینه اسلاید بدون استفاده از java.awt.Color (سازگار با اندروید)
                val bgColorVal = s.customBgHex ?: theme.bgColor.value.toLong()
                val bgHex = colorLongToRgbHex(bgColorVal)
                runCatching {
                    val ctBg = slide.xmlObject.cSld.addNewBg()
                    val solidFill = ctBg.addNewBgPr().addNewSolidFill()
                    solidFill.srgbClr = CTSRgbColor.Factory.newInstance().apply {
                        `val` = hexToBytes(bgHex)
                    }
                }

                // جعبه عنوان اسلاید
                val titleBox = slide.createTextBox()
                setShapeBoundsPt(titleBox, 48.0, 44.0, (widthPt - 96).toDouble(), 90.0)
                val titlePara = titleBox.textParagraphs.firstOrNull() ?: titleBox.addNewTextParagraph()
                if (isRtl) titlePara.xmlObject.pPr.rtl = true
                val titleRun = titlePara.addNewTextRun()
                titleRun.setText(s.title)
                titleRun.isBold = true
                titleRun.fontSize = 28.0

                // جعبه متن بدنه اسلاید
                val bodyBox = slide.createTextBox()
                setShapeBoundsPt(bodyBox, 48.0, 150.0, (widthPt - 96).toDouble(), 310.0)
                s.body.split("\n").forEachIndexed { lineIdx, line ->
                    val p = if (lineIdx == 0) {
                        bodyBox.textParagraphs.firstOrNull() ?: bodyBox.addNewTextParagraph()
                    } else {
                        bodyBox.addNewTextParagraph()
                    }
                    if (isRtl) p.xmlObject.pPr.rtl = true
                    val r = p.addNewTextRun()
                    r.setText(line)
                    r.isBold = s.isBold
                    r.isItalic = s.isItalic
                    r.isUnderlined = s.isUnderline
                    r.fontSize = s.fontSizeSp.coerceIn(10, 36).toDouble()
                }

                // شماره اسلاید در پابرگ
                if (s.showSlideNumber) {
                    val numBox = slide.createTextBox()
                    setShapeBoundsPt(numBox, (widthPt / 2 - 40).toDouble(), (heightPt - 44).toDouble(), 80.0, 28.0)
                    val np = numBox.textParagraphs.firstOrNull() ?: numBox.addNewTextParagraph()
                    val nr = np.addNewTextRun()
                    nr.setText("${idx + 1} / ${presentation.slides.size}")
                    nr.fontSize = 11.0
                }

                // یادداشت‌های سخنران
                if (s.speakerNotes.isNotBlank()) {
                    runCatching {
                        val notesSlide = pptx.getNotesSlide(slide)
                        notesSlide.placeholders.firstOrNull { it.text.isNullOrBlank() }?.text = s.speakerNotes
                    }
                }
            }

            val safe = sanitizeFileName(presentation.title)
            val outFile = File(context.getExternalFilesDir(null) ?: context.filesDir, "$safe.pptx")
            FileOutputStream(outFile).use { pptx.write(it) }
            pptx.close()
            outFile
        }
    }

    /**
     * تنظیم موقعیت و اندازه شکل با مقادیر EMU بدون وابستگی به java.awt.geom.Rectangle2D
     */
    private fun setShapeBoundsPt(
        shape: XSLFTextShape,
        xPt: Double,
        yPt: Double,
        wPt: Double,
        hPt: Double
    ) {
        val xfrm = shape.xmlObject.spPr.xfrm ?: shape.xmlObject.spPr.addNewXfrm()
        val off = xfrm.off ?: xfrm.addNewOff()
        val ext = xfrm.ext ?: xfrm.addNewExt()
        off.x = (xPt * 12700.0).toLong()
        off.y = (yPt * 12700.0).toLong()
        ext.cx = (wPt * 12700.0).toLong()
        ext.cy = (hPt * 12700.0).toLong()
    }

    private fun colorLongToRgbHex(argb: Long): String {
        val rgb = (argb and 0xFFFFFFL)
        return String.format(Locale.US, "%06X", rgb)
    }

    private fun hexToBytes(hex: String): ByteArray {
        val clean = hex.removePrefix("#").padStart(6, '0').take(6)
        return byteArrayOf(
            clean.substring(0, 2).toInt(16).toByte(),
            clean.substring(2, 4).toInt(16).toByte(),
            clean.substring(4, 6).toInt(16).toByte()
        )
    }

    private fun sanitizeFileName(name: String): String =
        name.replace(Regex("[^\\p{L}\\p{N}_-]+"), "_").ifBlank { "Presentation" }
}
