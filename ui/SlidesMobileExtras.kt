package com.office.suite.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.office.suite.AppPalette
import kotlinx.coroutines.delay

private val SlidesMobAccent = Color(0xFFC43E1C)

/**
 * تنظیمات نمایش پاورپوینت برای صفحه‌نمایش گوشی
 */
data class SlidesMobileDisplayConfig(
    val outlineViewMode: Boolean = false,
    val fontScale: Float = 1.0f, // 0.85 .. 1.4
    val showSlideNumber: Boolean = true,
    val showNotesInOutline: Boolean = true,
    val autoAdvanceSeconds: Int = 5
)

/**
 * 1) نمای کارتی و فهرستی اسلایدها (Outline View) — بسیار خوانا روی گوشی
 */
@Composable
fun SlidesMobileOutlineView(
    slides: List<SlideExportModel>,
    activeIndex: Int,
    displayConfig: SlidesMobileDisplayConfig,
    palette: AppPalette,
    isRtl: Boolean,
    onSelectSlide: (Int) -> Unit,
    onEditSlide: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .background(palette.bg)
            .padding(horizontal = 12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        contentPadding = PaddingValues(vertical = 12.dp)
    ) {
        itemsIndexed(slides) { idx, slide ->
            val isSelected = idx == activeIndex
            val bg = try {
                Color(android.graphics.Color.parseColor(slide.bgHex))
            } catch (_: Exception) {
                Color.White
            }
            val fg = try {
                Color(android.graphics.Color.parseColor(slide.textHex))
            } catch (_: Exception) {
                Color(0xFF111827)
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(palette.card)
                    .border(
                        width = if (isSelected) 2.dp else 1.dp,
                        color = if (isSelected) SlidesMobAccent else palette.border,
                        shape = RoundedCornerShape(12.dp)
                    )
                    .clickable { onSelectSlide(idx) }
                    .padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(24.dp)
                                .clip(RoundedCornerShape(6.dp))
                                .background(if (isSelected) SlidesMobAccent else SlidesMobAccent.copy(alpha = 0.16f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "${idx + 1}",
                                color = if (isSelected) Color.White else SlidesMobAccent,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        Text(
                            text = slide.title.ifBlank { if (isRtl) "بدون عنوان" else "Untitled" },
                            color = palette.text,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(14.dp)
                                .clip(RoundedCornerShape(3.dp))
                                .background(bg)
                                .border(0.5.dp, palette.border, RoundedCornerShape(3.dp))
                        )
                        Text(
                            text = if (isRtl) "ویرایش" else "Edit",
                            color = SlidesMobAccent,
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .clickable { onEditSlide(idx) }
                                .padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                }

                if (slide.body.isNotBlank()) {
                    Text(
                        text = slide.body,
                        color = palette.text.copy(alpha = 0.85f),
                        fontSize = (12.5f * displayConfig.fontScale).sp,
                        lineHeight = (18f * displayConfig.fontScale).sp,
                        maxLines = 4,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .background(bg.copy(alpha = if (palette.isDark) 0.16f else 0.7f))
                            .border(0.5.dp, fg.copy(alpha = 0.12f), RoundedCornerShape(8.dp))
                            .padding(horizontal = 10.dp, vertical = 8.dp)
                    )
                }

                if (displayConfig.showNotesInOutline && slide.notes.isNotBlank()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(6.dp))
                            .background(palette.surface)
                            .padding(horizontal = 8.dp, vertical = 5.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.Top
                    ) {
                        Text(
                            text = if (isRtl) "یادداشت:" else "Notes:",
                            color = palette.textMuted,
                            fontSize = 10.5.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = slide.notes,
                            color = palette.textMuted,
                            fontSize = 11.sp,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}

/**
 * 2) نوار قالب‌بندی سریع و لمسی متن اسلاید
 */
@Composable
fun SlidesQuickFormatBar(
    fontScale: Float,
    alignment: TextAlign,
    palette: AppPalette,
    isRtl: Boolean,
    onFontScaleChange: (Float) -> Unit,
    onAlignmentChange: (TextAlign) -> Unit,
    onInsertBullet: () -> Unit,
    onInsertNumbered: () -> Unit,
    onOpenSorter: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(palette.surface)
            .border(1.dp, palette.border)
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 8.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        SlidesMobChip("A-", false, palette) {
            onFontScaleChange((fontScale - 0.1f).coerceAtLeast(0.8f))
        }
        Text(
            text = "${(fontScale * 100).toInt()}%",
            color = palette.text,
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold
        )
        SlidesMobChip("A+", false, palette) {
            onFontScaleChange((fontScale + 0.1f).coerceAtMost(1.4f))
        }
        VerticalDivider(modifier = Modifier.height(20.dp), color = palette.border)
        SlidesMobChip("R", alignment == TextAlign.Right, palette) { onAlignmentChange(TextAlign.Right) }
        SlidesMobChip("C", alignment == TextAlign.Center, palette) { onAlignmentChange(TextAlign.Center) }
        SlidesMobChip("L", alignment == TextAlign.Left, palette) { onAlignmentChange(TextAlign.Left) }
        VerticalDivider(modifier = Modifier.height(20.dp), color = palette.border)
        SlidesMobChip(if (isRtl) "• بولت" else "• Bullet", false, palette, onInsertBullet)
        SlidesMobChip(if (isRtl) "1. لیست" else "1. List", false, palette, onInsertNumbered)
        VerticalDivider(modifier = Modifier.height(20.dp), color = palette.border)
        SlidesMobChip(if (isRtl) "چیدمان" else "Sorter", false, palette, onOpenSorter)
    }
}

/**
 * 3) دیالوگ مرتب‌ساز شبکه‌ای اسلایدها (Slide Sorter)
 */
@Composable
fun SlidesSorterDialog(
    slides: List<SlideExportModel>,
    activeIndex: Int,
    palette: AppPalette,
    isRtl: Boolean,
    onSelect: (Int) -> Unit,
    onMove: (index: Int, delta: Int) -> Unit,
    onDuplicate: (Int) -> Unit,
    onDelete: (Int) -> Unit,
    onAddNew: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = palette.card,
        title = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = if (isRtl) "مرتب‌ساز اسلایدها (${slides.size})" else "Slide Sorter (${slides.size})",
                    color = palette.text,
                    fontWeight = FontWeight.Bold,
                    fontSize = 15.5.sp
                )
                TextButton(onClick = onAddNew) {
                    Text(if (isRtl) "+ جدید" else "+ New", color = SlidesMobAccent, fontWeight = FontWeight.Bold)
                }
            }
        },
        text = {
            LazyVerticalGrid(
                columns = GridCells.Fixed(2),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 320.dp)
            ) {
                itemsIndexed(slides) { idx, slide ->
                    val isSel = idx == activeIndex
                    val bg = try { Color(android.graphics.Color.parseColor(slide.bgHex)) } catch (_: Exception) { Color.White }
                    val fg = try { Color(android.graphics.Color.parseColor(slide.textHex)) } catch (_: Exception) { Color.Black }

                    Column(
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(palette.surface)
                            .border(
                                width = if (isSel) 2.dp else 1.dp,
                                color = if (isSel) SlidesMobAccent else palette.border,
                                shape = RoundedCornerShape(8.dp)
                            )
                            .padding(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .aspectRatio(16f / 9f)
                                .clip(RoundedCornerShape(5.dp))
                                .background(bg)
                                .clickable {
                                    onSelect(idx)
                                    onDismiss()
                                }
                                .padding(6.dp)
                        ) {
                            Text(
                                text = "${idx + 1}",
                                color = fg.copy(alpha = 0.65f),
                                fontSize = 9.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.align(Alignment.TopStart)
                            )
                            Text(
                                text = slide.title.ifBlank { "Untitled" },
                                color = fg,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                textAlign = TextAlign.Center,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.align(Alignment.Center)
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "↑",
                                color = if (idx > 0) palette.text else palette.textMuted.copy(alpha = 0.4f),
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier
                                    .clickable(enabled = idx > 0) { onMove(idx, -1) }
                                    .padding(horizontal = 4.dp)
                            )
                            Text(
                                text = "↓",
                                color = if (idx < slides.lastIndex) palette.text else palette.textMuted.copy(alpha = 0.4f),
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier
                                    .clickable(enabled = idx < slides.lastIndex) { onMove(idx, 1) }
                                    .padding(horizontal = 4.dp)
                            )
                            Text(
                                text = "⧉",
                                color = SlidesMobAccent,
                                fontSize = 12.sp,
                                modifier = Modifier
                                    .clickable { onDuplicate(idx) }
                                    .padding(horizontal = 4.dp)
                            )
                            Text(
                                text = "✕",
                                color = if (slides.size > 1) Color(0xFFEF4444) else palette.textMuted.copy(alpha = 0.4f),
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier
                                    .clickable(enabled = slides.size > 1) { onDelete(idx) }
                                    .padding(horizontal = 4.dp)
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = onDismiss,
                colors = ButtonDefaults.buttonColors(containerColor = SlidesMobAccent)
            ) {
                Text(if (isRtl) "بستن" else "Close")
            }
        }
    )
}

/**
 * 4) دیالوگ تنظیمات نمایش موبایل پاورپوینت
 */
@Composable
fun SlidesMobileDisplayDialog(
    current: SlidesMobileDisplayConfig,
    palette: AppPalette,
    isRtl: Boolean,
    onApply: (SlidesMobileDisplayConfig) -> Unit,
    onDismiss: () -> Unit
) {
    var cfg by remember { mutableStateOf(current) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = palette.card,
        title = {
            Text(
                text = if (isRtl) "تنظیمات نمایش در گوشی" else "Mobile Display Settings",
                color = palette.text,
                fontWeight = FontWeight.Bold,
                fontSize = 15.5.sp
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = (if (isRtl) "مقیاس متن اسلاید: " else "Slide Text Scale: ") + "${(cfg.fontScale * 100).toInt()}%",
                    color = palette.textMuted,
                    fontSize = 12.sp
                )
                Slider(
                    value = cfg.fontScale,
                    onValueChange = { cfg = cfg.copy(fontScale = it) },
                    valueRange = 0.8f..1.4f,
                    colors = SliderDefaults.colors(thumbColor = SlidesMobAccent, activeTrackColor = SlidesMobAccent)
                )

                Text(
                    text = (if (isRtl) "زمان تعویض خودکار در ارائه: " else "Auto-advance: ") + "${cfg.autoAdvanceSeconds}s",
                    color = palette.textMuted,
                    fontSize = 12.sp
                )
                Slider(
                    value = cfg.autoAdvanceSeconds.toFloat(),
                    onValueChange = { cfg = cfg.copy(autoAdvanceSeconds = it.toInt()) },
                    valueRange = 2f..20f,
                    colors = SliderDefaults.colors(thumbColor = SlidesMobAccent, activeTrackColor = SlidesMobAccent)
                )

                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(
                        checked = cfg.outlineViewMode,
                        onCheckedChange = { cfg = cfg.copy(outlineViewMode = it) },
                        colors = CheckboxDefaults.colors(checkedColor = SlidesMobAccent)
                    )
                    Text(
                        if (isRtl) "نمای کارتی / فهرستی (مناسب گوشی)" else "Outline / Cards View",
                        color = palette.text,
                        fontSize = 12.5.sp
                    )
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(
                        checked = cfg.showSlideNumber,
                        onCheckedChange = { cfg = cfg.copy(showSlideNumber = it) },
                        colors = CheckboxDefaults.colors(checkedColor = SlidesMobAccent)
                    )
                    Text(
                        if (isRtl) "نمایش شماره اسلاید" else "Show slide numbers",
                        color = palette.text,
                        fontSize = 12.5.sp
                    )
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(
                        checked = cfg.showNotesInOutline,
                        onCheckedChange = { cfg = cfg.copy(showNotesInOutline = it) },
                        colors = CheckboxDefaults.colors(checkedColor = SlidesMobAccent)
                    )
                    Text(
                        if (isRtl) "نمایش یادداشت در نمای کارتی" else "Show notes in outline",
                        color = palette.text,
                        fontSize = 12.5.sp
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onApply(cfg); onDismiss() },
                colors = ButtonDefaults.buttonColors(containerColor = SlidesMobAccent)
            ) {
                Text(if (isRtl) "اعمال" else "Apply")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(if (isRtl) "بستن" else "Cancel", color = palette.textMuted)
            }
        }
    )
}

/**
 * 5) نوار کنترل لمسی و پخش خودکار برای حالت ارائه در گوشی
 */
@Composable
fun SlidesAutoPlayControls(
    currentIndex: Int,
    totalSlides: Int,
    autoAdvanceSeconds: Int,
    isRtl: Boolean,
    onPrev: () -> Unit,
    onNext: () -> Unit,
    onExit: () -> Unit,
    modifier: Modifier = Modifier
) {
    var autoPlay by remember { mutableStateOf(false) }

    LaunchedEffect(autoPlay, currentIndex, totalSlides, autoAdvanceSeconds) {
        if (autoPlay && totalSlides > 1) {
            delay(autoAdvanceSeconds * 1000L)
            if (currentIndex < totalSlides - 1) onNext() else autoPlay = false
        }
    }

    val progress = if (totalSlides > 0) (currentIndex + 1).toFloat() / totalSlides else 0f

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        LinearProgressIndicator(
            progress = { progress },
            color = SlidesMobAccent,
            trackColor = Color.White.copy(alpha = 0.2f),
            modifier = Modifier
                .fillMaxWidth()
                .height(4.dp)
                .clip(RoundedCornerShape(4.dp))
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(24.dp))
                .background(Color.White.copy(alpha = 0.14f))
                .padding(horizontal = 10.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            TextButton(onClick = onPrev, enabled = currentIndex > 0) {
                Text(if (isRtl) "قبلی" else "Prev", color = Color.White, fontSize = 12.sp)
            }
            TextButton(onClick = { autoPlay = !autoPlay }) {
                Text(
                    text = if (autoPlay) (if (isRtl) "توقف" else "Pause") else (if (isRtl) "پخش خودکار" else "Auto"),
                    color = if (autoPlay) Color(0xFFFDE047) else Color.White,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold
                )
            }
            Text(
                text = "${currentIndex + 1} / $totalSlides",
                color = Color.White,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold
            )
            TextButton(onClick = onNext, enabled = currentIndex < totalSlides - 1) {
                Text(if (isRtl) "بعدی" else "Next", color = Color.White, fontSize = 12.sp)
            }
            TextButton(onClick = onExit) {
                Text(if (isRtl) "خروج" else "Exit", color = Color(0xFFFCA5A5), fontSize = 12.sp)
            }
        }
    }
}

@Composable
private fun SlidesMobChip(
    label: String,
    active: Boolean,
    palette: AppPalette,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(6.dp),
        color = if (active) SlidesMobAccent.copy(alpha = if (palette.isDark) 0.36f else 0.16f) else palette.card,
        modifier = Modifier.border(
            1.dp,
            if (active) SlidesMobAccent else palette.border,
            RoundedCornerShape(6.dp)
        )
    ) {
        Text(
            text = label,
            color = if (active) SlidesMobAccent else palette.text,
            fontSize = 11.5.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
        )
    }
}
