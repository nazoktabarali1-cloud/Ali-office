package com.office.suite.ui

import android.content.Intent
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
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
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.office.suite.AppPalette
import kotlinx.coroutines.launch
import java.util.Locale

private val SlidesAccent = Color(0xFFC43E1C)

@Composable
fun SlidesScreen(
    palette: AppPalette,
    isRtl: Boolean
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    // Phase 1: Presentation state + Auto-save restore
    val initialPres = remember {
        SlidesPhase1Engine.loadAutoSaved(context) ?: ProPresentation(
            title = if (isRtl) "ارائه جدید" else "New Presentation",
            aspect = SlideAspect.WIDE_16_9,
            slides = listOf(
                ProSlide(
                    title = if (isRtl) "عنوان ارائه" else "Presentation Title",
                    body = if (isRtl) "زیرعنوان یا نام ارائه‌دهنده" else "Subtitle or Presenter Name",
                    layout = SlideLayoutType.TITLE,
                    themeId = "amoled"
                )
            )
        )
    }

    var presTitle by remember { mutableStateOf(initialPres.title) }
    var aspect by remember { mutableStateOf(initialPres.aspect) }
    val slides = remember { mutableStateListOf<ProSlide>().apply { addAll(initialPres.slides) } }
    var activeIndex by remember { mutableIntStateOf(0) }
    var activeRibbonTab by remember { mutableStateOf("Home") }
    var busy by remember { mutableStateOf(false) }

    // Phase 2: Floating objects per slide
    val slideObjectsMap = remember { mutableStateMapOf<Long, MutableList<SlideObject>>() }
    var selectedObjectId by remember { mutableStateOf<Long?>(null) }

    // Phase 3: Comments
    val comments = remember { mutableStateListOf<SlideComment>() }

    // Phase 4: Animations & Security
    val animationsMap = remember { mutableStateMapOf<Long, SlideAnimationConfig>() }
    var securityConfig by remember { mutableStateOf(PresentationSecurityConfig()) }

    // Dialog states
    var showInsertDialog by remember { mutableStateOf(false) }
    var showSlideshow by remember { mutableStateOf(false) }
    var showNotesDialog by remember { mutableStateOf(false) }
    var showCommentsDialog by remember { mutableStateOf(false) }
    var showAnimDialog by remember { mutableStateOf(false) }
    var showTemplatesDialog by remember { mutableStateOf(false) }
    var showSecurityDialog by remember { mutableStateOf(false) }
    var showPhase5Dialog by remember { mutableStateOf(false) }
    var showVersionsDialog by remember { mutableStateOf(false) }
    var showHeaderFooterDialog by remember { mutableStateOf(false) }

    val safeIndex = activeIndex.coerceIn(0, (slides.size - 1).coerceAtLeast(0))
    val currentSlide = slides[safeIndex]
    val currentTheme = SlidesPhase1Engine.themeById(currentSlide.themeId)
    val currentObjects = slideObjectsMap.getOrPut(currentSlide.id) { mutableStateListOf() }
    val currentPresentation = remember(presTitle, aspect, slides.toList()) {
        ProPresentation(title = presTitle, aspect = aspect, slides = slides.toList())
    }

    // Phase 1: Auto-save on any change
    LaunchedEffect(presTitle, aspect, slides.toList()) {
        SlidesPhase1Engine.autoSave(context, currentPresentation)
    }

    fun updateCurrentSlide(transform: (ProSlide) -> ProSlide) {
        if (securityConfig.readOnlyLock) {
            Toast.makeText(
                context,
                if (isRtl) "ارائه در حالت فقط‌خواندنی قفل است" else "Presentation is read-only",
                Toast.LENGTH_SHORT
            ).show()
            return
        }
        slides[safeIndex] = transform(slides[safeIndex])
    }

    // Import PPTX / PPT (Apache POI) or ODP (Phase 5)
    val importLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            runCatching {
                context.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            val fileName = uri.lastPathSegment?.substringAfterLast('/') ?: "Imported.pptx"
            val lower = fileName.lowercase(Locale.US)
            busy = true
            scope.launch {
                val result = if (lower.endsWith(".pptx") || lower.endsWith(".ppt")) {
                    SlidesPoiEngine.importPresentation(context, uri, fileName)
                } else {
                    SlidesPhase5Engine.importPresentation(context, uri, fileName)
                }

                result
                    .onSuccess { imported ->
                        presTitle = imported.title
                        aspect = imported.aspect
                        slides.clear()
                        slides.addAll(imported.slides)
                        slideObjectsMap.clear()
                        selectedObjectId = null
                        activeIndex = 0
                        Toast.makeText(
                            context,
                            if (isRtl) "فایل باز شد: ${imported.slides.size} اسلاید"
                            else "Imported ${imported.slides.size} slides",
                            Toast.LENGTH_SHORT
                        ).show()
                    }
                    .onFailure {
                        Toast.makeText(context, "Error: ${it.message}", Toast.LENGTH_LONG).show()
                    }
                busy = false
            }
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
                value = presTitle,
                onValueChange = { if (!securityConfig.readOnlyLock) presTitle = it },
                singleLine = true,
                cursorBrush = SolidColor(SlidesAccent),
                textStyle = TextStyle(color = palette.text, fontSize = 13.sp, fontWeight = FontWeight.Bold),
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = 6.dp)
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(
                    onClick = { importLauncher.launch(arrayOf("*/*")) },
                    modifier = Modifier.size(32.dp)
                ) {
                    Icon(
                        Icons.Default.FolderOpen,
                        contentDescription = "Open PPTX/PPT/ODP",
                        tint = palette.text,
                        modifier = Modifier.size(18.dp)
                    )
                }
                IconButton(
                    onClick = {
                        SlidesPhase1Engine.saveVersionSnapshot(
                            context,
                            currentPresentation,
                            if (isRtl) "نسخه دستی (${slides.size} اسلاید)" else "Snapshot (${slides.size} slides)"
                        )
                        Toast.makeText(
                            context,
                            if (isRtl) "نسخه ذخیره شد" else "Version saved",
                            Toast.LENGTH_SHORT
                        ).show()
                    },
                    modifier = Modifier.size(32.dp)
                ) {
                    Icon(
                        Icons.Default.Save,
                        contentDescription = "Save Snapshot",
                        tint = palette.text,
                        modifier = Modifier.size(18.dp)
                    )
                }
                IconButton(
                    onClick = { showSlideshow = true },
                    modifier = Modifier.size(32.dp)
                ) {
                    Icon(
                        Icons.Default.PlayArrow,
                        contentDescription = "Slideshow",
                        tint = SlidesAccent,
                        modifier = Modifier.size(22.dp)
                    )
                }
            }
        }

        if (busy) {
            LinearProgressIndicator(modifier = Modifier.fillMaxWidth(), color = SlidesAccent)
        }

        // Ribbon Tabs
        val tabs = listOf("Home", "Insert", "Design", "Animate", "Review", "Export")
        val tabsFa = mapOf(
            "Home" to "خانه",
            "Insert" to "درج",
            "Design" to "طراحی",
            "Animate" to "انیمیشن",
            "Review" to "بازبینی",
            "Export" to "خروجی"
        )
        ScrollableTabRow(
            selectedTabIndex = tabs.indexOf(activeRibbonTab).coerceAtLeast(0),
            containerColor = palette.surface,
            contentColor = SlidesAccent,
            edgePadding = 4.dp
        ) {
            tabs.forEach { tab ->
                val selected = activeRibbonTab == tab
                Tab(
                    selected = selected,
                    onClick = { activeRibbonTab = tab },
                    text = {
                        Text(
                            text = if (isRtl) tabsFa[tab] ?: tab else tab,
                            fontSize = 11.5.sp,
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                            color = if (selected) SlidesAccent else palette.textMuted
                        )
                    }
                )
            }
        }

        // Ribbon Content
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(palette.card)
                .border(1.dp, palette.border)
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 8.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            when (activeRibbonTab) {
                "Home" -> {
                    SlideChip(if (isRtl) "+ اسلاید" else "+ Slide", false, palette) {
                        if (!securityConfig.readOnlyLock) {
                            slides.add(
                                safeIndex + 1,
                                ProSlide(
                                    title = if (isRtl) "اسلاید جدید" else "New Slide",
                                    body = if (isRtl) "• نکته اول\n• نکته دوم" else "• Point 1\n• Point 2",
                                    themeId = currentSlide.themeId
                                )
                            )
                            activeIndex = safeIndex + 1
                        }
                    }
                    SlideChip(if (isRtl) "کپی اسلاید" else "Duplicate", false, palette) {
                        if (!securityConfig.readOnlyLock) {
                            activeIndex = SlidesPhase1Engine.duplicateSlide(slides, safeIndex)
                        }
                    }
                    SlideChip(if (isRtl) "حذف اسلاید" else "Delete", false, palette) {
                        if (!securityConfig.readOnlyLock && slides.size > 1) {
                            slides.removeAt(safeIndex)
                            activeIndex = (safeIndex - 1).coerceAtLeast(0)
                        }
                    }
                    SlideChip("B", currentSlide.isBold, palette) { updateCurrentSlide { it.copy(isBold = !it.isBold) } }
                    SlideChip("I", currentSlide.isItalic, palette) { updateCurrentSlide { it.copy(isItalic = !it.isItalic) } }
                    SlideChip("U", currentSlide.isUnderline, palette) { updateCurrentSlide { it.copy(isUnderline = !it.isUnderline) } }
                    SlideChip("A−", false, palette) { updateCurrentSlide { it.copy(fontSizeSp = (it.fontSizeSp - 2).coerceAtLeast(10)) } }
                    SlideChip("A+", false, palette) { updateCurrentSlide { it.copy(fontSizeSp = (it.fontSizeSp + 2).coerceAtMost(36)) } }
                    SlideChip(if (isRtl) "قبلی" else "Move ←", false, palette) {
                        if (!securityConfig.readOnlyLock && safeIndex > 0) {
                            activeIndex = SlidesPhase1Engine.moveSlide(slides, safeIndex, safeIndex - 1)
                        }
                    }
                    SlideChip(if (isRtl) "بعدی" else "Move →", false, palette) {
                        if (!securityConfig.readOnlyLock && safeIndex < slides.lastIndex) {
                            activeIndex = SlidesPhase1Engine.moveSlide(slides, safeIndex, safeIndex + 1)
                        }
                    }
                }
                "Insert" -> {
                    SlideChip(if (isRtl) "درج عنصر (فاز ۲) +" else "Insert Object +", true, palette) {
                        showInsertDialog = true
                    }
                    SlideChip(if (isRtl) "سربرگ / پابرگ" else "Header / Footer", false, palette) {
                        showHeaderFooterDialog = true
                    }
                    SlideChip(if (isRtl) "شماره اسلاید" else "Slide #", currentSlide.showSlideNumber, palette) {
                        updateCurrentSlide { it.copy(showSlideNumber = !it.showSlideNumber) }
                    }
                }
                "Design" -> {
                    DefaultSlideThemes.forEach { t ->
                        SlideChip(if (isRtl) t.nameFa else t.nameEn, currentSlide.themeId == t.id, palette) {
                            updateCurrentSlide { it.copy(themeId = t.id, customBgHex = null) }
                        }
                    }
                    SlideChip(aspect.label, true, palette) {
                        aspect = if (aspect == SlideAspect.WIDE_16_9) SlideAspect.STANDARD_4_3 else SlideAspect.WIDE_16_9
                    }
                    SlideChip(if (isRtl) "قالب‌ها" else "Templates", false, palette) {
                        showTemplatesDialog = true
                    }
                }
                "Animate" -> {
                    SlideChip(if (isRtl) "انیمیشن و انتقال" else "Animations", true, palette) {
                        showAnimDialog = true
                    }
                    SlideChip(if (isRtl) "پخش ارائه" else "Slideshow", false, palette) {
                        showSlideshow = true
                    }
                }
                "Review" -> {
                    SlideChip(if (isRtl) "یادداشت سخنران" else "Speaker Notes", currentSlide.speakerNotes.isNotBlank(), palette) {
                        showNotesDialog = true
                    }
                    SlideChip(if (isRtl) "کامنت و بازبینی" else "Comments", comments.any { it.slideIndex == safeIndex }, palette) {
                        showCommentsDialog = true
                    }
                    SlideChip(if (isRtl) "تاریخچه نسخه‌ها" else "Versions", false, palette) {
                        showVersionsDialog = true
                    }
                    SlideChip(
                        if (isRtl) "امنیت / قفل" else "Security",
                        securityConfig.readOnlyLock || securityConfig.hasPassword,
                        palette
                    ) {
                        showSecurityDialog = true
                    }
                }
                "Export" -> {
                    SlideChip(if (isRtl) "بازکردن PPTX/PPT/ODP" else "Open PPTX/PPT/ODP", false, palette) {
                        importLauncher.launch(arrayOf("*/*"))
                    }
                    SlideChip(if (isRtl) "ذخیره PPTX (POI)" else "Save PPTX", true, palette) {
                        busy = true
                        scope.launch {
                            SlidesPoiEngine.exportToPptx(context, currentPresentation, isRtl)
                                .onSuccess { file ->
                                    Toast.makeText(
                                        context,
                                        if (isRtl) "ذخیره شد: ${file.name}" else "Saved: ${file.name}",
                                        Toast.LENGTH_SHORT
                                    ).show()
                                    SlidesPhase5Engine.shareFile(
                                        context,
                                        file,
                                        "application/vnd.openxmlformats-officedocument.presentationml.presentation",
                                        file.name
                                    )
                                }
                                .onFailure {
                                    Toast.makeText(context, "Error: ${it.message}", Toast.LENGTH_LONG).show()
                                }
                            busy = false
                        }
                    }
                    SlideChip("PDF", false, palette) {
                        SlidesPhase1Engine.exportPresentationToPdf(context, currentPresentation, isRtl)
                    }
                    SlideChip("PNG", false, palette) {
                        SlidesPhase1Engine.exportSlideAsImage(context, presTitle, currentSlide, safeIndex, slides.size, aspect, true, isRtl)
                    }
                    SlideChip("JPG", false, palette) {
                        SlidesPhase1Engine.exportSlideAsImage(context, presTitle, currentSlide, safeIndex, slides.size, aspect, false, isRtl)
                    }
                    SlideChip(if (isRtl) "چاپ جزوه" else "Print", false, palette) {
                        SlidesPhase3Printer.printHandout(context, currentPresentation, 2)
                    }
                    SlideChip(if (isRtl) "MP4 / همگام‌سازی" else "MP4 / Sync", false, palette) {
                        showPhase5Dialog = true
                    }
                }
            }
        }

        // Phase 2: Object toolbar when an object is selected
        if (selectedObjectId != null) {
            SlideObjectToolbar(
                objects = currentObjects,
                selectedId = selectedObjectId,
                palette = palette,
                isRtl = isRtl,
                onDeleteSelected = {
                    currentObjects.removeAll { it.id == selectedObjectId }
                    selectedObjectId = null
                }
            )
        }

        // Slide Canvas Preview & Live Editor
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .background(if (palette.isDark) Color(0xFF0A0A0D) else Color(0xFFE5E7EB))
                .padding(12.dp),
            contentAlignment = Alignment.Center
        ) {
            val bgColor = currentSlide.customBgHex?.let { Color(it) } ?: currentTheme.bgColor
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(aspect.ratio)
                    .clip(RoundedCornerShape(8.dp))
                    .background(bgColor)
                    .border(1.dp, palette.border, RoundedCornerShape(8.dp))
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(5.dp)
                        .background(currentTheme.accentColor)
                )

                if (currentSlide.headerText.isNotBlank()) {
                    Text(
                        text = currentSlide.headerText,
                        color = currentTheme.bodyColor.copy(alpha = 0.7f),
                        fontSize = 10.sp,
                        modifier = Modifier
                            .align(Alignment.TopCenter)
                            .padding(top = 8.dp)
                    )
                }

                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 18.dp, vertical = 22.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.Center
                ) {
                    BasicTextField(
                        value = currentSlide.title,
                        onValueChange = { v -> updateCurrentSlide { it.copy(title = v) } },
                        readOnly = securityConfig.readOnlyLock,
                        cursorBrush = SolidColor(currentTheme.accentColor),
                        textStyle = TextStyle(
                            color = currentTheme.titleColor,
                            fontSize = 20.sp,
                            fontWeight = FontWeight.Bold,
                            textAlign = if (isRtl) TextAlign.Right else TextAlign.Left
                        ),
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    BasicTextField(
                        value = currentSlide.body,
                        onValueChange = { v -> updateCurrentSlide { it.copy(body = v) } },
                        readOnly = securityConfig.readOnlyLock,
                        cursorBrush = SolidColor(currentTheme.accentColor),
                        textStyle = TextStyle(
                            color = currentTheme.bodyColor,
                            fontSize = currentSlide.fontSizeSp.sp,
                            fontWeight = if (currentSlide.isBold) FontWeight.Bold else FontWeight.Normal,
                            fontStyle = if (currentSlide.isItalic) FontStyle.Italic else FontStyle.Normal,
                            textDecoration = if (currentSlide.isUnderline) TextDecoration.Underline else TextDecoration.None,
                            lineHeight = (currentSlide.fontSizeSp * currentSlide.lineSpacing).sp,
                            textAlign = if (isRtl) TextAlign.Right else TextAlign.Left
                        ),
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                // Phase 2: Draggable floating objects layer
                SlideObjectCanvasLayer(
                    objects = currentObjects,
                    selectedId = selectedObjectId,
                    onSelect = { selectedObjectId = it },
                    modifier = Modifier.fillMaxSize()
                )

                val footerStr = listOfNotNull(
                    currentSlide.footerText.takeIf { it.isNotBlank() },
                    if (currentSlide.showSlideNumber) "${safeIndex + 1} / ${slides.size}" else null
                ).joinToString("  •  ")
                if (footerStr.isNotBlank()) {
                    Text(
                        text = footerStr,
                        color = currentTheme.bodyColor.copy(alpha = 0.7f),
                        fontSize = 10.sp,
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .padding(bottom = 6.dp)
                    )
                }
            }
        }

        // Bottom Slide Thumbnails Strip
        LazyRow(
            modifier = Modifier
                .fillMaxWidth()
                .background(palette.surface)
                .border(1.dp, palette.border)
                .padding(horizontal = 8.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            itemsIndexed(slides) { idx, s ->
                val th = SlidesPhase1Engine.themeById(s.themeId)
                val selected = idx == safeIndex
                Column(
                    modifier = Modifier
                        .width(92.dp)
                        .height(54.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .background(s.customBgHex?.let { Color(it) } ?: th.bgColor)
                        .border(
                            width = if (selected) 2.dp else 1.dp,
                            color = if (selected) SlidesAccent else palette.border,
                            shape = RoundedCornerShape(6.dp)
                        )
                        .clickable {
                            activeIndex = idx
                            selectedObjectId = null
                        }
                        .padding(6.dp),
                    verticalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = s.title.ifBlank { "Slide ${idx + 1}" },
                        color = th.titleColor,
                        fontSize = 9.5.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "${idx + 1}",
                        color = th.accentColor,
                        fontSize = 9.sp,
                        fontWeight = FontWeight.ExtraBold
                    )
                }
            }
        }
    }

    // Dialogs (Phases 1..5)
    if (showInsertDialog) {
        SlideInsertObjectDialog(currentObjects, palette, isRtl) { showInsertDialog = false }
    }
    if (showSlideshow) {
        SlideShowFullScreenDialog(currentPresentation, safeIndex, isRtl) { showSlideshow = false }
    }
    if (showNotesDialog) {
        SlideSpeakerNotesDialog(
            slideTitle = currentSlide.title,
            initialNotes = currentSlide.speakerNotes,
            palette = palette,
            isRtl = isRtl,
            onSave = { notes -> updateCurrentSlide { it.copy(speakerNotes = notes) } },
            onDismiss = { showNotesDialog = false }
        )
    }
    if (showCommentsDialog) {
        SlideCommentsReviewDialog(safeIndex, comments, palette, isRtl) { showCommentsDialog = false }
    }
    if (showAnimDialog) {
        SlideAnimationDialog(
            current = animationsMap[currentSlide.id] ?: SlideAnimationConfig(),
            slideTitle = currentSlide.title,
            palette = palette,
            isRtl = isRtl,
            onApply = { animationsMap[currentSlide.id] = it },
            onDismiss = { showAnimDialog = false }
        )
    }
    if (showTemplatesDialog) {
        SlideTemplatesDialog(
            currentPresentation = currentPresentation,
            palette = palette,
            isRtl = isRtl,
            onApplyTemplate = { tpl ->
                slides.clear()
                slides.addAll(tpl.slides.map { it.copy(id = System.nanoTime()) })
                slideObjectsMap.clear()
                selectedObjectId = null
                activeIndex = 0
            },
            onDismiss = { showTemplatesDialog = false }
        )
    }
    if (showSecurityDialog) {
        SlideSecurityDialog(
            current = securityConfig,
            palette = palette,
            isRtl = isRtl,
            onApply = { securityConfig = it },
            onDismiss = { showSecurityDialog = false }
        )
    }
    if (showPhase5Dialog) {
        SlidePhase5ExportSyncDialog(
            presentation = currentPresentation,
            palette = palette,
            isRtl = isRtl,
            onDismiss = { showPhase5Dialog = false }
        )
    }
    if (showVersionsDialog) {
        val versions = remember { SlidesPhase1Engine.loadVersions(context) }
        AlertDialog(
            onDismissRequest = { showVersionsDialog = false },
            containerColor = palette.card,
            title = {
                Text(
                    if (isRtl) "تاریخچه نسخه‌ها" else "Version History",
                    color = palette.text,
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                if (versions.isEmpty()) {
                    Text(
                        if (isRtl) "هنوز نسخه‌ای ذخیره نشده است." else "No snapshots saved yet.",
                        color = palette.textMuted,
                        fontSize = 12.sp
                    )
                } else {
                    LazyColumn(
                        modifier = Modifier.heightIn(max = 240.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        items(versions) { v ->
                            Surface(
                                onClick = {
                                    SlidesPhase1Engine.fromJson(v.jsonSnapshot)?.let { restored ->
                                        presTitle = restored.title
                                        aspect = restored.aspect
                                        slides.clear()
                                        slides.addAll(restored.slides)
                                        slideObjectsMap.clear()
                                        selectedObjectId = null
                                        activeIndex = 0
                                    }
                                    showVersionsDialog = false
                                },
                                shape = RoundedCornerShape(8.dp),
                                color = palette.surface,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .border(1.dp, palette.border, RoundedCornerShape(8.dp))
                            ) {
                                Column(modifier = Modifier.padding(10.dp)) {
                                    Text(v.label, color = palette.text, fontSize = 12.5.sp, fontWeight = FontWeight.Bold)
                                    Text(v.timestamp, color = palette.textMuted, fontSize = 11.sp)
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showVersionsDialog = false }) {
                    Text(if (isRtl) "بستن" else "Close", color = palette.textMuted)
                }
            }
        )
    }
    if (showHeaderFooterDialog) {
        var hdr by remember { mutableStateOf(currentSlide.headerText) }
        var ftr by remember { mutableStateOf(currentSlide.footerText) }
        AlertDialog(
            onDismissRequest = { showHeaderFooterDialog = false },
            containerColor = palette.card,
            title = { Text(if (isRtl) "سربرگ و پابرگ اسلاید" else "Header & Footer", color = palette.text) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = hdr,
                        onValueChange = { hdr = it },
                        label = { Text(if (isRtl) "سربرگ" else "Header") },
                        singleLine = true
                    )
                    OutlinedTextField(
                        value = ftr,
                        onValueChange = { ftr = it },
                        label = { Text(if (isRtl) "پابرگ" else "Footer") },
                        singleLine = true
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        updateCurrentSlide { it.copy(headerText = hdr, footerText = ftr) }
                        showHeaderFooterDialog = false
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = SlidesAccent)
                ) { Text(if (isRtl) "اعمال" else "Apply") }
            }
        )
    }
}

@Composable
private fun SlideChip(
    label: String,
    active: Boolean,
    palette: AppPalette,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(6.dp),
        color = if (active) SlidesAccent.copy(alpha = if (palette.isDark) 0.36f else 0.16f) else palette.card,
        modifier = Modifier.border(1.dp, if (active) SlidesAccent else palette.border, RoundedCornerShape(6.dp))
    ) {
        Text(
            text = label,
            color = if (active) SlidesAccent else palette.text,
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp)
        )
    }
}
