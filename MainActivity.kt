package com.office.suite

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.OpenableColumns
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.office.suite.ui.ConverterScreen
import com.office.suite.ui.ExcelScreen
import com.office.suite.ui.HomeScreen
import com.office.suite.ui.PdfScreen
import com.office.suite.ui.SlidesScreen
import com.office.suite.ui.ToolsScreen
import com.office.suite.ui.WordScreen
import java.util.Locale

enum class OfficeTab(
    val labelFa: String,
    val labelEn: String,
    val accent: Color,
    val icon: ImageVector
) {
    HOME("خانه", "Home", Color(0xFF2563EB), Icons.Default.Home),
    WORD("ورد", "Word", Color(0xFF185ABD), Icons.Default.Description),
    EXCEL("اکسل", "Excel", Color(0xFF107C41), Icons.Default.TableChart),
    SLIDES("اسلاید", "Slides", Color(0xFFC43E1C), Icons.Default.Slideshow),
    PDF("PDF", "PDF", Color(0xFFB91C1C), Icons.Default.PictureAsPdf),
    TOOLS("ابزار", "Tools", Color(0xFF0F766E), Icons.Default.Build)
}

data class AppPalette(
    val isDark: Boolean,
    val bg: Color,
    val surface: Color,
    val card: Color,
    val border: Color,
    val text: Color,
    val textMuted: Color
)

data class IncomingOfficeFile(
    val uri: Uri,
    val displayName: String,
    val mimeType: String,
    val targetTab: OfficeTab,
    val timestamp: Long
)

object IncomingFileBridge {
    var current: IncomingOfficeFile? by mutableStateOf(null)
}

fun getPalette(isDark: Boolean) = if (isDark) {
    AppPalette(
        isDark = true,
        bg = Color(0xFF000000),
        surface = Color(0xFF0B0B0D),
        card = Color(0xFF141418),
        border = Color(0xFF26262C),
        text = Color(0xFFFFFFFF),
        textMuted = Color(0xFF9CA3AF)
    )
} else {
    AppPalette(
        isDark = false,
        bg = Color(0xFFF5F6F8),
        surface = Color(0xFFFFFFFF),
        card = Color(0xFFFFFFFF),
        border = Color(0xFFE5E7EB),
        text = Color(0xFF111827),
        textMuted = Color(0xFF6B7280)
    )
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        handleIncomingIntent(intent)
        setContent {
            AliOfficeApp()
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIncomingIntent(intent)
    }

    private fun handleIncomingIntent(intent: Intent?) {
        val uri = extractIncomingUri(intent) ?: return
        runCatching {
            contentResolver.takePersistableUriPermission(
                uri,
                Intent.FLAG_GRANT_READ_URI_PERMISSION
            )
        }
        val name = resolveDisplayName(this, uri)
        val mime = intent?.type?.takeIf { it.isNotBlank() }
            ?: runCatching { contentResolver.getType(uri) }.getOrNull().orEmpty()
        val tab = detectTargetTab(name, mime)

        IncomingFileBridge.current = IncomingOfficeFile(
            uri = uri,
            displayName = name,
            mimeType = mime,
            targetTab = tab,
            timestamp = System.currentTimeMillis()
        )
    }

    private fun extractIncomingUri(intent: Intent?): Uri? {
        if (intent == null) return null
        return when (intent.action) {
            Intent.ACTION_VIEW -> intent.data
            Intent.ACTION_SEND -> {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    intent.getParcelableExtra(Intent.EXTRA_STREAM, Uri::class.java)
                } else {
                    @Suppress("DEPRECATION")
                    intent.getParcelableExtra(Intent.EXTRA_STREAM) as? Uri
                }
            }
            else -> null
        }
    }

    private fun resolveDisplayName(context: Context, uri: Uri): String {
        runCatching {
            context.contentResolver.query(
                uri,
                arrayOf(OpenableColumns.DISPLAY_NAME),
                null,
                null,
                null
            )?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (idx >= 0) {
                        val value = cursor.getString(idx)
                        if (!value.isNullOrBlank()) return value
                    }
                }
            }
        }
        return uri.lastPathSegment?.substringAfterLast('/')?.ifBlank { "document" } ?: "document"
    }

    private fun detectTargetTab(name: String, mimeType: String): OfficeTab {
        val ext = name.substringAfterLast('.', "").lowercase(Locale.US)
        val mime = mimeType.lowercase(Locale.US)
        return when {
            ext == "pdf" || mime == "application/pdf" -> OfficeTab.PDF
            ext in listOf("doc", "docx", "rtf", "odt") ||
                mime.contains("msword") ||
                mime.contains("wordprocessingml") -> OfficeTab.WORD
            ext in listOf("xls", "xlsx", "ods", "csv") ||
                mime.contains("ms-excel") ||
                mime.contains("spreadsheetml") ||
                mime == "text/csv" -> OfficeTab.EXCEL
            ext in listOf("ppt", "pptx", "odp") ||
                mime.contains("ms-powerpoint") ||
                mime.contains("presentationml") -> OfficeTab.SLIDES
            else -> OfficeTab.TOOLS
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AliOfficeApp() {
    var activeTab by remember { mutableStateOf(OfficeTab.HOME) }
    var toolsSubTab by remember { mutableIntStateOf(0) } // 0 = Converter & Render, 1 = Text Tools
    var isDark by remember { mutableStateOf(true) }
    var isRtl by remember { mutableStateOf(true) }

    val incomingFile = IncomingFileBridge.current
    LaunchedEffect(incomingFile?.timestamp) {
        if (incomingFile != null) {
            activeTab = incomingFile.targetTab
            if (incomingFile.targetTab == OfficeTab.TOOLS) {
                toolsSubTab = 0
            }
        }
    }

    val palette = getPalette(isDark)
    val layoutDir = if (isRtl) LayoutDirection.Rtl else LayoutDirection.Ltr

    CompositionLocalProvider(LocalLayoutDirection provides layoutDir) {
        MaterialTheme(
            colorScheme = if (isDark) {
                darkColorScheme(
                    primary = activeTab.accent,
                    onPrimary = Color.White,
                    secondary = activeTab.accent,
                    onSecondary = Color.White,
                    background = palette.bg,
                    surface = palette.surface,
                    onBackground = palette.text,
                    onSurface = palette.text
                )
            } else {
                lightColorScheme(
                    primary = activeTab.accent,
                    onPrimary = Color.White,
                    secondary = activeTab.accent,
                    onSecondary = Color.White,
                    background = palette.bg,
                    surface = palette.surface,
                    onBackground = palette.text,
                    onSurface = palette.text
                )
            }
        ) {
            Scaffold(
                containerColor = palette.bg,
                topBar = {
                    TopAppBar(
                        colors = TopAppBarDefaults.topAppBarColors(
                            containerColor = palette.surface,
                            titleContentColor = palette.text
                        ),
                        title = {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(28.dp)
                                        .clip(RoundedCornerShape(7.dp))
                                        .background(activeTab.accent),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = "A",
                                        color = Color.White,
                                        fontWeight = FontWeight.ExtraBold,
                                        fontSize = 15.sp
                                    )
                                }
                                Text(
                                    text = if (activeTab == OfficeTab.HOME) {
                                        "Ali Office"
                                    } else {
                                        "Ali Office — ${if (isRtl) activeTab.labelFa else activeTab.labelEn}"
                                    },
                                    fontSize = 16.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        },
                        actions = {
                            IconButton(onClick = { isDark = !isDark }) {
                                Icon(
                                    imageVector = if (isDark) Icons.Default.LightMode else Icons.Default.DarkMode,
                                    contentDescription = "Theme",
                                    tint = palette.text
                                )
                            }
                            TextButton(onClick = { isRtl = !isRtl }) {
                                Text(
                                    text = if (isRtl) "EN" else "FA",
                                    color = activeTab.accent,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    )
                },
                bottomBar = {
                    Surface(
                        color = palette.surface,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .border(width = 1.dp, color = palette.border)
                                .navigationBarsPadding()
                                .padding(horizontal = 4.dp, vertical = 6.dp),
                            horizontalArrangement = Arrangement.SpaceEvenly,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            OfficeTab.entries.forEach { tab ->
                                val selected = tab == activeTab
                                Column(
                                    modifier = Modifier
                                        .weight(1f)
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(
                                            if (selected) tab.accent.copy(alpha = if (isDark) 0.24f else 0.12f)
                                            else Color.Transparent
                                        )
                                        .clickable { activeTab = tab }
                                        .padding(vertical = 6.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(2.dp)
                                ) {
                                    Icon(
                                        imageVector = tab.icon,
                                        contentDescription = tab.labelEn,
                                        tint = if (selected) tab.accent else palette.textMuted,
                                        modifier = Modifier.size(20.dp)
                                    )
                                    Text(
                                        text = if (isRtl) tab.labelFa else tab.labelEn,
                                        fontSize = 10.sp,
                                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                        color = if (selected) tab.accent else palette.textMuted,
                                        maxLines = 1
                                    )
                                }
                            }
                        }
                    }
                }
            ) { padding ->
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(padding)
                        .background(palette.bg)
                ) {
                    if (incomingFile != null) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(incomingFile.targetTab.accent.copy(alpha = if (isDark) 0.22f else 0.10f))
                                .border(width = 1.dp, color = incomingFile.targetTab.accent.copy(alpha = 0.45f))
                                .padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.InsertDriveFile,
                                contentDescription = null,
                                tint = incomingFile.targetTab.accent,
                                modifier = Modifier.size(18.dp)
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = incomingFile.displayName,
                                    color = palette.text,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = if (isRtl) {
                                        "فایل دریافت شد — برای باز کردن از دکمهٔ پوشه/وارد کردن در این تب استفاده کنید"
                                    } else {
                                        "File received — tap Open/Import in this tab to load it"
                                    },
                                    color = palette.textMuted,
                                    fontSize = 10.5.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            IconButton(
                                onClick = { IncomingFileBridge.current = null },
                                modifier = Modifier.size(28.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Close,
                                    contentDescription = "Dismiss",
                                    tint = palette.textMuted,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }
                    }

                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                    ) {
                        when (activeTab) {
                            OfficeTab.HOME -> HomeScreen(
                                palette = palette,
                                isRtl = isRtl,
                                onOpenTab = { activeTab = it }
                            )
                            OfficeTab.WORD -> WordScreen(palette = palette, isRtl = isRtl)
                            OfficeTab.EXCEL -> ExcelScreen(palette = palette, isRtl = isRtl)
                            OfficeTab.SLIDES -> SlidesScreen(palette = palette, isRtl = isRtl)
                            OfficeTab.PDF -> PdfScreen(palette = palette, isRtl = isRtl)
                            OfficeTab.TOOLS -> {
                                Column(modifier = Modifier.fillMaxSize()) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .background(palette.surface)
                                            .border(width = 1.dp, color = palette.border)
                                            .padding(horizontal = 10.dp, vertical = 6.dp),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        ToolSwitchChip(
                                            label = if (isRtl) "تبدیل فایل و Render" else "Converter & Render",
                                            icon = Icons.Default.SwapHoriz,
                                            selected = toolsSubTab == 0,
                                            accent = OfficeTab.TOOLS.accent,
                                            palette = palette,
                                            modifier = Modifier.weight(1f),
                                            onClick = { toolsSubTab = 0 }
                                        )
                                        ToolSwitchChip(
                                            label = if (isRtl) "ابزار متن" else "Text Tools",
                                            icon = Icons.Default.Build,
                                            selected = toolsSubTab == 1,
                                            accent = OfficeTab.TOOLS.accent,
                                            palette = palette,
                                            modifier = Modifier.weight(1f),
                                            onClick = { toolsSubTab = 1 }
                                        )
                                    }
                                    Box(
                                        modifier = Modifier
                                            .weight(1f)
                                            .fillMaxWidth()
                                    ) {
                                        if (toolsSubTab == 0) {
                                            ConverterScreen(palette = palette, isRtl = isRtl)
                                        } else {
                                            ToolsScreen(palette = palette, isRtl = isRtl)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ToolSwitchChip(
    label: String,
    icon: ImageVector,
    selected: Boolean,
    accent: Color,
    palette: AppPalette,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(8.dp),
        color = if (selected) accent.copy(alpha = if (palette.isDark) 0.28f else 0.14f) else palette.card,
        modifier = modifier.border(
            width = 1.dp,
            color = if (selected) accent else palette.border,
            shape = RoundedCornerShape(8.dp)
        )
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (selected) accent else palette.textMuted,
                modifier = Modifier.size(16.dp)
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = label,
                color = if (selected) accent else palette.textMuted,
                fontSize = 11.5.sp,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
