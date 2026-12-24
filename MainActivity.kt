package com.office.suite

import android.os.Bundle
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
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.office.suite.ui.HomeScreen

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
        setContent {
            AliOfficeApp()
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AliOfficeApp() {
    var activeTab by remember { mutableStateOf(OfficeTab.HOME) }
    var isDark by remember { mutableStateOf(true) }
    var isRtl by remember { mutableStateOf(true) }

    val palette = getPalette(isDark)
    val layoutDir = if (isRtl) LayoutDirection.Rtl else LayoutDirection.Ltr

    CompositionLocalProvider(LocalLayoutDirection provides layoutDir) {
        MaterialTheme(
            colorScheme = if (isDark) {
                darkColorScheme(
                    primary = activeTab.accent,
                    background = palette.bg,
                    surface = palette.surface,
                    onBackground = palette.text,
                    onSurface = palette.text
                )
            } else {
                lightColorScheme(
                    primary = activeTab.accent,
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
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(palette.surface)
                            .border(width = 1.dp, color = palette.border)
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
                                    .background(if (selected) tab.accent.copy(alpha = if (isDark) 0.24f else 0.12f) else Color.Transparent)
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
            ) { padding ->
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(padding)
                        .background(palette.bg)
                ) {
                    when (activeTab) {
                        OfficeTab.HOME -> HomeScreen(
                            palette = palette,
                            isRtl = isRtl,
                            onOpenTab = { activeTab = it }
                        )
                        OfficeTab.WORD -> ModulePlaceholder(OfficeTab.WORD, palette, isRtl)
                        OfficeTab.EXCEL -> ModulePlaceholder(OfficeTab.EXCEL, palette, isRtl)
                        OfficeTab.SLIDES -> ModulePlaceholder(OfficeTab.SLIDES, palette, isRtl)
                        OfficeTab.PDF -> ModulePlaceholder(OfficeTab.PDF, palette, isRtl)
                        OfficeTab.TOOLS -> ModulePlaceholder(OfficeTab.TOOLS, palette, isRtl)
                    }
                }
            }
        }
    }
}

@Composable
private fun ModulePlaceholder(tab: OfficeTab, palette: AppPalette, isRtl: Boolean) {
    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Text(
            text = if (isRtl) "ماژول ${tab.labelFa} آماده جایگزینی است" else "${tab.labelEn} module ready",
            color = palette.textMuted
        )
    }
}
