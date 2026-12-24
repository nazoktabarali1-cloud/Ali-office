package com.office.suite.ui

import android.widget.Toast
import androidx.compose.animation.*
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.office.suite.AppPalette
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

private val SlidesAccent = Color(0xFFC43E1C)

private data class SlideItem(
    val id: Long = System.nanoTime(),
    val title: String,
    val body: String,
    val body2: String = "",
    val layout: String = "content", // title | content | twocol | blank
    val notes: String = "",
    val bgHex: String = "#FFFFFF",
    val textHex: String = "#111827",
    val transition: String = "fade" // none | fade | slide
)

private fun parseHexColor(hex: String, fallback: Color): Color {
    return try {
        Color(android.graphics.Color.parseColor(hex))
    } catch (_: Exception) {
        fallback
    }
}

@Composable
fun SlidesScreen(
    palette: AppPalette,
    isRtl: Boolean
) {
    val context = LocalContext.current
    var deckTitle by remember { mutableStateOf(if (isRtl) "ارائه۱" else "Presentation1") }
    var activeRibbonTab by remember { mutableStateOf("Home") }
    var showNotes by remember { mutableStateOf(true) }
    var isPresenting by remember { mutableStateOf(false) }
    var presentIndex by remember { mutableStateOf(0) }

    val slides = remember {
        mutableStateListOf(
            SlideItem(
                title = if (isRtl) "عنوان ارائه" else "Presentation Title",
                body = if (isRtl) "زیرعنوان یا نام ارائه‌دهنده" else "Subtitle or presenter name",
                layout = "title",
                notes = if (isRtl) "خوش‌آمدگویی و معرفی موضوع..." else "Welcome remarks...",
                bgHex = "#FFFFFF",
                textHex = "#111827",
                transition = "fade"
            ),
            SlideItem(
                title = if (isRtl) "فهرست مطالب" else "Agenda",
                body = if (isRtl) "• معرفی و اهداف\n• شاخص‌های کلیدی\n• جمع‌بندی و گام بعدی"
                else "• Overview & Goals\n• Key Metrics\n• Next Steps",
                layout = "content",
                bgHex = "#F8FAFC",
                textHex = "#111827",
                transition = "slide"
            )
        )
    }

    var activeIndex by remember { mutableStateOf(0) }
    val safeIndex = activeIndex.coerceIn(0, slides.lastIndex)
    val currentSlide = slides[safeIndex]

    fun updateCurrent(transform: (SlideItem) -> SlideItem) {
        slides[safeIndex] = transform(slides[safeIndex])
    }

    fun addSlide() {
        val nextNum = slides.size + 1
        slides.add(
            SlideItem(
                title = if (isRtl) "اسلاید $nextNum" else "Slide $nextNum",
                body = if (isRtl) "• نکته جدید" else "• New point",
                layout = "content",
                bgHex = currentSlide.bgHex,
                textHex = currentSlide.textHex,
                transition = currentSlide.transition
            )
        )
        activeIndex = slides.lastIndex
    }

    fun duplicateSlide() {
        val copy = currentSlide.copy(id = System.nanoTime())
        slides.add(safeIndex + 1, copy)
        activeIndex = safeIndex + 1
    }

    fun deleteSlide() {
        if (slides.size <= 1) return
        slides.removeAt(safeIndex)
        activeIndex = (safeIndex - 1).coerceAtLeast(0)
    }

    fun moveSlide(delta: Int) {
        val target = safeIndex + delta
        if (target !in slides.indices) return
        val temp = slides[safeIndex]
        slides[safeIndex] = slides[target]
        slides[target] = temp
        activeIndex = target
    }

    fun applyTheme(bgHex: String, textHex: String) {
        for (i in slides.indices) {
            slides[i] = slides[i].copy(bgHex = bgHex, textHex = textHex)
        }
    }

    fun saveDeckJson() {
        try {
            val arr = JSONArray()
            slides.forEach { s ->
                arr.put(
                    JSONObject().apply {
                        put("title", s.title)
                        put("body", s.body)
                        put("body2", s.body2)
                        put("layout", s.layout)
                        put("notes", s.notes)
                        put("bgHex", s.bgHex)
                        put("textHex", s.textHex)
                        put("transition", s.transition)
                    }
                )
            }
            val safeName = deckTitle.replace(Regex("[^\\p{L}\\p{N}_-]+"), "_").ifBlank { "Presentation1" }
            val file = File(context.getExternalFilesDir(null) ?: context.filesDir, "$safeName.json")
            file.writeText(arr.toString(2))
            Toast.makeText(
                context,
                if (isRtl) "ذخیره شد: ${file.name}" else "Saved: ${file.name}",
                Toast.LENGTH_SHORT
            ).show()
        } catch (e: Exception) {
            Toast.makeText(context, "Error: ${e.message}", Toast.LENGTH_SHORT).show()
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(palette.bg)
    ) {
        // Quick Access Bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(palette.surface)
                .border(1.dp, palette.border)
                .padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            BasicTextField(
                value = deckTitle,
                onValueChange = { deckTitle = it },
                singleLine = true,
                textStyle = TextStyle(
                    color = palette.text,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold
                ),
                cursorBrush = SolidColor(SlidesAccent),
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = 6.dp)
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(
                    onClick = {
                        presentIndex = 0
                        isPresenting = true
                    },
                    modifier = Modifier.size(34.dp)
                ) {
                    Icon(
                        Icons.Default.PlayArrow,
                        contentDescription = "Present",
                        tint = SlidesAccent,
                        modifier = Modifier.size(20.dp)
                    )
                }
                IconButton(onClick = { saveDeckJson() }, modifier = Modifier.size(34.dp)) {
                    Icon(
                        Icons.Default.Save,
                        contentDescription = "Save",
                        tint = SlidesAccent,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }

        // Ribbon Tabs
        val tabs = listOf("Home", "Insert", "Design", "Transitions", "Slide Show")
        val tabsFa = mapOf(
            "Home" to "خانه",
            "Insert" to "درج",
            "Design" to "طراحی",
            "Transitions" to "ترنزیشن",
            "Slide Show" to "نمایش"
        )
        ScrollableTabRow(
            selectedTabIndex = tabs.indexOf(activeRibbonTab).coerceAtLeast(0),
            containerColor = palette.surface,
            contentColor = SlidesAccent,
            edgePadding = 6.dp
        ) {
            tabs.forEach { tab ->
                val selected = activeRibbonTab == tab
                Tab(
                    selected = selected,
                    onClick = { activeRibbonTab = tab },
                    text = {
                        Text(
                            text = if (isRtl) tabsFa[tab] ?: tab else tab,
                            fontSize = 12.sp,
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                            color = if (selected) SlidesAccent else palette.textMuted
                        )
                    }
                )
            }
        }

        // Ribbon Toolbar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(palette.card)
                .border(1.dp, palette.border)
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 8.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            when (activeRibbonTab) {
                "Home" -> {
                    SlidesActionChip(if (isRtl) "اسلاید جدید +" else "New Slide +", palette) { addSlide() }
                    SlidesActionChip(if (isRtl) "کپی" else "Duplicate", palette) { duplicateSlide() }
                    SlidesActionChip(if (isRtl) "حذف" else "Delete", palette) { deleteSlide() }
                    VerticalDivider(modifier = Modifier.height(22.dp), color = palette.border)
                    SlidesActionChip(if (isRtl) "↑ قبل" else "↑ Up", palette) { moveSlide(-1) }
                    SlidesActionChip(if (isRtl) "↓ بعد" else "↓ Down", palette) { moveSlide(1) }
                    VerticalDivider(modifier = Modifier.height(22.dp), color = palette.border)
                    SlidesToggleChip(if (isRtl) "یادداشت" else "Notes", showNotes, palette) { showNotes = !showNotes }
                }

                "Insert" -> {
                    SlidesActionChip(if (isRtl) "عنوان" else "Title", palette) {
                        updateCurrent { it.copy(layout = "title") }
                    }
                    SlidesActionChip(if (isRtl) "عنوان و متن" else "Content", palette) {
                        updateCurrent { it.copy(layout = "content") }
                    }
                    SlidesActionChip(if (isRtl) "دو ستونه" else "Two Col", palette) {
                        updateCurrent {
                            it.copy(
                                layout = "twocol",
                                body2 = it.body2.ifBlank { if (isRtl) "• ستون دوم" else "• Right column" }
                            )
                        }
                    }
                    SlidesActionChip(if (isRtl) "خالی" else "Blank", palette) {
                        updateCurrent { it.copy(layout = "blank") }
                    }
                    VerticalDivider(modifier = Modifier.height(22.dp), color = palette.border)
                    SlidesActionChip(if (isRtl) "• بولت" else "• Bullet", palette) {
                        updateCurrent { it.copy(body = it.body + "\n• ") }
                    }
                }

                "Design" -> {
                    SlidesThemeChip(if (isRtl) "سفید" else "Light", Color.White, "#FFFFFF", currentSlide.bgHex) {
                        applyTheme("#FFFFFF", "#111827")
                    }
                    SlidesThemeChip(if (isRtl) "خاکستری" else "Slate", Color(0xFFF1F5F9), "#F1F5F9", currentSlide.bgHex) {
                        applyTheme("#F1F5F9", "#0F172A")
                    }
                    SlidesThemeChip(if (isRtl) "آبی ملایم" else "Ocean", Color(0xFFEFF6FF), "#EFF6FF", currentSlide.bgHex) {
                        applyTheme("#EFF6FF", "#1E3A8A")
                    }
                    SlidesThemeChip(if (isRtl) "گرم" else "Warm", Color(0xFFFEF3C7), "#FEF3C7", currentSlide.bgHex) {
                        applyTheme("#FEF3C7", "#78350F")
                    }
                    SlidesThemeChip(if (isRtl) "تاریک" else "Dark", Color(0xFF1E293B), "#1E293B", currentSlide.bgHex) {
                        applyTheme("#1E293B", "#F8FAFC")
                    }
                    SlidesThemeChip(if (isRtl) "مشکی" else "AMOLED", Color(0xFF000000), "#000000", currentSlide.bgHex) {
                        applyTheme("#000000", "#FFFFFF")
                    }
                }

                "Transitions" -> {
                    SlidesToggleChip(if (isRtl) "بدون افکت" else "None", currentSlide.transition == "none", palette) {
                        updateCurrent { it.copy(transition = "none") }
                    }
                    SlidesToggleChip("Fade", currentSlide.transition == "fade", palette) {
                        updateCurrent { it.copy(transition = "fade") }
                    }
                    SlidesToggleChip("Slide", currentSlide.transition == "slide", palette) {
                        updateCurrent { it.copy(transition = "slide") }
                    }
                }

                "Slide Show" -> {
                    SlidesActionChip(if (isRtl) "▶ از ابتدا" else "▶ From Start", palette) {
                        presentIndex = 0
                        isPresenting = true
                    }
                    SlidesActionChip(if (isRtl) "⏯ از همین اسلاید" else "⏯ From Current", palette) {
                        presentIndex = safeIndex
                        isPresenting = true
                    }
                }
            }
        }

        // Slide Editor Stage (16:9)
        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .background(palette.bg)
                .verticalScroll(rememberScrollState())
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            val slideBg = parseHexColor(currentSlide.bgHex, Color.White)
            val slideFg = parseHexColor(currentSlide.textHex, Color(0xFF111827))

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(16f / 9f)
                    .clip(RoundedCornerShape(8.dp))
                    .background(slideBg)
                    .border(1.5.dp, palette.border, RoundedCornerShape(8.dp))
                    .padding(horizontal = 20.dp, vertical = 16.dp),
                verticalArrangement = if (currentSlide.layout == "title") Arrangement.Center else Arrangement.spacedBy(8.dp)
            ) {
                if (currentSlide.layout != "blank") {
                    BasicTextField(
                        value = currentSlide.title,
                        onValueChange = { v -> updateCurrent { it.copy(title = v) } },
                        singleLine = true,
                        cursorBrush = SolidColor(SlidesAccent),
                        textStyle = TextStyle(
                            color = slideFg,
                            fontSize = if (currentSlide.layout == "title") 22.sp else 18.sp,
                            fontWeight = FontWeight.Bold,
                            textAlign = if (currentSlide.layout == "title") TextAlign.Center else if (isRtl) TextAlign.Right else TextAlign.Left
                        ),
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                if (currentSlide.layout == "twocol") {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        BasicTextField(
                            value = currentSlide.body,
                            onValueChange = { v -> updateCurrent { it.copy(body = v) } },
                            cursorBrush = SolidColor(SlidesAccent),
                            textStyle = TextStyle(
                                color = slideFg.copy(alpha = 0.9f),
                                fontSize = 13.sp,
                                lineHeight = 19.sp
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight()
                                .border(0.5.dp, slideFg.copy(alpha = 0.18f), RoundedCornerShape(4.dp))
                                .padding(6.dp)
                        )
                        BasicTextField(
                            value = currentSlide.body2,
                            onValueChange = { v -> updateCurrent { it.copy(body2 = v) } },
                            cursorBrush = SolidColor(SlidesAccent),
                            textStyle = TextStyle(
                                color = slideFg.copy(alpha = 0.9f),
                                fontSize = 13.sp,
                                lineHeight = 19.sp
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight()
                                .border(0.5.dp, slideFg.copy(alpha = 0.18f), RoundedCornerShape(4.dp))
                                .padding(6.dp)
                        )
                    }
                } else {
                    BasicTextField(
                        value = currentSlide.body,
                        onValueChange = { v -> updateCurrent { it.copy(body = v) } },
                        cursorBrush = SolidColor(SlidesAccent),
                        textStyle = TextStyle(
                            color = slideFg.copy(alpha = 0.9f),
                            fontSize = 13.5.sp,
                            lineHeight = 20.sp,
                            textAlign = if (currentSlide.layout == "title") TextAlign.Center else if (isRtl) TextAlign.Right else TextAlign.Left
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .then(if (currentSlide.layout != "title") Modifier.weight(1f) else Modifier.padding(top = 6.dp))
                    )
                }

                // Slide Number Badge
                Text(
                    text = "${safeIndex + 1}",
                    fontSize = 10.sp,
                    color = slideFg.copy(alpha = 0.5f),
                    modifier = Modifier.align(Alignment.End)
                )
            }

            // Speaker Notes
            if (showNotes) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .background(palette.card)
                        .border(1.dp, palette.border, RoundedCornerShape(8.dp))
                        .padding(10.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        text = if (isRtl) "یادداشت سخنران" else "Speaker Notes",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = palette.textMuted
                    )
                    BasicTextField(
                        value = currentSlide.notes,
                        onValueChange = { v -> updateCurrent { it.copy(notes = v) } },
                        cursorBrush = SolidColor(SlidesAccent),
                        textStyle = TextStyle(
                            color = palette.text,
                            fontSize = 12.5.sp,
                            lineHeight = 18.sp
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .defaultMinSize(minHeight = 54.dp)
                    )
                }
            }
        }

        // Thumbnails Strip
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(palette.surface)
                .border(1.dp, palette.border)
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 10.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            slides.forEachIndexed { idx, slide ->
                val isSelected = idx == safeIndex
                val bg = parseHexColor(slide.bgHex, Color.White)
                val fg = parseHexColor(slide.textHex, Color(0xFF111827))

                Box(
                    modifier = Modifier
                        .width(96.dp)
                        .aspectRatio(16f / 9f)
                        .clip(RoundedCornerShape(5.dp))
                        .background(bg)
                        .border(
                            width = if (isSelected) 2.dp else 1.dp,
                            color = if (isSelected) SlidesAccent else palette.border,
                            shape = RoundedCornerShape(5.dp)
                        )
                        .clickable { activeIndex = idx }
                        .padding(6.dp)
                ) {
                    Text(
                        text = "${idx + 1}",
                        fontSize = 8.sp,
                        color = fg.copy(alpha = 0.6f),
                        modifier = Modifier.align(Alignment.TopStart)
                    )
                    Text(
                        text = slide.title.ifBlank { "Untitled" },
                        fontSize = 9.sp,
                        fontWeight = FontWeight.Bold,
                        color = fg,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.align(Alignment.Center)
                    )
                }
            }

            Box(
                modifier = Modifier
                    .width(56.dp)
                    .aspectRatio(16f / 9f)
                    .clip(RoundedCornerShape(5.dp))
                    .background(palette.card)
                    .border(1.dp, SlidesAccent, RoundedCornerShape(5.dp))
                    .clickable { addSlide() },
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    Icons.Default.Add,
                    contentDescription = "Add Slide",
                    tint = SlidesAccent,
                    modifier = Modifier.size(20.dp)
                )
            }
        }

        // Status Bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(palette.surface)
                .border(1.dp, palette.border)
                .padding(horizontal = 12.dp, vertical = 5.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = if (isRtl) "اسلاید ${safeIndex + 1} از ${slides.size}" else "Slide ${safeIndex + 1} of ${slides.size}",
                fontSize = 11.sp,
                color = palette.textMuted
            )
            Text(
                text = "${currentSlide.layout}  |  ${currentSlide.transition}",
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                color = SlidesAccent
            )
        }
    }

    // Full-Screen Slideshow Presentation Dialog
    if (isPresenting) {
        Dialog(
            onDismissRequest = { isPresenting = false },
            properties = DialogProperties(usePlatformDefaultWidth = false)
        ) {
            val pIdx = presentIndex.coerceIn(0, slides.lastIndex)
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black)
                    .padding(16.dp)
            ) {
                AnimatedContent(
                    targetState = pIdx,
                    transitionSpec = {
                        when (slides[targetState].transition) {
                            "slide" -> (slideInHorizontally(tween(320)) { it / 2 } + fadeIn(tween(250))) togetherWith
                                    (slideOutHorizontally(tween(250)) { -it / 2 } + fadeOut(tween(200)))
                            "fade" -> fadeIn(tween(320)) togetherWith fadeOut(tween(220))
                            else -> EnterTransition.None togetherWith ExitTransition.None
                        }
                    },
                    label = "slideshow",
                    modifier = Modifier.align(Alignment.Center)
                ) { idx ->
                    val s = slides[idx]
                    val bg = parseHexColor(s.bgHex, Color.White)
                    val fg = parseHexColor(s.textHex, Color(0xFF111827))

                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .aspectRatio(16f / 9f)
                            .clip(RoundedCornerShape(8.dp))
                            .background(bg)
                            .padding(24.dp),
                        verticalArrangement = Arrangement.Center,
                        horizontalAlignment = if (s.layout == "title") Alignment.CenterHorizontally else Alignment.Start
                    ) {
                        if (s.layout != "blank") {
                            Text(
                                text = s.title,
                                color = fg,
                                fontSize = 24.sp,
                                fontWeight = FontWeight.Bold,
                                textAlign = if (s.layout == "title") TextAlign.Center else TextAlign.Start
                            )
                            Spacer(modifier = Modifier.height(12.dp))
                        }
                        if (s.layout == "twocol") {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(16.dp)
                            ) {
                                Text(text = s.body, color = fg.copy(alpha = 0.9f), fontSize = 15.sp, modifier = Modifier.weight(1f))
                                Text(text = s.body2, color = fg.copy(alpha = 0.9f), fontSize = 15.sp, modifier = Modifier.weight(1f))
                            }
                        } else {
                            Text(
                                text = s.body,
                                color = fg.copy(alpha = 0.9f),
                                fontSize = 15.sp,
                                lineHeight = 22.sp,
                                textAlign = if (s.layout == "title") TextAlign.Center else TextAlign.Start
                            )
                        }
                    }
                }

                // Controls Bar
                Row(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(bottom = 12.dp)
                        .clip(RoundedCornerShape(24.dp))
                        .background(Color.White.copy(alpha = 0.14f))
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    TextButton(
                        onClick = { if (presentIndex > 0) presentIndex-- },
                        enabled = presentIndex > 0
                    ) {
                        Text(if (isRtl) "قبلی" else "Prev", color = Color.White)
                    }
                    Text(
                        text = "${pIdx + 1} / ${slides.size}",
                        color = Color.White,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold
                    )
                    TextButton(
                        onClick = { if (presentIndex < slides.lastIndex) presentIndex++ },
                        enabled = presentIndex < slides.lastIndex
                    ) {
                        Text(if (isRtl) "بعدی" else "Next", color = Color.White)
                    }
                    TextButton(onClick = { isPresenting = false }) {
                        Text(if (isRtl) "خروج" else "Exit", color = Color(0xFFFCA5A5))
                    }
                }
            }
        }
    }
}

@Composable
private fun SlidesToggleChip(
    label: String,
    active: Boolean,
    palette: AppPalette,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(6.dp),
        color = if (active) SlidesAccent.copy(alpha = if (palette.isDark) 0.38f else 0.16f) else palette.surface,
        modifier = Modifier.border(
            1.dp,
            if (active) SlidesAccent else palette.border,
            RoundedCornerShape(6.dp)
        )
    ) {
        Text(
            text = label,
            color = if (active) SlidesAccent else palette.text,
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
        )
    }
}

@Composable
private fun SlidesActionChip(
    label: String,
    palette: AppPalette,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(6.dp),
        color = palette.surface,
        modifier = Modifier.border(1.dp, palette.border, RoundedCornerShape(6.dp))
    ) {
        Text(
            text = label,
            color = palette.text,
            fontSize = 12.sp,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
        )
    }
}

@Composable
private fun SlidesThemeChip(
    label: String,
    swatch: Color,
    hex: String,
    activeHex: String,
    onClick: () -> Unit
) {
    val active = hex.equals(activeHex, ignoreCase = true)
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(6.dp),
        color = if (active) SlidesAccent.copy(alpha = 0.22f) else Color.Transparent,
        modifier = Modifier.border(
            1.dp,
            if (active) SlidesAccent else Color.Gray.copy(alpha = 0.4f),
            RoundedCornerShape(6.dp)
        )
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(14.dp)
                    .clip(RoundedCornerShape(3.dp))
                    .background(swatch)
                    .border(0.5.dp, Color.Gray, RoundedCornerShape(3.dp))
            )
            Text(text = label, fontSize = 11.5.sp, color = Color.Unspecified)
        }
    }
}
