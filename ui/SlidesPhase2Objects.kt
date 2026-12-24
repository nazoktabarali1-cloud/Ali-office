package com.office.suite.ui

import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.office.suite.AppPalette
import kotlin.math.max
import kotlin.math.roundToInt

private val SlidesAccent = Color(0xFFC43E1C)

enum class SlideObjectType {
    TEXT, IMAGE, SHAPE, TABLE, CHART, EMOJI, LINK, MEDIA_REF
}

enum class SlideShapeKind(val labelFa: String, val labelEn: String) {
    RECT("مستطیل", "Rectangle"),
    ROUND_RECT("مستطیل گرد", "Rounded"),
    CIRCLE("دایره", "Circle"),
    TRIANGLE("مثلث", "Triangle"),
    ARROW("فلش", "Arrow")
}

data class SlideObject(
    val id: Long = System.nanoTime(),
    val type: SlideObjectType,
    val x: Float = 40f,
    val y: Float = 40f,
    val width: Float = 160f,
    val height: Float = 80f,
    val rotation: Float = 0f,
    val alpha: Float = 1f,
    val zIndex: Int = 0,
    val locked: Boolean = false,
    val groupId: String? = null,
    val text: String = "",
    val colorHex: Long = 0xFFFFFFFF,
    val bgHex: Long = 0xFF1F2937,
    val shapeKind: SlideShapeKind = SlideShapeKind.ROUND_RECT,
    val imageUri: String? = null,
    val tableRows: List<List<String>> = emptyList(),
    val chartValues: List<Float> = emptyList(),
    val linkUrl: String = ""
)

object SlidesPhase2Engine {

    fun nextZIndex(objects: List<SlideObject>): Int =
        (objects.maxOfOrNull { it.zIndex } ?: 0) + 1

    fun bringForward(list: MutableList<SlideObject>, id: Long) {
        val idx = list.indexOfFirst { it.id == id }
        if (idx >= 0) {
            list[idx] = list[idx].copy(zIndex = list[idx].zIndex + 1)
        }
    }

    fun sendBackward(list: MutableList<SlideObject>, id: Long) {
        val idx = list.indexOfFirst { it.id == id }
        if (idx >= 0) {
            list[idx] = list[idx].copy(zIndex = max(0, list[idx].zIndex - 1))
        }
    }

    fun toggleLock(list: MutableList<SlideObject>, id: Long) {
        val idx = list.indexOfFirst { it.id == id }
        if (idx >= 0) {
            list[idx] = list[idx].copy(locked = !list[idx].locked)
        }
    }

    fun alignObject(
        list: MutableList<SlideObject>,
        id: Long,
        align: String, // left | center | right | top | middle | bottom
        canvasW: Float,
        canvasH: Float
    ) {
        val idx = list.indexOfFirst { it.id == id }
        if (idx < 0) return
        val o = list[idx]
        if (o.locked) return
        list[idx] = when (align) {
            "left" -> o.copy(x = 8f)
            "center" -> o.copy(x = (canvasW - o.width) / 2f)
            "right" -> o.copy(x = (canvasW - o.width - 8f).coerceAtLeast(0f))
            "top" -> o.copy(y = 8f)
            "middle" -> o.copy(y = (canvasH - o.height) / 2f)
            "bottom" -> o.copy(y = (canvasH - o.height - 8f).coerceAtLeast(0f))
            else -> o
        }
    }

    fun groupObjects(list: MutableList<SlideObject>, ids: Set<Long>, groupId: String) {
        for (i in list.indices) {
            if (list[i].id in ids) list[i] = list[i].copy(groupId = groupId)
        }
    }

    fun ungroup(list: MutableList<SlideObject>, groupId: String) {
        for (i in list.indices) {
            if (list[i].groupId == groupId) list[i] = list[i].copy(groupId = null)
        }
    }
}

@Composable
fun SlideObjectCanvasLayer(
    objects: MutableList<SlideObject>,
    selectedId: Long?,
    onSelect: (Long?) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val sorted = remember(objects.toList()) { objects.sortedBy { it.zIndex } }

    Box(
        modifier = modifier
            .fillMaxSize()
            .clickable { onSelect(null) }
    ) {
        sorted.forEach { obj ->
            val isSelected = obj.id == selectedId
            val bitmapState = remember(obj.imageUri) {
                obj.imageUri?.let { uriStr ->
                    runCatching {
                        context.contentResolver.openInputStream(Uri.parse(uriStr))?.use {
                            BitmapFactory.decodeStream(it)
                        }
                    }.getOrNull()
                }
            }

            Box(
                modifier = Modifier
                    .offset { IntOffset(obj.x.roundToInt(), obj.y.roundToInt()) }
                    .width(obj.width.dp)
                    .height(obj.height.dp)
                    .rotate(obj.rotation)
                    .alpha(obj.alpha.coerceIn(0.15f, 1f))
                    .then(
                        if (isSelected) Modifier.border(2.dp, SlidesAccent, RoundedCornerShape(4.dp))
                        else Modifier
                    )
                    .pointerInput(obj.id, obj.locked) {
                        detectDragGestures { change, dragAmount ->
                            if (obj.locked) return@detectDragGestures
                            change.consume()
                            val idx = objects.indexOfFirst { it.id == obj.id }
                            if (idx >= 0) {
                                val cur = objects[idx]
                                objects[idx] = cur.copy(
                                    x = (cur.x + dragAmount.x).coerceAtLeast(0f),
                                    y = (cur.y + dragAmount.y).coerceAtLeast(0f)
                                )
                            }
                        }
                    }
                    .clickable {
                        onSelect(obj.id)
                        if (obj.type == SlideObjectType.LINK && obj.linkUrl.isNotBlank()) {
                            runCatching {
                                context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(obj.linkUrl)))
                            }
                        }
                    },
                contentAlignment = Alignment.Center
            ) {
                when (obj.type) {
                    SlideObjectType.TEXT -> {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(Color(obj.bgHex).copy(alpha = 0.25f), RoundedCornerShape(4.dp))
                                .padding(6.dp),
                            contentAlignment = Alignment.CenterStart
                        ) {
                            Text(
                                text = obj.text.ifBlank { "Text Box" },
                                color = Color(obj.colorHex),
                                fontSize = 14.sp,
                                fontWeight = FontWeight.SemiBold,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                    SlideObjectType.IMAGE -> {
                        if (bitmapState != null) {
                            Image(
                                bitmap = bitmapState.asImageBitmap(),
                                contentDescription = null,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize().clip(RoundedCornerShape(4.dp))
                            )
                        } else {
                            Box(
                                modifier = Modifier.fillMaxSize().background(Color(0xFF374151)),
                                contentAlignment = Alignment.Center
                            ) { Text("IMG", color = Color.White, fontSize = 11.sp) }
                        }
                    }
                    SlideObjectType.SHAPE -> {
                        val fill = Color(obj.bgHex)
                        Canvas(modifier = Modifier.fillMaxSize()) {
                            when (obj.shapeKind) {
                                SlideShapeKind.RECT -> drawRect(fill)
                                SlideShapeKind.ROUND_RECT -> drawRoundRect(fill, cornerRadius = CornerRadius(24f, 24f))
                                SlideShapeKind.CIRCLE -> drawOval(fill)
                                SlideShapeKind.TRIANGLE -> {
                                    val p = Path().apply {
                                        moveTo(size.width / 2f, 0f)
                                        lineTo(size.width, size.height)
                                        lineTo(0f, size.height)
                                        close()
                                    }
                                    drawPath(p, color = fill, style = Fill)
                                }
                                SlideShapeKind.ARROW -> {
                                    val p = Path().apply {
                                        moveTo(0f, size.height * 0.35f)
                                        lineTo(size.width * 0.65f, size.height * 0.35f)
                                        lineTo(size.width * 0.65f, 0f)
                                        lineTo(size.width, size.height * 0.5f)
                                        lineTo(size.width * 0.65f, size.height)
                                        lineTo(size.width * 0.65f, size.height * 0.65f)
                                        lineTo(0f, size.height * 0.65f)
                                        close()
                                    }
                                    drawPath(p, color = fill, style = Fill)
                                }
                            }
                        }
                    }
                    SlideObjectType.TABLE -> {
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(Color.White.copy(alpha = 0.92f))
                                .border(1.dp, Color(0xFF9CA3AF))
                        ) {
                            val rows = if (obj.tableRows.isNotEmpty()) obj.tableRows
                            else listOf(listOf("A1", "B1"), listOf("A2", "B2"))
                            rows.forEach { row ->
                                Row(modifier = Modifier.weight(1f).fillMaxWidth()) {
                                    row.forEach { cell ->
                                        Box(
                                            modifier = Modifier
                                                .weight(1f)
                                                .fillMaxHeight()
                                                .border(0.5.dp, Color(0xFF9CA3AF)),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Text(cell, color = Color(0xFF111827), fontSize = 10.sp, maxLines = 1)
                                        }
                                    }
                                }
                            }
                        }
                    }
                    SlideObjectType.CHART -> {
                        val vals = if (obj.chartValues.isNotEmpty()) obj.chartValues else listOf(30f, 70f, 50f, 90f)
                        val maxV = (vals.maxOrNull() ?: 1f).coerceAtLeast(1f)
                        Canvas(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(Color(0xFF111827).copy(alpha = 0.75f), RoundedCornerShape(6.dp))
                                .padding(8.dp)
                        ) {
                            val slotW = size.width / vals.size
                            vals.forEachIndexed { i, v ->
                                val barH = (v / maxV) * size.height * 0.9f
                                drawRect(
                                    color = SlidesAccent,
                                    topLeft = Offset(i * slotW + slotW * 0.18f, size.height - barH),
                                    size = Size(slotW * 0.64f, barH)
                                )
                            }
                        }
                    }
                    SlideObjectType.EMOJI -> {
                        Text(text = obj.text.ifBlank { "⭐" }, fontSize = 36.sp)
                    }
                    SlideObjectType.LINK -> {
                        Text(
                            text = obj.text.ifBlank { obj.linkUrl.ifBlank { "Link" } },
                            color = Color(0xFF60A5FA),
                            fontSize = 13.sp,
                            textDecoration = TextDecoration.Underline,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    SlideObjectType.MEDIA_REF -> {
                        Surface(shape = RoundedCornerShape(8.dp), color = Color(0xFF1F2937)) {
                            Text(
                                text = "▶ ${obj.text.ifBlank { "Media" }}",
                                color = Color.White,
                                fontSize = 12.sp,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun SlideObjectToolbar(
    objects: MutableList<SlideObject>,
    selectedId: Long?,
    palette: AppPalette,
    isRtl: Boolean,
    onDeleteSelected: () -> Unit
) {
    val selected = objects.firstOrNull { it.id == selectedId } ?: return
    val idx = objects.indexOfFirst { it.id == selected.id }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(palette.surface)
            .border(1.dp, palette.border)
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 8.dp, vertical = 5.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        ObjChip(if (isRtl) "بزرگ‌تر +" else "Size +", palette) {
            if (!selected.locked && idx >= 0) objects[idx] = selected.copy(width = selected.width + 20f, height = selected.height + 12f)
        }
        ObjChip(if (isRtl) "کوچک‌تر −" else "Size −", palette) {
            if (!selected.locked && idx >= 0) objects[idx] = selected.copy(width = max(40f, selected.width - 20f), height = max(28f, selected.height - 12f))
        }
        ObjChip(if (isRtl) "چرخش 15°" else "Rot +15°", palette) {
            if (!selected.locked && idx >= 0) objects[idx] = selected.copy(rotation = (selected.rotation + 15f) % 360f)
        }
        ObjChip(if (isRtl) "شفافیت" else "Opacity", palette) {
            if (idx >= 0) {
                val next = if (selected.alpha <= 0.4f) 1f else selected.alpha - 0.2f
                objects[idx] = selected.copy(alpha = next)
            }
        }
        ObjChip(if (isRtl) "لایه بالا" else "Front", palette) { SlidesPhase2Engine.bringForward(objects, selected.id) }
        ObjChip(if (isRtl) "لایه پایین" else "Back", palette) { SlidesPhase2Engine.sendBackward(objects, selected.id) }
        ObjChip(
            if (selected.locked) (if (isRtl) "بازکردن قفل" else "Unlock") else (if (isRtl) "قفل" else "Lock"),
            palette
        ) { SlidesPhase2Engine.toggleLock(objects, selected.id) }
        ObjChip(if (isRtl) "وسط‌چین" else "Center", palette) { SlidesPhase2Engine.alignObject(objects, selected.id, "center", 320f, 180f) }
        ObjChip(if (isRtl) "حذف" else "Delete", palette, onClick = onDeleteSelected)
    }
}

@Composable
fun SlideInsertObjectDialog(
    objects: MutableList<SlideObject>,
    palette: AppPalette,
    isRtl: Boolean,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    var textInput by remember { mutableStateOf("") }
    var linkInput by remember { mutableStateOf("https://") }

    val imagePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            runCatching {
                context.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            objects.add(
                SlideObject(
                    type = SlideObjectType.IMAGE,
                    width = 140f,
                    height = 100f,
                    zIndex = SlidesPhase2Engine.nextZIndex(objects),
                    imageUri = uri.toString()
                )
            )
            onDismiss()
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = palette.card,
        title = { Text(if (isRtl) "درج عناصر در اسلاید (فاز ۲)" else "Insert Slide Object", color = palette.text, fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = textInput,
                    onValueChange = { textInput = it },
                    label = { Text(if (isRtl) "متن جعبه متن / عنوان" else "Text box content") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Button(
                        onClick = {
                            objects.add(
                                SlideObject(
                                    type = SlideObjectType.TEXT,
                                    text = textInput.ifBlank { if (isRtl) "جعبه متن جدید" else "New Text Box" },
                                    zIndex = SlidesPhase2Engine.nextZIndex(objects)
                                )
                            )
                            onDismiss()
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = SlidesAccent),
                        modifier = Modifier.weight(1f)
                    ) { Text(if (isRtl) "جعبه متن" else "Text Box", fontSize = 11.5.sp) }

                    OutlinedButton(
                        onClick = { imagePicker.launch(arrayOf("image/*")) },
                        modifier = Modifier.weight(1f)
                    ) { Text(if (isRtl) "تصویر گالری" else "Image", fontSize = 11.5.sp, color = palette.text) }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.horizontalScroll(rememberScrollState())) {
                    SlideShapeKind.entries.forEach { kind ->
                        ObjChip(if (isRtl) kind.labelFa else kind.labelEn, palette) {
                            objects.add(
                                SlideObject(
                                    type = SlideObjectType.SHAPE,
                                    width = 110f,
                                    height = 80f,
                                    bgHex = 0xFFC43E1C,
                                    shapeKind = kind,
                                    zIndex = SlidesPhase2Engine.nextZIndex(objects)
                                )
                            )
                            onDismiss()
                        }
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    ObjChip(if (isRtl) "جدول" else "Table", palette) {
                        objects.add(
                            SlideObject(
                                type = SlideObjectType.TABLE,
                                width = 180f,
                                height = 90f,
                                tableRows = listOf(listOf("شرح", "مقدار"), listOf("آیتم ۱", "۱۲۰"), listOf("آیتم ۲", "۲۴۰")),
                                zIndex = SlidesPhase2Engine.nextZIndex(objects)
                            )
                        )
                        onDismiss()
                    }
                    ObjChip(if (isRtl) "نمودار" else "Chart", palette) {
                        objects.add(
                            SlideObject(
                                type = SlideObjectType.CHART,
                                width = 170f,
                                height = 100f,
                                chartValues = listOf(40f, 85f, 55f, 95f),
                                zIndex = SlidesPhase2Engine.nextZIndex(objects)
                            )
                        )
                        onDismiss()
                    }
                    ObjChip("⭐", palette) {
                        objects.add(
                            SlideObject(
                                type = SlideObjectType.EMOJI,
                                width = 60f,
                                height = 60f,
                                text = "⭐",
                                zIndex = SlidesPhase2Engine.nextZIndex(objects)
                            )
                        )
                        onDismiss()
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(
                        value = linkInput,
                        onValueChange = { linkInput = it },
                        label = { Text(if (isRtl) "لینک" else "Link URL") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    ObjChip(if (isRtl) "درج" else "Add", palette) {
                        objects.add(
                            SlideObject(
                                type = SlideObjectType.LINK,
                                width = 150f,
                                height = 40f,
                                text = textInput.ifBlank { linkInput },
                                linkUrl = linkInput,
                                zIndex = SlidesPhase2Engine.nextZIndex(objects)
                            )
                        )
                        onDismiss()
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text(if (isRtl) "بستن" else "Close", color = palette.textMuted) }
        }
    )
}

@Composable
private fun ObjChip(label: String, palette: AppPalette, onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(6.dp),
        color = palette.surface,
        modifier = Modifier.border(1.dp, palette.border, RoundedCornerShape(6.dp))
    ) {
        Text(
            text = label,
            color = palette.text,
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp)
        )
    }
}
