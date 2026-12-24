package com.office.suite.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.office.suite.AppPalette
import com.office.suite.OfficeTab

@Composable
fun HomeScreen(
    palette: AppPalette,
    isRtl: Boolean,
    onOpenTab: (OfficeTab) -> Unit
) {
    val modules = listOf(
        Triple(OfficeTab.WORD, if (isRtl) "سند متنی استاندارد" else "Standard Documents", "W"),
        Triple(OfficeTab.EXCEL, if (isRtl) "جدول و فرمول‌نویسی" else "Sheets & Formulas", "X"),
        Triple(OfficeTab.SLIDES, if (isRtl) "ارائه و اسلایدشو" else "Presentations", "P"),
        Triple(OfficeTab.PDF, if (isRtl) "نمایشگر و هایلایت" else "Viewer & Markup", "PDF"),
        Triple(OfficeTab.TOOLS, if (isRtl) "تبدیل و ابزارهای آفلاین" else "Offline Converters", "⇄")
    )

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(palette.bg)
            .padding(horizontal = 14.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
        contentPadding = PaddingValues(vertical = 14.dp)
    ) {
        // Welcome Header Card
        item {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(palette.card)
                    .border(1.dp, palette.border, RoundedCornerShape(14.dp))
                    .padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = if (isRtl) "به Ali Office خوش آمدید" else "Welcome to Ali Office",
                    color = palette.text,
                    fontSize = 19.sp,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = if (isRtl) {
                        "مجموعه آفلاین و استاندارد با تم مشکی خالص AMOLED و سفید."
                    } else {
                        "Offline standard office suite with pure AMOLED black & crisp white themes."
                    },
                    color = palette.textMuted,
                    fontSize = 12.5.sp,
                    lineHeight = 19.sp
                )
                Spacer(modifier = Modifier.height(4.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Button(
                        onClick = { onOpenTab(OfficeTab.WORD) },
                        colors = ButtonDefaults.buttonColors(containerColor = OfficeTab.WORD.accent),
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(if (isRtl) "سند جدید" else "New Doc", fontSize = 12.5.sp)
                    }
                    OutlinedButton(
                        onClick = { onOpenTab(OfficeTab.PDF) },
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Icon(Icons.Default.FolderOpen, contentDescription = null, modifier = Modifier.size(16.dp), tint = palette.text)
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(if (isRtl) "باز کردن PDF" else "Open PDF", fontSize = 12.5.sp, color = palette.text)
                    }
                }
            }
        }

        // Section Label
        item {
            Text(
                text = if (isRtl) "سربرگ‌ها و برنامه‌ها" else "Applications",
                color = palette.text,
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold
            )
        }

        // 5 Module Cards (2 columns)
        items(modules.chunked(2).size) { rowIndex ->
            val pair = modules.chunked(2)[rowIndex]
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                pair.forEach { (tab, subtitle, badge) ->
                    ModuleCard(
                        modifier = Modifier.weight(1f),
                        tab = tab,
                        subtitle = subtitle,
                        badge = badge,
                        palette = palette,
                        isRtl = isRtl,
                        onClick = { onOpenTab(tab) }
                    )
                }
                if (pair.size == 1) {
                    Spacer(modifier = Modifier.weight(1f))
                }
            }
        }

        // Recent Documents Placeholder
        item {
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = if (isRtl) "دسترسی سریع" else "Quick Access",
                color = palette.text,
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold
            )
        }

        item {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(palette.card)
                    .border(1.dp, palette.border, RoundedCornerShape(12.dp))
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                QuickRow(if (isRtl) "شروع یک نامه یا گزارش در ورد" else "Start a report in Word", OfficeTab.WORD.accent, palette) {
                    onOpenTab(OfficeTab.WORD)
                }
                HorizontalDivider(color = palette.border)
                QuickRow(if (isRtl) "ساخت جدول و محاسبه در اکسل" else "Build a sheet in Excel", OfficeTab.EXCEL.accent, palette) {
                    onOpenTab(OfficeTab.EXCEL)
                }
                HorizontalDivider(color = palette.border)
                QuickRow(if (isRtl) "تبدیل عکس یا متن به PDF در ابزارها" else "Convert images/text in Tools", OfficeTab.TOOLS.accent, palette) {
                    onOpenTab(OfficeTab.TOOLS)
                }
            }
        }
    }
}

@Composable
private fun ModuleCard(
    modifier: Modifier = Modifier,
    tab: OfficeTab,
    subtitle: String,
    badge: String,
    palette: AppPalette,
    isRtl: Boolean,
    onClick: () -> Unit
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(palette.card)
            .border(1.dp, palette.border, RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Box(
            modifier = Modifier
                .size(38.dp)
                .clip(RoundedCornerShape(9.dp))
                .background(tab.accent.copy(alpha = if (palette.isDark) 0.25f else 0.14f)),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = badge,
                color = tab.accent,
                fontWeight = FontWeight.ExtraBold,
                fontSize = if (badge.length > 2) 11.sp else 16.sp
            )
        }
        Text(
            text = if (isRtl) tab.labelFa else tab.labelEn,
            color = palette.text,
            fontSize = 14.5.sp,
            fontWeight = FontWeight.Bold
        )
        Text(
            text = subtitle,
            color = palette.textMuted,
            fontSize = 11.5.sp,
            maxLines = 1
        )
    }
}

@Composable
private fun QuickRow(title: String, accent: Color, palette: AppPalette, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(text = title, color = palette.text, fontSize = 13.sp)
        Box(
            modifier = Modifier
                .size(8.dp)
                .clip(RoundedCornerShape(50))
                .background(accent)
        )
    }
}
