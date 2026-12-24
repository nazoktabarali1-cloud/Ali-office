package com.office.suite.ui

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.pdf.PdfDocument
import android.os.CancellationSignal
import android.os.ParcelFileDescriptor
import android.print.PageRange
import android.print.PrintAttributes
import android.print.PrintDocumentAdapter
import android.print.PrintDocumentInfo
import android.print.PrintManager
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.office.suite.AppPalette
import kotlinx.coroutines.delay
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val PresenterAccent = Color(0xFFC43E1C)

/**
 * مدل پاسخ به یک کامنت
 */
data class SlideCommentReply(
    val id: Long = System.nanoTime(),
    val author: String,
    val text: String,
    val timestamp: String
)

/**
 * مدل کامنت روی یک اسلاید
 */
data class SlideComment(
    val id: Long = System.nanoTime(),
    val slideIndex: Int,
    val author: String,
    val text: String,
    val timestamp: String,
    val resolved: Boolean = false,
    val replies: List<SlideCommentReply> = emptyList()
)

private fun currentTimeShort(): String =
    SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date())

private fun formatTimer(seconds: Int): String {
    val m = seconds / 60
    val s = seconds % 60
    return String.format(Locale.US, "%02d:%02d", m, s)
}

/**
 * چاپ اسلایدها و جزوه‌ها (Handouts) با سیستم چاپ اندروید
 */
object SlidesPhase3Printer {

    fun printHandout(
        context: Context,
        pres: ProPresentation,
        slidesPerPage: Int = 2 // 1 = تمام صفحه، 2 = جزوه دوتایی
    ) {
        val printManager = context.getSystemService(Context.PRINT_SERVICE) as PrintManager
        val adapter = object : PrintDocumentAdapter() {
            override fun onLayout(
                oldAttributes: PrintAttributes?,
                newAttributes: PrintAttributes?,
                cancellationSignal: CancellationSignal?,
                callback: LayoutResultCallback?,
                extras: android.os.Bundle?
            ) {
                val info = PrintDocumentInfo.Builder(pres.title.ifBlank { "Slides" })
                    .setContentType(PrintDocumentInfo.CONTENT_TYPE_DOCUMENT)
                    .build()
                callback?.onLayoutFinished(info, true)
            }

            override fun onWrite(
                pages: Array<out PageRange>?,
                destination: ParcelFileDescriptor?,
                cancellationSignal: CancellationSignal?,
                callback: WriteResultCallback?
            ) {
                try {
                    val doc = PdfDocument()
                    val pageW = 595
                    val pageH = 842
                    var pNum = 1
                    var idx = 0

                    while (idx < pres.slides.size) {
                        val info = PdfDocument.PageInfo.Builder(pageW, pageH, pNum++).create()
                        val page = doc.startPage(info)
                        val canvas: Canvas = page.canvas
                        canvas.drawColor(android.graphics.Color.WHITE)

                        val slotH = (pageH - 60f) / slidesPerPage.coerceIn(1, 2)
                        for (slot in 0 until slidesPerPage.coerceIn(1, 2)) {
                            if (idx >= pres.slides.size) break
                            val slide = pres.slides[idx]
                            val theme = SlidesPhase1Engine.themeById(slide.themeId)
                            val top = 30f + slot * slotH
                            val boxBottom = top + slotH - 60f

                            val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                                color = slide.customBgHex?.let { Color(it).toArgb() } ?: theme.bgColor.toArgb()
                            }
                            canvas.drawRect(36f, top, pageW - 36f, boxBottom, bgPaint)

                            val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                                color = theme.titleColor.toArgb()
                                textSize = 18f
                                isFakeBoldText = true
                            }
                            val bodyPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                                color = theme.bodyColor.toArgb()
                                textSize = 12f
                            }
                            canvas.drawText("${idx + 1}. ${slide.title}", 54f, top + 34f, titlePaint)
                            canvas.drawText(slide.body.replace("\n", " | ").take(90), 54f, top + 64f, bodyPaint)

                            if (slide.speakerNotes.isNotBlank()) {
                                val notePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                                    color = android.graphics.Color.DKGRAY
                                    textSize = 10f
                                }
                                canvas.drawText("Notes: ${slide.speakerNotes.take(95)}", 40f, boxBottom + 20f, notePaint)
                            }
                            idx++
                        }
                        doc.finishPage(page)
                    }

                    FileOutputStream(destination?.fileDescriptor).use { doc.writeTo(it) }
                    doc.close()
                    callback?.onWriteFinished(arrayOf(PageRange.ALL_PAGES))
                } catch (e: Exception) {
                    callback?.onWriteFailed(e.message)
                }
            }
        }
        printManager.print("AliOffice-Slides-${pres.title}", adapter, PrintAttributes.Builder().build())
    }
}

/**
 * 1) حالت نمایش تمام‌صفحه (Slideshow) + قلم لیزری + بزرگنمایی + تایمر + Presenter View
 */
@Composable
fun SlideShowFullScreenDialog(
    presentation: ProPresentation,
    initialIndex: Int,
    isRtl: Boolean,
    onDismiss: () -> Unit
) {
    val slides = presentation.slides
    if (slides.isEmpty()) {
        onDismiss()
        return
    }

    var currentIndex by remember { mutableStateOf(initialIndex.coerceIn(0, slides.lastIndex)) }
    var presenterMode by remember { mutableStateOf(false) }
    var laserEnabled by remember { mutableStateOf(false) }
    var laserPos by remember { mutableStateOf<Offset?>(null) }
    var zoom by remember { mutableStateOf(1f) }
    var timerRunning by remember { mutableStateOf(true) }
    var elapsedSec by remember { mutableStateOf(0) }

    LaunchedEffect(timerRunning) {
        while (timerRunning) {
            delay(1000L)
            elapsedSec++
        }
    }

    val slide = slides[currentIndex]
    val nextSlide = slides.getOrNull(currentIndex + 1)
    val theme = SlidesPhase1Engine.themeById(slide.themeId)
    val bgColor = slide.customBgHex?.let { Color(it) } ?: theme.bgColor

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black)
        ) {
            // Top control bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Color(0xFF111115))
                    .padding(horizontal = 10.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = formatTimer(elapsedSec),
                        color = Color(0xFFFCA5A5),
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold
                    )
                    IconButton(onClick = { timerRunning = !timerRunning }, modifier = Modifier.size(30.dp)) {
                        Icon(
                            if (timerRunning) Icons.Default.Pause else Icons.Default.PlayArrow,
                            contentDescription = "Timer",
                            tint = Color.White,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    IconButton(onClick = { elapsedSec = 0 }, modifier = Modifier.size(30.dp)) {
                        Icon(Icons.Default.RestartAlt, contentDescription = "Reset", tint = Color.White, modifier = Modifier.size(18.dp))
                    }
                }

                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    FilterChip(
                        selected = laserEnabled,
                        onClick = { laserEnabled = !laserEnabled; if (!laserEnabled) laserPos = null },
                        label = { Text(if (isRtl) "لیزر" else "Laser", fontSize = 11.sp) }
                    )
                    FilterChip(
                        selected = presenterMode,
                        onClick = { presenterMode = !presenterMode },
                        label = { Text(if (isRtl) "سخنران" else "Presenter", fontSize = 11.sp) }
                    )
                    IconButton(onClick = { zoom = if (zoom > 1f) 1f else 1.45f }, modifier = Modifier.size(30.dp)) {
                        Icon(
                            if (zoom > 1f) Icons.Default.ZoomOut else Icons.Default.ZoomIn,
                            contentDescription = "Zoom",
                            tint = Color.White,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    IconButton(onClick = onDismiss, modifier = Modifier.size(30.dp)) {
                        Icon(Icons.Default.Close, contentDescription = "Exit", tint = Color.White, modifier = Modifier.size(20.dp))
                    }
                }
            }

            // Main Slide Canvas
            Box(
                modifier = Modifier
                    .weight(if (presenterMode) 0.58f else 1f)
                    .fillMaxWidth()
                    .padding(12.dp),
                contentAlignment = Alignment.Center
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(if (zoom > 1f) 1f else 0.96f)
                        .aspectRatio(presentation.aspect.ratio)
                        .clip(RoundedCornerShape(8.dp))
                        .background(bgColor)
                        .pointerInput(laserEnabled) {
                            if (laserEnabled) {
                                detectDragGestures(
                                    onDragStart = { laserPos = it },
                                    onDragEnd = { },
                                    onDrag = { change, _ ->
                                        change.consume()
                                        laserPos = change.position
                                    }
                                )
                            } else {
                                detectTapGestures { offset ->
                                    if (offset.x > size.width / 2f) {
                                        if (currentIndex < slides.lastIndex) currentIndex++
                                    } else {
                                        if (currentIndex > 0) currentIndex--
                                    }
                                }
                            }
                        }
                ) {
                    // Accent bar
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(6.dp)
                            .background(theme.accentColor)
                    )

                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = 24.dp, vertical = 22.dp),
                        verticalArrangement = Arrangement.Center
                    ) {
                        Text(
                            text = slide.title,
                            color = theme.titleColor,
                            fontSize = (22 * zoom).sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.fillMaxWidth(),
                            textAlign = if (isRtl) TextAlign.Right else TextAlign.Left
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        Text(
                            text = slide.body,
                            color = theme.bodyColor,
                            fontSize = (slide.fontSizeSp * zoom).sp,
                            lineHeight = (slide.fontSizeSp * slide.lineSpacing * zoom).sp,
                            modifier = Modifier.fillMaxWidth(),
                            textAlign = if (isRtl) TextAlign.Right else TextAlign.Left
                        )
                    }

                    if (slide.showSlideNumber) {
                        Text(
                            text = "${currentIndex + 1} / ${slides.size}",
                            color = theme.bodyColor.copy(alpha = 0.7f),
                            fontSize = 11.sp,
                            modifier = Modifier
                                .align(Alignment.BottomCenter)
                                .padding(bottom = 8.dp)
                        )
                    }

                    // Laser pointer overlay
                    if (laserEnabled && laserPos != null) {
                        Canvas(modifier = Modifier.fillMaxSize()) {
                            drawCircle(color = Color.Red.copy(alpha = 0.35f), radius = 18f, center = laserPos!!)
                            drawCircle(color = Color.Red, radius = 8f, center = laserPos!!)
                        }
                    }
                }
            }

            // Presenter View panel (Next Slide + Speaker Notes)
            if (presenterMode) {
                Row(
                    modifier = Modifier
                        .weight(0.42f)
                        .fillMaxWidth()
                        .background(Color(0xFF141418))
                        .border(1.dp, Color(0xFF26262C))
                        .padding(12.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Column(
                        modifier = Modifier
                            .weight(0.6f)
                            .fillMaxHeight()
                            .verticalScroll(rememberScrollState())
                    ) {
                        Text(
                            text = if (isRtl) "یادداشت‌های سخنران" else "Speaker Notes",
                            color = PresenterAccent,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = slide.speakerNotes.ifBlank {
                                if (isRtl) "یادداشتی برای این اسلاید ثبت نشده است." else "No speaker notes for this slide."
                            },
                            color = Color.White,
                            fontSize = 13.sp,
                            lineHeight = 20.sp
                        )
                    }

                    Column(
                        modifier = Modifier
                            .weight(0.4f)
                            .fillMaxHeight(),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = if (isRtl) "اسلاید بعدی" else "Next Slide",
                            color = Color(0xFF9CA3AF),
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .aspectRatio(presentation.aspect.ratio)
                                .clip(RoundedCornerShape(6.dp))
                                .background(Color(0xFF1F2937))
                                .border(1.dp, Color(0xFF374151), RoundedCornerShape(6.dp))
                                .padding(8.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = nextSlide?.title ?: (if (isRtl) "پایان ارائه" else "End of Show"),
                                color = Color.White,
                                fontSize = 11.sp,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                                textAlign = TextAlign.Center
                            )
                        }
                    }
                }
            }

            // Bottom navigation bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Color(0xFF111115))
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Button(
                    onClick = { if (currentIndex > 0) currentIndex-- },
                    enabled = currentIndex > 0,
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF27272A))
                ) { Text(if (isRtl) "قبلی" else "Prev") }

                Text(
                    text = "${currentIndex + 1} / ${slides.size}",
                    color = Color.White,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold
                )

                Button(
                    onClick = { if (currentIndex < slides.lastIndex) currentIndex++ },
                    enabled = currentIndex < slides.lastIndex,
                    colors = ButtonDefaults.buttonColors(containerColor = PresenterAccent)
                ) { Text(if (isRtl) "بعدی" else "Next") }
            }
        }
    }
}

/**
 * 2) دیالوگ ویرایش یادداشت‌های سخنران (Speaker Notes)
 */
@Composable
fun SlideSpeakerNotesDialog(
    slideTitle: String,
    initialNotes: String,
    palette: AppPalette,
    isRtl: Boolean,
    onSave: (String) -> Unit,
    onDismiss: () -> Unit
) {
    var draft by remember { mutableStateOf(initialNotes) }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = palette.card,
        title = {
            Text(
                text = if (isRtl) "یادداشت سخنران — $slideTitle" else "Speaker Notes",
                color = palette.text,
                fontWeight = FontWeight.Bold,
                fontSize = 15.sp
            )
        },
        text = {
            OutlinedTextField(
                value = draft,
                onValueChange = { draft = it },
                label = { Text(if (isRtl) "متن یادداشت حین ارائه..." else "Presenter notes...") },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(170.dp)
            )
        },
        confirmButton = {
            Button(
                onClick = { onSave(draft); onDismiss() },
                colors = ButtonDefaults.buttonColors(containerColor = PresenterAccent)
            ) { Text(if (isRtl) "ذخیره" else "Save") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(if (isRtl) "بستن" else "Cancel", color = palette.textMuted)
            }
        }
    )
}

/**
 * 3) دیالوگ کامنت‌ها، پاسخ‌ها و حالت بازبینی (Review Mode)
 */
@Composable
fun SlideCommentsReviewDialog(
    slideIndex: Int,
    comments: MutableList<SlideComment>,
    palette: AppPalette,
    isRtl: Boolean,
    onDismiss: () -> Unit
) {
    var newComment by remember { mutableStateOf("") }
    var replyTargetId by remember { mutableStateOf<Long?>(null) }
    var replyDraft by remember { mutableStateOf("") }

    val slideComments = comments.filter { it.slideIndex == slideIndex }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = palette.card,
        title = {
            Text(
                text = if (isRtl) "کامنت و بازبینی (اسلاید ${slideIndex + 1})" else "Comments & Review",
                color = palette.text,
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(
                        value = newComment,
                        onValueChange = { newComment = it },
                        label = { Text(if (isRtl) "کامنت جدید..." else "New comment...") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    Button(
                        onClick = {
                            if (newComment.isNotBlank()) {
                                comments.add(
                                    SlideComment(
                                        slideIndex = slideIndex,
                                        author = if (isRtl) "کاربر" else "User",
                                        text = newComment.trim(),
                                        timestamp = currentTimeShort()
                                    )
                                )
                                newComment = ""
                            }
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = PresenterAccent)
                    ) { Text("+") }
                }

                if (slideComments.isEmpty()) {
                    Text(
                        text = if (isRtl) "کامنتی برای این اسلاید ثبت نشده است." else "No comments on this slide.",
                        color = palette.textMuted,
                        fontSize = 12.sp
                    )
                } else {
                    LazyColumn(
                        modifier = Modifier.heightIn(max = 220.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        itemsIndexed(slideComments) { _, c ->
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(palette.surface)
                                    .border(1.dp, palette.border, RoundedCornerShape(8.dp))
                                    .padding(8.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text("${c.author} • ${c.timestamp}", color = PresenterAccent, fontSize = 10.5.sp, fontWeight = FontWeight.Bold)
                                    Text(
                                        text = if (c.resolved) (if (isRtl) "حل شده ✓" else "Resolved ✓") else (if (isRtl) "بستن" else "Resolve"),
                                        color = if (c.resolved) Color(0xFF10B981) else palette.textMuted,
                                        fontSize = 10.5.sp,
                                        modifier = Modifier.clickable {
                                            val realIdx = comments.indexOfFirst { it.id == c.id }
                                            if (realIdx >= 0) comments[realIdx] = c.copy(resolved = !c.resolved)
                                        }
                                    )
                                }
                                Text(c.text, color = palette.text, fontSize = 12.sp)

                                c.replies.forEach { r ->
                                    Text(
                                        text = "↳ ${r.author} (${r.timestamp}): ${r.text}",
                                        color = palette.textMuted,
                                        fontSize = 11.sp
                                    )
                                }

                                if (replyTargetId == c.id) {
                                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                                        OutlinedTextField(
                                            value = replyDraft,
                                            onValueChange = { replyDraft = it },
                                            label = { Text(if (isRtl) "پاسخ..." else "Reply...") },
                                            singleLine = true,
                                            modifier = Modifier.weight(1f)
                                        )
                                        TextButton(onClick = {
                                            val realIdx = comments.indexOfFirst { it.id == c.id }
                                            if (realIdx >= 0 && replyDraft.isNotBlank()) {
                                                val updatedReplies = c.replies + SlideCommentReply(
                                                    author = if (isRtl) "کاربر" else "User",
                                                    text = replyDraft.trim(),
                                                    timestamp = currentTimeShort()
                                                )
                                                comments[realIdx] = c.copy(replies = updatedReplies)
                                            }
                                            replyDraft = ""
                                            replyTargetId = null
                                        }) { Text(if (isRtl) "ارسال" else "Send") }
                                    }
                                } else {
                                    Text(
                                        text = if (isRtl) "پاسخ" else "Reply",
                                        color = Color(0xFF60A5FA),
                                        fontSize = 11.sp,
                                        modifier = Modifier.clickable { replyTargetId = c.id }
                                    )
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(if (isRtl) "بستن" else "Close", color = palette.textMuted)
            }
        }
    )
}
