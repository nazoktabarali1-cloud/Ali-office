package com.office.suite.ui

import android.content.Context
import android.widget.Toast
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.office.suite.AppPalette
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.json.JSONObject
import java.io.File
import java.security.MessageDigest

private val Phase4Accent = Color(0xFFC43E1C)

/**
 * انواع انیمیشن ورود، تأکید و خروج برای متن و اشیا
 */
enum class SlideAnimType(val labelFa: String, val labelEn: String, val category: String) {
    NONE("بدون انیمیشن", "None", "none"),
    FADE_IN("محو ورود", "Fade In", "in"),
    SLIDE_UP("ورود از پایین", "Slide Up", "in"),
    ZOOM_IN("بزرگنمایی ورود", "Zoom In", "in"),
    PULSE("تأکید ضربه‌ای", "Pulse", "emphasis"),
    FADE_OUT("محو خروج", "Fade Out", "out")
}

/**
 * انواع انتقال (Transition) بین اسلایدها
 */
enum class SlideTransitionType(val labelFa: String, val labelEn: String) {
    NONE("بدون انتقال", "None"),
    FADE("محو شدن", "Fade"),
    SLIDE("لغزش", "Slide"),
    ZOOM("زوم", "Zoom")
}

/**
 * تنظیمات انیمیشن و زمان‌بندی یک اسلاید
 */
data class SlideAnimationConfig(
    val animType: SlideAnimType = SlideAnimType.FADE_IN,
    val transitionType: SlideTransitionType = SlideTransitionType.SLIDE,
    val durationMs: Int = 550,
    val delayMs: Int = 100
)

/**
 * قالب آماده یا ذخیره‌شده توسط کاربر
 */
data class SlideTemplateItem(
    val id: String,
    val nameFa: String,
    val nameEn: String,
    val category: String, // business | education | custom
    val themeId: String,
    val slides: List<ProSlide>
)

/**
 * تنظیمات امنیتی ارائه (رمز، قفل ویرایش، محافظت محتوا، امضا)
 */
data class PresentationSecurityConfig(
    val passwordHash: String = "",
    val readOnlyLock: Boolean = false,
    val protectContent: Boolean = false,
    val signerName: String = ""
) {
    val hasPassword: Boolean get() = passwordHash.isNotBlank()
}

/**
 * موتور قالب‌ها و امنیت فاز ۴
 */
object SlidesPhase4Engine {

    private const val TEMPLATES_DIR = "slides_custom_templates"

    fun builtInTemplates(isRtl: Boolean): List<SlideTemplateItem> = listOf(
        SlideTemplateItem(
            id = "biz_pitch",
            nameFa = "ارائه تجاری / استارتاپ",
            nameEn = "Business Pitch Deck",
            category = "business",
            themeId = "corporate",
            slides = listOf(
                ProSlide(
                    title = if (isRtl) "معرفی محصول" else "Product Pitch",
                    body = if (isRtl) "راه‌حل نوآورانه برای مسئله بازار" else "Innovative solution for market needs",
                    layout = SlideLayoutType.TITLE,
                    themeId = "corporate"
                ),
                ProSlide(
                    title = if (isRtl) "مسئله و فرصت" else "Problem & Opportunity",
                    body = if (isRtl) "• چالش اصلی مشتریان\n• اندازه بازار هدف\n• مزیت رقابتی ما"
                    else "• Core customer pain\n• Target market size\n• Our competitive edge",
                    layout = SlideLayoutType.TITLE_CONTENT,
                    themeId = "corporate"
                ),
                ProSlide(
                    title = if (isRtl) "مدل درآمدی و رشد" else "Business Model",
                    body = if (isRtl) "• جریان‌های درآمد\n• برنامه بازاریابی\n• نقشه راه ۱۲ ماهه"
                    else "• Revenue streams\n• Go-to-market plan\n• 12-month roadmap",
                    layout = SlideLayoutType.TITLE_CONTENT,
                    themeId = "corporate"
                )
            )
        ),
        SlideTemplateItem(
            id = "edu_lesson",
            nameFa = "ارائه آموزشی و درسی",
            nameEn = "Educational Lesson",
            category = "education",
            themeId = "emerald",
            slides = listOf(
                ProSlide(
                    title = if (isRtl) "عنوان درس" else "Lesson Title",
                    body = if (isRtl) "نام مدرس و جلسه آموزشی" else "Instructor & Session",
                    layout = SlideLayoutType.TITLE,
                    themeId = "emerald"
                ),
                ProSlide(
                    title = if (isRtl) "اهداف یادگیری" else "Learning Objectives",
                    body = if (isRtl) "• درک مفاهیم پایه\n• بررسی مثال‌های عملی\n• جمع‌بندی و تمرین"
                    else "• Core concepts\n• Practical examples\n• Summary & quiz",
                    layout = SlideLayoutType.TITLE_CONTENT,
                    themeId = "emerald"
                ),
                ProSlide(
                    title = if (isRtl) "پرسش و جمع‌بندی" else "Q&A and Summary",
                    body = if (isRtl) "نکات کلیدی جلسه و منابع مطالعه" else "Key takeaways and references",
                    layout = SlideLayoutType.TITLE_CONTENT,
                    themeId = "emerald"
                )
            )
        ),
        SlideTemplateItem(
            id = "min_report",
            nameFa = "گزارش مینیمال",
            nameEn = "Minimal Report",
            category = "business",
            themeId = "clean",
            slides = listOf(
                ProSlide(
                    title = if (isRtl) "گزارش عملکرد" else "Performance Report",
                    body = if (isRtl) "دوره سه‌ماهه / سالانه" else "Quarterly / Annual Review",
                    layout = SlideLayoutType.TITLE,
                    themeId = "clean"
                ),
                ProSlide(
                    title = if (isRtl) "شاخص‌های کلیدی" else "Key Metrics",
                    body = if (isRtl) "• رشد فروش: ۲۵٪\n• رضایت مشتری: ۹۲٪\n• بهره‌وری تیم: ۱۸٪+"
                    else "• Revenue growth: 25%\n• Satisfaction: 92%\n• Efficiency: +18%",
                    layout = SlideLayoutType.TITLE_CONTENT,
                    themeId = "clean"
                )
            )
        )
    )

    fun saveCustomTemplate(context: Context, name: String, pres: ProPresentation, isRtl: Boolean) {
        val dir = File(context.filesDir, TEMPLATES_DIR).apply { mkdirs() }
        val id = "custom_${System.currentTimeMillis()}"
        val obj = JSONObject().apply {
            put("id", id)
            put("name", name.ifBlank { if (isRtl) "قالب سفارشی" else "Custom Template" })
            put("themeId", pres.slides.firstOrNull()?.themeId ?: "amoled")
            put("snapshot", SlidesPhase1Engine.toJson(pres))
        }
        File(dir, "$id.json").writeText(obj.toString())
        Toast.makeText(
            context,
            if (isRtl) "قالب ذخیره شد: $name" else "Template saved: $name",
            Toast.LENGTH_SHORT
        ).show()
    }

    fun loadCustomTemplates(context: Context): List<SlideTemplateItem> {
        val dir = File(context.filesDir, TEMPLATES_DIR)
        if (!dir.exists()) return emptyList()
        return dir.listFiles { f -> f.extension == "json" }
            ?.sortedByDescending { it.name }
            ?.mapNotNull { file ->
                runCatching {
                    val o = JSONObject(file.readText())
                    val pres = SlidesPhase1Engine.fromJson(o.optString("snapshot")) ?: return@runCatching null
                    val n = o.optString("name", "Custom")
                    SlideTemplateItem(
                        id = o.optString("id", file.nameWithoutExtension),
                        nameFa = n,
                        nameEn = n,
                        category = "custom",
                        themeId = o.optString("themeId", "amoled"),
                        slides = pres.slides
                    )
                }.getOrNull()
            } ?: emptyList()
    }

    fun sha256(input: String): String {
        val bytes = MessageDigest.getInstance("SHA-256").digest(input.toByteArray(Charsets.UTF_8))
        return bytes.joinToString("") { "%02x".format(it) }
    }
}

/**
 * 1) دیالوگ انیمیشن، انتقال بین اسلایدها و پیش‌نمایش زنده
 */
@Composable
fun SlideAnimationDialog(
    current: SlideAnimationConfig,
    slideTitle: String,
    palette: AppPalette,
    isRtl: Boolean,
    onApply: (SlideAnimationConfig) -> Unit,
    onDismiss: () -> Unit
) {
    var cfg by remember { mutableStateOf(current) }
    val scope = rememberCoroutineScope()
    val alphaAnim = remember { Animatable(1f) }
    val scaleAnim = remember { Animatable(1f) }
    val offsetY = remember { Animatable(0f) }

    fun playPreview() {
        scope.launch {
            alphaAnim.snapTo(1f)
            scaleAnim.snapTo(1f)
            offsetY.snapTo(0f)
            delay(cfg.delayMs.toLong())
            when (cfg.animType) {
                SlideAnimType.FADE_IN -> {
                    alphaAnim.snapTo(0f)
                    alphaAnim.animateTo(1f, tween(cfg.durationMs))
                }
                SlideAnimType.SLIDE_UP -> {
                    offsetY.snapTo(42f)
                    alphaAnim.snapTo(0.2f)
                    launch { alphaAnim.animateTo(1f, tween(cfg.durationMs)) }
                    offsetY.animateTo(0f, tween(cfg.durationMs))
                }
                SlideAnimType.ZOOM_IN -> {
                    scaleAnim.snapTo(0.55f)
                    scaleAnim.animateTo(1f, tween(cfg.durationMs))
                }
                SlideAnimType.PULSE -> {
                    scaleAnim.animateTo(1.12f, tween(cfg.durationMs / 2))
                    scaleAnim.animateTo(1f, tween(cfg.durationMs / 2))
                }
                SlideAnimType.FADE_OUT -> {
                    alphaAnim.animateTo(0.15f, tween(cfg.durationMs))
                    delay(250)
                    alphaAnim.animateTo(1f, tween(250))
                }
                SlideAnimType.NONE -> Unit
            }
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = palette.card,
        title = {
            Text(
                text = if (isRtl) "انیمیشن و انتقال اسلاید" else "Animations & Transitions",
                color = palette.text,
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(74.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(palette.surface)
                        .border(1.dp, palette.border, RoundedCornerShape(8.dp)),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = slideTitle.ifBlank { if (isRtl) "پیش‌نمایش" else "Preview" },
                        color = palette.text,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier
                            .offset(y = offsetY.value.dp)
                            .scale(scaleAnim.value)
                            .alpha(alphaAnim.value)
                    )
                }

                Text(if (isRtl) "نوع انیمیشن:" else "Animation:", color = palette.textMuted, fontSize = 11.5.sp)
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    SlideAnimType.entries.forEach { t ->
                        FilterChip(
                            selected = cfg.animType == t,
                            onClick = { cfg = cfg.copy(animType = t) },
                            label = { Text(if (isRtl) t.labelFa else t.labelEn, fontSize = 11.sp) }
                        )
                    }
                }

                Text(if (isRtl) "انتقال بین اسلایدها:" else "Transition:", color = palette.textMuted, fontSize = 11.5.sp)
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    SlideTransitionType.entries.forEach { tr ->
                        FilterChip(
                            selected = cfg.transitionType == tr,
                            onClick = { cfg = cfg.copy(transitionType = tr) },
                            label = { Text(if (isRtl) tr.labelFa else tr.labelEn, fontSize = 11.sp) }
                        )
                    }
                }

                Text(
                    text = (if (isRtl) "مدت زمان: " else "Duration: ") + "${cfg.durationMs} ms",
                    color = palette.textMuted,
                    fontSize = 11.5.sp
                )
                Slider(
                    value = cfg.durationMs.toFloat(),
                    onValueChange = { cfg = cfg.copy(durationMs = it.toInt()) },
                    valueRange = 200f..1500f,
                    colors = SliderDefaults.colors(thumbColor = Phase4Accent, activeTrackColor = Phase4Accent)
                )

                OutlinedButton(onClick = { playPreview() }, modifier = Modifier.fillMaxWidth()) {
                    Text(if (isRtl) "پخش پیش‌نمایش" else "Play Preview", color = palette.text)
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onApply(cfg); onDismiss() },
                colors = ButtonDefaults.buttonColors(containerColor = Phase4Accent)
            ) { Text(if (isRtl) "اعمال" else "Apply") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(if (isRtl) "بستن" else "Close", color = palette.textMuted)
            }
        }
    )
}

/**
 * 2) دیالوگ کتابخانه قالب‌ها و ذخیره ارائه فعلی به‌عنوان قالب
 */
@Composable
fun SlideTemplatesDialog(
    currentPresentation: ProPresentation,
    palette: AppPalette,
    isRtl: Boolean,
    onApplyTemplate: (SlideTemplateItem) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    var templateName by remember { mutableStateOf("") }
    var customList by remember { mutableStateOf(SlidesPhase4Engine.loadCustomTemplates(context)) }
    val allTemplates = remember(customList, isRtl) {
        customList + SlidesPhase4Engine.builtInTemplates(isRtl)
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = palette.card,
        title = {
            Text(
                text = if (isRtl) "قالب‌های آماده و سفارشی" else "Presentation Templates",
                color = palette.text,
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(
                        value = templateName,
                        onValueChange = { templateName = it },
                        label = { Text(if (isRtl) "نام قالب جدید..." else "New template name...") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    Button(
                        onClick = {
                            SlidesPhase4Engine.saveCustomTemplate(context, templateName.trim(), currentPresentation, isRtl)
                            templateName = ""
                            customList = SlidesPhase4Engine.loadCustomTemplates(context)
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = Phase4Accent)
                    ) { Text(if (isRtl) "ذخیره" else "Save") }
                }

                LazyColumn(
                    modifier = Modifier.heightIn(max = 260.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(allTemplates) { tpl ->
                        val theme = SlidesPhase1Engine.themeById(tpl.themeId)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .background(palette.surface)
                                .border(1.dp, palette.border, RoundedCornerShape(8.dp))
                                .clickable { onApplyTemplate(tpl); onDismiss() }
                                .padding(10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(width = 48.dp, height = 30.dp)
                                    .clip(RoundedCornerShape(4.dp))
                                    .background(theme.bgColor)
                                    .border(1.dp, theme.accentColor, RoundedCornerShape(4.dp))
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = if (isRtl) tpl.nameFa else tpl.nameEn,
                                    color = palette.text,
                                    fontSize = 12.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "${tpl.slides.size} " + (if (isRtl) "اسلاید" else "slides") + " • ${tpl.category}",
                                    color = palette.textMuted,
                                    fontSize = 11.sp
                                )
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

/**
 * 3) دیالوگ امنیت ارائه: رمز عبور، قفل ویرایش، محافظت محتوا و امضای دیجیتال
 */
@Composable
fun SlideSecurityDialog(
    current: PresentationSecurityConfig,
    palette: AppPalette,
    isRtl: Boolean,
    onApply: (PresentationSecurityConfig) -> Unit,
    onDismiss: () -> Unit
) {
    var passwordInput by remember { mutableStateOf("") }
    var readOnly by remember { mutableStateOf(current.readOnlyLock) }
    var protectContent by remember { mutableStateOf(current.protectContent) }
    var signer by remember { mutableStateOf(current.signerName) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = palette.card,
        title = {
            Text(
                text = if (isRtl) "امنیت و محافظت ارائه" else "Presentation Security",
                color = palette.text,
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = passwordInput,
                    onValueChange = { passwordInput = it },
                    label = {
                        Text(
                            if (current.hasPassword) {
                                if (isRtl) "رمز جدید (خالی = بدون تغییر)" else "New password (blank = keep)"
                            } else {
                                if (isRtl) "رمز عبور محافظت" else "Set password"
                            }
                        )
                    },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = signer,
                    onValueChange = { signer = it },
                    label = { Text(if (isRtl) "نام امضاکننده دیجیتال" else "Digital signature name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(if (isRtl) "قفل در برابر ویرایش" else "Read-only Lock", color = palette.text, fontSize = 12.5.sp)
                    Switch(
                        checked = readOnly,
                        onCheckedChange = { readOnly = it },
                        colors = SwitchDefaults.colors(checkedTrackColor = Phase4Accent)
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(if (isRtl) "محافظت از کپی/خروجی" else "Protect Content", color = palette.text, fontSize = 12.5.sp)
                    Switch(
                        checked = protectContent,
                        onCheckedChange = { protectContent = it },
                        colors = SwitchDefaults.colors(checkedTrackColor = Phase4Accent)
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val hash = if (passwordInput.isNotBlank()) SlidesPhase4Engine.sha256(passwordInput)
                    else current.passwordHash
                    onApply(
                        PresentationSecurityConfig(
                            passwordHash = hash,
                            readOnlyLock = readOnly,
                            protectContent = protectContent,
                            signerName = signer.trim()
                        )
                    )
                    onDismiss()
                },
                colors = ButtonDefaults.buttonColors(containerColor = Phase4Accent)
            ) { Text(if (isRtl) "ذخیره" else "Save") }
        },
        dismissButton = {
            TextButton(onClick = { onApply(PresentationSecurityConfig()); onDismiss() }) {
                Text(if (isRtl) "حذف قفل" else "Clear Lock", color = palette.textMuted)
            }
        }
    )
}
