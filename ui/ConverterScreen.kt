
package com.office.suite.ui

import android.content.Intent
import android.net.Uri
import android.provider.OpenableColumns
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import com.itextpdf.kernel.geom.PageSize
import com.itextpdf.kernel.geom.Rectangle
import com.office.suite.AppPalette
import kotlinx.coroutines.launch
import java.io.File

private val ConvAccent = Color(0xFF0F766E)
private val CloudAccent = Color(0xFF2563EB)

private enum class ConvCategory(val titleFa: String, val titleEn: String, val icon: ImageVector) {
    PDF_TO_OTHER("PDF به دیگران", "PDF → Other", Icons.Default.Output),
    OTHER_TO_PDF("دیگران به PDF", "Other → PDF", Icons.Default.Input),
    PDF_TOOLS("درون‌PDF", "PDF Tools", Icons.Default.Tune),
    SPECIAL("تخصصی PDF", "Specialized", Icons.Default.AutoFixHigh),
    HYBRID("ترکیبی", "Hybrid", Icons.Default.Layers),
    OCR("OCR", "OCR", Icons.Default.DocumentScanner),
    CLOUD("ابری / خودکار", "Cloud & API", Icons.Default.Cloud)
}

private data class ConvAction(
    val id: String,
    val titleFa: String,
    val titleEn: String,
    val descFa: String,
    val descEn: String,
    val category: ConvCategory,
    val isCloud: Boolean = false,
    val multiFile: Boolean = false,
    val needsSecondFile: Boolean = false,
    val needsUrl: Boolean = false,
    val needsTextParam: String? = null
)

private val AllConvActions: List<ConvAction> = listOf(
    // ۱) PDF به فرمت‌های دیگر
    ConvAction("p2docx", "PDF به Word (DOCX)", "PDF to Word (DOCX)", "آفلاین واقعی (Apache POI)", "Offline real DOCX", ConvCategory.PDF_TO_OTHER),
    ConvAction("p2docx_c", "PDF به Word (دقیق ابری)", "PDF to Word (Cloud)", "حفظ کامل چیدمان روی Render", "Layout-exact via Render", ConvCategory.PDF_TO_OTHER, isCloud = true),
    ConvAction("p2doc_c", "PDF به Word (DOC)", "PDF to Word (DOC)", "ابری (LibreOffice)", "Cloud LibreOffice", ConvCategory.PDF_TO_OTHER, isCloud = true),
    ConvAction("p2xlsx", "PDF به Excel (XLSX)", "PDF to Excel (XLSX)", "آفلاین واقعی (POI)", "Offline real XLSX", ConvCategory.PDF_TO_OTHER),
    ConvAction("p2xlsx_c", "PDF به Excel (جدول دقیق)", "PDF to Excel (Cloud)", "استخراج دقیق جداول", "Table-exact via Render", ConvCategory.PDF_TO_OTHER, isCloud = true),
    ConvAction("p2xls_c", "PDF به Excel (XLS)", "PDF to Excel (XLS)", "ابری (LibreOffice)", "Cloud LibreOffice", ConvCategory.PDF_TO_OTHER, isCloud = true),
    ConvAction("p2pptx", "PDF به PowerPoint (PPTX)", "PDF to PowerPoint", "آفلاین واقعی (اسلاید تصویری)", "Offline slide deck", ConvCategory.PDF_TO_OTHER),
    ConvAction("p2ppt_c", "PDF به PowerPoint (PPT)", "PDF to PPT (Cloud)", "ابری (LibreOffice)", "Cloud LibreOffice", ConvCategory.PDF_TO_OTHER, isCloud = true),
    ConvAction("p2jpg", "PDF به JPG", "PDF to JPG", "کیفیت بالا (آفلاین)", "High-res offline", ConvCategory.PDF_TO_OTHER),
    ConvAction("p2png", "PDF به PNG", "PDF to PNG", "بدون افت کیفیت (آفلاین)", "Lossless offline", ConvCategory.PDF_TO_OTHER),
    ConvAction("p2bmp", "PDF به BMP", "PDF to BMP", "انکودر بومی آفلاین", "Native offline encoder", ConvCategory.PDF_TO_OTHER),
    ConvAction("p2tiff", "PDF به TIFF", "PDF to TIFF", "انکودر بومی آفلاین", "Native offline encoder", ConvCategory.PDF_TO_OTHER),
    ConvAction("p2gif", "PDF به GIF متحرک", "PDF to GIF89a", "انیمیشن صفحات (آفلاین)", "Animated pages offline", ConvCategory.PDF_TO_OTHER),
    ConvAction("p2html", "PDF به HTML", "PDF to HTML", "خروجی وب RTL/LTR", "Web HTML output", ConvCategory.PDF_TO_OTHER),
    ConvAction("p2txt", "PDF به TXT", "PDF to TXT", "استخراج کامل متن", "Extract plain text", ConvCategory.PDF_TO_OTHER),
    ConvAction("p2rtf", "PDF به RTF", "PDF to RTF", "سازگار با Word", "Rich Text Format", ConvCategory.PDF_TO_OTHER),
    ConvAction("p2csv", "PDF به CSV", "PDF to CSV", "با BOM فارسی", "UTF-8 BOM CSV", ConvCategory.PDF_TO_OTHER),
    ConvAction("p2xml", "PDF به XML", "PDF to XML", "ساختار صفحه‌ای XML", "Structured XML", ConvCategory.PDF_TO_OTHER),
    ConvAction("p2epub", "PDF به EPUB", "PDF to EPUB", "کتاب الکترونیکی استاندارد", "Real EPUB container", ConvCategory.PDF_TO_OTHER),
    ConvAction("p2svg", "PDF به SVG", "PDF to SVG", "آفلاین (هر صفحه یک فایل)", "Offline SVG pages", ConvCategory.PDF_TO_OTHER),
    ConvAction("p2svg_c", "PDF به SVG برداری", "PDF to Vector SVG", "ابری (pdf2svg)", "Cloud vector pdf2svg", ConvCategory.PDF_TO_OTHER, isCloud = true),
    ConvAction("p2odt", "PDF به ODT", "PDF to ODT", "سند OpenDocument", "OpenDocument Text", ConvCategory.PDF_TO_OTHER),
    ConvAction("p2ods", "PDF به ODS", "PDF to ODS", "صفحه‌گسترده OpenDocument", "OpenDocument Sheet", ConvCategory.PDF_TO_OTHER),
    ConvAction("p2odp", "PDF به ODP", "PDF to ODP", "ارائه OpenDocument", "OpenDocument Slides", ConvCategory.PDF_TO_OTHER),

    // ۲) فرمت‌های دیگر به PDF
    ConvAction("w2p", "Word (DOC/DOCX) به PDF", "Word to PDF", "آفلاین (POI + iText 8)", "Offline POI + iText", ConvCategory.OTHER_TO_PDF),
    ConvAction("e2p", "Excel (XLS/XLSX) به PDF", "Excel to PDF", "آفلاین افقی A4", "Offline A4 landscape", ConvCategory.OTHER_TO_PDF),
    ConvAction("s2p", "PowerPoint (PPT/PPTX) به PDF", "Slides to PDF", "آفلاین (POI + iText 8)", "Offline POI + iText", ConvCategory.OTHER_TO_PDF),
    ConvAction("i2p", "تصاویر به PDF", "Images to PDF", "JPG/PNG/BMP/GIF/TIFF", "Multi-image to PDF", ConvCategory.OTHER_TO_PDF, multiFile = true),
    ConvAction("h2p", "HTML به PDF", "HTML to PDF", "iText 8 pdfHTML", "iText 8 pdfHTML", ConvCategory.OTHER_TO_PDF),
    ConvAction("t2p", "TXT به PDF", "TXT to PDF", "آفلاین سریع", "Fast offline", ConvCategory.OTHER_TO_PDF),
    ConvAction("rtf2p", "RTF / CSV / XML به PDF", "RTF/CSV/XML to PDF", "تبدیل مستقیم متنی", "Direct text render", ConvCategory.OTHER_TO_PDF),
    ConvAction("epub2p", "EPUB / ODT / ODS / ODP به PDF", "EPUB/ODF to PDF", "آفلاین واقعی", "Offline extraction", ConvCategory.OTHER_TO_PDF),
    ConvAction("svg2p", "SVG به PDF", "SVG to PDF", "آفلاین مستقیم", "Offline direct", ConvCategory.OTHER_TO_PDF),
    ConvAction("md2p", "Markdown به PDF", "Markdown to PDF", "CommonMark + جداول GFM", "CommonMark + GFM", ConvCategory.OTHER_TO_PDF),
    ConvAction("url2p", "لینک وب (Web Page) به PDF", "Web Page URL to PDF", "دانلود مستقیم و تبدیل", "Fetch URL to PDF", ConvCategory.OTHER_TO_PDF, needsUrl = true),
    ConvAction("any2p_c", "هر فرمتی به PDF (ابری)", "Any to PDF (Cloud)", "DWG/DXF/XPS/DOCX/Office", "Render LibreOffice/CAD", ConvCategory.OTHER_TO_PDF, isCloud = true),

    // ۳) عملیات درون‌PDF
    ConvAction("merge", "ادغام چند PDF (Merge)", "Merge PDFs", "انتخاب چند فایل", "Select 2+ PDFs", ConvCategory.PDF_TOOLS, multiFile = true),
    ConvAction("split", "تقسیم PDF (محدوده)", "Split Range", "استخراج مثلاً 1-3", "Extract e.g. 1-3", ConvCategory.PDF_TOOLS, needsTextParam = "محدوده صفحات (مثال: 1-3)"),
    ConvAction("delete_p", "حذف صفحات", "Delete Pages", "مثال: 2,4", "e.g. 2,4", ConvCategory.PDF_TOOLS, needsTextParam = "شماره صفحات برای حذف (مثال: 2,4)"),
    ConvAction("reorder", "جابجایی و ترتیب صفحات", "Reorder Pages", "مثال: 3,1,2", "e.g. 3,1,2", ConvCategory.PDF_TOOLS, needsTextParam = "ترتیب جدید (مثال: 3,1,2)"),
    ConvAction("rotate", "چرخش ۹۰ درجه صفحات", "Rotate 90°", "چرخش همه صفحات", "Rotate all pages", ConvCategory.PDF_TOOLS),
    ConvAction("crop", "برش حاشیه (Crop)", "Crop Margins", "برش استاندارد ۳۶pt", "Crop 36pt margins", ConvCategory.PDF_TOOLS),
    ConvAction("compress", "فشرده‌سازی جریان PDF", "Compress (Lossless)", "بدون افت کیفیت متن", "Stream compression", ConvCategory.PDF_TOOLS),
    ConvAction("quality_off", "تنظیم سطح کیفیت (آفلاین)", "Set PDF Quality (Offline)", "کیفیت ۳۰ تا ۹۵ درصد", "Raster quality 30..95", ConvCategory.PDF_TOOLS, needsTextParam = "کیفیت بین 30 تا 95 (مثال: 70)"),
    ConvAction("quality_c", "تنظیم کیفیت (ابری GS)", "Set Quality (Cloud GS)", "screen / ebook / printer / prepress", "Ghostscript preset", ConvCategory.PDF_TOOLS, isCloud = true, needsTextParam = "screen یا ebook یا printer یا prepress"),
    ConvAction("encrypt", "افزودن رمز عبور AES-256", "Encrypt AES-256", "قفل امنیتی قوی", "Strong AES-256 lock", ConvCategory.PDF_TOOLS, needsTextParam = "رمز عبور جدید"),
    ConvAction("decrypt", "حذف رمز عبور", "Decrypt PDF", "نیازمند رمز فعلی", "Requires password", ConvCategory.PDF_TOOLS, needsTextParam = "رمز عبور فعلی PDF"),
    ConvAction("watermark", "افزودن واترمارک متنی", "Add Watermark", "متن مورب روی صفحات", "Diagonal watermark", ConvCategory.PDF_TOOLS, needsTextParam = "متن واترمارک"),
    ConvAction("header_footer", "سربرگ، پابرگ و شماره صفحه", "Header/Footer & #", "شماره‌گذاری خودکار", "Auto page numbers", ConvCategory.PDF_TOOLS, needsTextParam = "متن پابرگ (یا خالی)"),
    ConvAction("bookmark", "افزودن نشانک (Bookmark)", "Add Bookmark", "مثال: فصل اول|1", "e.g. Chapter 1|1", ConvCategory.PDF_TOOLS, needsTextParam = "عنوان|شماره صفحه"),
    ConvAction("link_add", "افزودن لینک و هایپرلینک", "Add Hyperlink", "روی صفحه اول", "Clickable URI rect", ConvCategory.PDF_TOOLS, needsTextParam = "آدرس لینک (مثال: https://example.com)"),
    ConvAction("highlight", "افزودن هایلایت / یادداشت", "Add Note & Highlight", "روی صفحه اول", "Annotate page 1", ConvCategory.PDF_TOOLS, needsTextParam = "متن یادداشت"),
    ConvAction("form_add", "افزودن فیلد فرم قابل پر کردن", "Add Fillable Field", "ایجاد AcroForm واقعی", "Real AcroForm field", ConvCategory.PDF_TOOLS, needsTextParam = "نام فیلد فرم"),
    ConvAction("form_fill", "پر کردن فرم PDF", "Fill PDF Form", "مثال: Field1=Ali,Field2=123", "key=value pairs", ConvCategory.PDF_TOOLS, needsTextParam = "مقادیر فرم (نام=مقدار، جدا با کاما)"),
    ConvAction("form_extract", "استخراج داده‌های فرم", "Extract Form Data", "خروجی JSON/TXT", "Dump AcroForm values", ConvCategory.PDF_TOOLS),
    ConvAction("sign_p12", "افزودن امضای دیجیتال (.p12)", "Digital Sign (.p12)", "PDF + فایل گواهی .p12 ابری", "Cloud PKCS#12 sign", ConvCategory.PDF_TOOLS, isCloud = true, needsSecondFile = true, needsTextParam = "رمز عبور فایل .p12"),
    ConvAction("rm_sig", "حذف امضای دیجیتال", "Remove Signatures", "پاک‌کردن فیلدهای امضا", "Remove Sig fields", ConvCategory.PDF_TOOLS),
    ConvAction("redact", "پاک‌سازی حساس (آفلاین)", "Visual Redact", "پوشش سیاه + حذف متادیتا", "Mask + scrub metadata", ConvCategory.PDF_TOOLS),
    ConvAction("redact_c", "پاک‌سازی واقعی متن (ابری)", "True Redact (Cloud)", "حذف جریان متن (PyMuPDF)", "True stream redaction", ConvCategory.PDF_TOOLS, isCloud = true, needsTextParam = "عبارت حساس برای حذف"),
    ConvAction("compare", "مقایسه دو PDF", "Compare 2 PDFs", "خروجی PDF اختلاف‌ها", "Diff summary & PDF", ConvCategory.PDF_TOOLS, needsSecondFile = true),
    ConvAction("gray", "تبدیل به سیاه‌وسفید", "Convert to Grayscale", "آفلاین (رستر)", "Offline raster gray", ConvCategory.PDF_TOOLS),
    ConvAction("gray_c", "سیاه‌وسفید برداری (ابری)", "Vector Grayscale", "حفظ متن (Ghostscript)", "Ghostscript DeviceGray", ConvCategory.PDF_TOOLS, isCloud = true),
    ConvAction("pdfa_c", "تبدیل به PDF/A-2 (ابری)", "Convert to PDF/A-2", "استاندارد بایگانی", "Archival PDF/A-2", ConvCategory.PDF_TOOLS, isCloud = true),
    ConvAction("pdfx_c", "تبدیل به PDF/X (ابری)", "Convert to PDF/X", "استاندارد چاپ CMYK", "Print CMYK PDF/X", ConvCategory.PDF_TOOLS, isCloud = true),
    ConvAction("lin_c", "خطی‌سازی (Fast Web View)", "Linearize (qpdf)", "ابری (qpdf)", "Cloud qpdf linearize", ConvCategory.PDF_TOOLS, isCloud = true),
    ConvAction("meta_clear", "حذف کامل متادیتا", "Clear Metadata", "Title/Author/XMP", "Scrub all metadata", ConvCategory.PDF_TOOLS),
    ConvAction("meta_edit", "ویرایش عنوان متادیتا", "Edit Metadata Title", "تغییر مشخصات PDF", "Update info dict", ConvCategory.PDF_TOOLS, needsTextParam = "عنوان جدید سند"),
    ConvAction("assets", "استخراج تصاویر/فونت/لینک/متن", "Extract All Assets", "استخراج یک‌جای منابع", "Images, fonts, links", ConvCategory.PDF_TOOLS),
    ConvAction("attach_add", "افزودن فایل پیوست", "Attach File to PDF", "انتخاب PDF + پیوست", "PDF + attachment", ConvCategory.PDF_TOOLS, needsSecondFile = true),
    ConvAction("attach_rm", "حذف همه پیوست‌ها", "Remove Attachments", "پاک‌کردن EmbeddedFiles", "Clear EmbeddedFiles", ConvCategory.PDF_TOOLS),
    ConvAction("layer_add", "افزودن لایه (Layer OCG)", "Add Layer (OCG)", "لایه متن قابل خاموش‌کردن", "Optional Content Group", ConvCategory.PDF_TOOLS, needsTextParam = "نام لایه|متن روی لایه"),
    ConvAction("layer_rm", "حذف لایه‌ها", "Remove Layers", "پاک‌کردن OCProperties", "Strip OCProperties", ConvCategory.PDF_TOOLS),

    // ۴) ابزارهای تخصصی PDF به PDF
    ConvAction("resize_a4", "تغییر اندازه به A4", "Resize to A4", "حاشیه استاندارد ۲۰pt", "Fit to A4 + 20pt", ConvCategory.SPECIAL),
    ConvAction("resize_land", "تغییر جهت به افقی (Landscape)", "Change to Landscape", "A4 افقی با حاشیه", "A4 Landscape fit", ConvCategory.SPECIAL),
    ConvAction("resize_custom", "تغییر حاشیه و اندازه دلخواه", "Custom Margin & Size", "مثال: 40|L (یا P عمودی)", "margin|L or P", ConvCategory.SPECIAL, needsTextParam = "حاشیه به pt|جهت L یا P (مثال: 40|P)"),
    ConvAction("letterhead", "افزودن کاغذ سربرگ", "Apply Letterhead", "PDF اصلی + PDF سربرگ", "Content + letterhead", ConvCategory.SPECIAL, needsSecondFile = true),
    ConvAction("split_bm", "تقسیم بر اساس نشانک", "Split by Bookmarks", "هر فصل یک فایل", "Split per outline", ConvCategory.SPECIAL),
    ConvAction("split_sz", "تقسیم بر اساس حجم (MB)", "Split by Size (MB)", "حداکثر حجم هر فایل", "Max MB per part", ConvCategory.SPECIAL, needsTextParam = "حداکثر حجم به مگابایت (مثال: 2)"),

    // ۵) تبدیل‌های ترکیبی
    ConvAction("hyb_w", "PDF → Word → PDF", "PDF → DOCX → PDF", "تبدیل رفت‌وبرگشتی", "Roundtrip via DOCX", ConvCategory.HYBRID),
    ConvAction("hyb_e", "PDF → Excel → PDF", "PDF → XLSX → PDF", "تبدیل رفت‌وبرگشتی", "Roundtrip via XLSX", ConvCategory.HYBRID),
    ConvAction("hyb_i", "PDF → Image → PDF", "PDF → JPG → PDF", "تصویری‌کردن یکپارچه", "Flatten via images", ConvCategory.HYBRID),
    ConvAction("hyb_h", "PDF → HTML → PDF", "PDF → HTML → PDF", "بازتولید وب", "Roundtrip via HTML", ConvCategory.HYBRID),
    ConvAction("camera_scan", "عکس گرفتن با دوربین به PDF", "Camera Scan to PDF", "دوربین ← اسکن واضح PDF", "Take photo → PDF", ConvCategory.HYBRID),
    ConvAction("scan_pdf", "اسکن سند (از گالری) به PDF", "Scan Enhance to PDF", "سیاه‌وسفید واضح از عکس", "Crisp B/W scan PDF", ConvCategory.HYBRID, multiFile = true),
    ConvAction("multi_mix", "ترکیب چند فرمت در یک PDF", "Mix Multi-Format", "DOCX/XLSX/IMG/MD/PDF", "Merge mixed files", ConvCategory.HYBRID, multiFile = true),

    // ۶) OCR
    ConvAction("ocr_pdf", "PDF تصویری به PDF متنی (آفلاین)", "Image PDF → Searchable", "Tesseract آفلاین", "Offline Tesseract", ConvCategory.OCR),
    ConvAction("ocr_img", "تصویر/اسکن به PDF متنی (آفلاین)", "Image → Searchable PDF", "Tesseract آفلاین", "Offline Tesseract", ConvCategory.OCR),
    ConvAction("ocr_docx", "PDF تصویری به Word (OCR)", "OCR PDF → Word", "آفلاین (Tesseract + POI)", "Offline OCR to DOCX", ConvCategory.OCR),
    ConvAction("ocr_xlsx", "PDF تصویری به Excel (OCR)", "OCR PDF → Excel", "آفلاین (Tesseract + POI)", "Offline OCR to XLSX", ConvCategory.OCR),
    ConvAction("ocr_txt", "PDF تصویری به TXT (OCR)", "OCR PDF → TXT", "آفلاین (Tesseract)", "Offline OCR to TXT", ConvCategory.OCR),
    ConvAction("ocr_c", "PDF اسکن‌شده به متنی (ابری فارسی)", "OCR PDF (Cloud fa+en)", "OCRmyPDF دقیق فارسی", "Cloud OCRmyPDF", ConvCategory.OCR, isCloud = true),

    // ۷) ابری و خودکارسازی
    ConvAction("watch_local", "اجرای پوشه نظارتی (Watch Folder)", "Run Watch Folder", "مسیر AliOfficeWatch/in", "Process queued files", ConvCategory.CLOUD),
    ConvAction("url2p_c", "لینک وب به PDF (ابری)", "Web URL to PDF (Cloud)", "رندر واقعی WeasyPrint", "WeasyPrint via Render", ConvCategory.CLOUD, isCloud = true, needsUrl = true)
)

@Composable
fun ConverterScreen(
    palette: AppPalette,
    isRtl: Boolean
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var selectedCategory by remember { mutableStateOf(ConvCategory.PDF_TO_OTHER) }
    var busy by remember { mutableStateOf(false) }
    var statusMessage by remember { mutableStateOf("") }
    var showCloudDialog by remember { mutableStateOf(false) }

    var pendingAction by remember { mutableStateOf<ConvAction?>(null) }
    var pendingFirstUri by remember { mutableStateOf<Uri?>(null) }
    var pendingFirstName by remember { mutableStateOf("") }
    var pendingSecondUri by remember { mutableStateOf<Uri?>(null) }
    var pendingSecondName by remember { mutableStateOf("") }
    var pendingCameraUri by remember { mutableStateOf<Uri?>(null) }

    var showParamDialog by remember { mutableStateOf(false) }
    var paramInput by remember { mutableStateOf("") }
    var showUrlDialog by remember { mutableStateOf(false) }
    var urlInput by remember { mutableStateOf("https://") }

    fun getFileName(uri: Uri): String {
        runCatching {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                if (c.moveToFirst()) {
                    val idx = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (idx >= 0) c.getString(idx)?.takeIf { it.isNotBlank() }?.let { return it }
                }
            }
        }
        return uri.lastPathSegment?.substringAfterLast('/') ?: "document"
    }

    fun finishSuccess(file: File, mime: String) {
        statusMessage = if (isRtl) "✅ انجام شد: ${file.name}" else "✅ Done: ${file.name}"
        Toast.makeText(context, statusMessage, Toast.LENGTH_SHORT).show()
        ConverterHeavyEngine.shareFile(context, file, mime)
    }

    fun finishMultiSuccess(files: List<File>, mime: String) {
        statusMessage = if (isRtl) "✅ ${files.size} فایل ساخته شد" else "✅ Created ${files.size} files"
        Toast.makeText(context, statusMessage, Toast.LENGTH_SHORT).show()
        files.firstOrNull()?.let { ConverterHeavyEngine.shareFile(context, it, mime) }
    }

    fun finishError(err: Throwable) {
        statusMessage = "❌ ${err.message ?: "Error"}"
        Toast.makeText(context, statusMessage, Toast.LENGTH_LONG).show()
    }

    fun executeAction(
        action: ConvAction,
        uri1: Uri?,
        name1: String,
        uri2: Uri? = null,
        name2: String = "",
        multi: List<Uri> = emptyList(),
        param: String = "",
        url: String = ""
    ) {
        busy = true
        statusMessage = if (isRtl) "در حال پردازش..." else "Processing..."
        scope.launch {
            runCatching {
                when (action.id) {
                    // --- Category 1 ---
                    "p2docx" -> PdfProSuiteEngine.pdfToDocx(context, uri1!!, name1).getOrThrow().let { finishSuccess(it, "application/vnd.openxmlformats-officedocument.wordprocessingml.document") }
                    "p2docx_c" -> AliCloudApiClient.uploadAndConvert(context, "/convert/pdf-to/docx", uri1!!, name1, "docx").getOrThrow().let { finishSuccess(it, "application/vnd.openxmlformats-officedocument.wordprocessingml.document") }
                    "p2doc_c" -> AliCloudApiClient.uploadAndConvert(context, "/convert/pdf-to/doc", uri1!!, name1, "doc").getOrThrow().let { finishSuccess(it, "application/msword") }
                    "p2xlsx" -> PdfProSuiteEngine.pdfToXlsx(context, uri1!!, name1).getOrThrow().let { finishSuccess(it, "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet") }
                    "p2xlsx_c" -> AliCloudApiClient.uploadAndConvert(context, "/convert/pdf-to/xlsx", uri1!!, name1, "xlsx").getOrThrow().let { finishSuccess(it, "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet") }
                    "p2xls_c" -> AliCloudApiClient.uploadAndConvert(context, "/convert/pdf-to/xls", uri1!!, name1, "xls").getOrThrow().let { finishSuccess(it, "application/vnd.ms-excel") }
                    "p2pptx" -> PdfProSuiteEngine.pdfToPptx(context, uri1!!, name1).getOrThrow().let { finishSuccess(it, "application/vnd.openxmlformats-officedocument.presentationml.presentation") }
                    "p2ppt_c" -> AliCloudApiClient.uploadAndConvert(context, "/convert/pdf-to/ppt", uri1!!, name1, "ppt").getOrThrow().let { finishSuccess(it, "application/vnd.ms-powerpoint") }
                    "p2jpg" -> PdfProSuiteEngine.pdfToImagesFormat(context, uri1!!, "jpg", name1).getOrThrow().let { finishMultiSuccess(it, "image/jpeg") }
                    "p2png" -> PdfProSuiteEngine.pdfToImagesFormat(context, uri1!!, "png", name1).getOrThrow().let { finishMultiSuccess(it, "image/png") }
                    "p2bmp" -> PdfProSuiteEngine.pdfToImagesFormat(context, uri1!!, "bmp", name1).getOrThrow().let { finishMultiSuccess(it, "image/bmp") }
                    "p2tiff" -> PdfProSuiteEngine.pdfToImagesFormat(context, uri1!!, "tiff", name1).getOrThrow().let { finishMultiSuccess(it, "image/tiff") }
                    "p2gif" -> PdfProSuiteEngine.pdfToImagesFormat(context, uri1!!, "gif", name1).getOrThrow().let { finishMultiSuccess(it, "image/gif") }
                    "p2html" -> PdfProSuiteEngine.pdfToHtml(context, uri1!!, name1, isRtl).getOrThrow().let { finishSuccess(it, "text/html") }
                    "p2txt" -> PdfProSuiteEngine.pdfToTxt(context, uri1!!, name1).getOrThrow().let { finishSuccess(it, "text/plain") }
                    "p2rtf" -> PdfProSuiteEngine.pdfToRtf(context, uri1!!, name1).getOrThrow().let { finishSuccess(it, "application/rtf") }
                    "p2csv" -> PdfProSuiteEngine.pdfToCsv(context, uri1!!, name1).getOrThrow().let { finishSuccess(it, "text/csv") }
                    "p2xml" -> PdfProSuiteEngine.pdfToXml(context, uri1!!, name1).getOrThrow().let { finishSuccess(it, "application/xml") }
                    "p2epub" -> PdfProSuiteEngine.pdfToEpub(context, uri1!!, name1).getOrThrow().let { finishSuccess(it, "application/epub+zip") }
                    "p2svg" -> PdfProSuiteEngine.pdfToSvg(context, uri1!!, name1).getOrThrow().let { finishMultiSuccess(it, "image/svg+xml") }
                    "p2svg_c" -> AliCloudApiClient.uploadAndConvert(context, "/convert/pdf-to/svg", uri1!!, name1, "zip").getOrThrow().let { finishSuccess(it, "application/zip") }
                    "p2odt" -> PdfProSuiteEngine.pdfToOpenDoc(context, uri1!!, "odt", name1).getOrThrow().let { finishSuccess(it, "application/vnd.oasis.opendocument.text") }
                    "p2ods" -> PdfProSuiteEngine.pdfToOpenDoc(context, uri1!!, "ods", name1).getOrThrow().let { finishSuccess(it, "application/vnd.oasis.opendocument.spreadsheet") }
                    "p2odp" -> PdfProSuiteEngine.pdfToOpenDoc(context, uri1!!, "odp", name1).getOrThrow().let { finishSuccess(it, "application/vnd.oasis.opendocument.presentation") }

                    // --- Category 2 ---
                    "w2p" -> ConverterHeavyEngine.wordToPdf(context, uri1!!, name1, isRtl).getOrThrow().let { finishSuccess(it, "application/pdf") }
                    "e2p" -> ConverterHeavyEngine.excelToPdf(context, uri1!!, name1, isRtl).getOrThrow().let { finishSuccess(it, "application/pdf") }
                    "s2p" -> ConverterHeavyEngine.slidesToPdf(context, uri1!!, name1, isRtl).getOrThrow().let { finishSuccess(it, "application/pdf") }
                    "i2p" -> PdfProSuiteEngine.imagesOrScanToPdf(context, multi, "Images_To_PDF", false).getOrThrow().let { finishSuccess(it, "application/pdf") }
                    "h2p" -> {
                        val html = context.contentResolver.openInputStream(uri1!!)?.bufferedReader()?.use { it.readText() }.orEmpty()
                        ConverterHeavyEngine.htmlToPdf(context, html, name1).getOrThrow().let { finishSuccess(it, "application/pdf") }
                    }
                    "t2p" -> ConverterHeavyEngine.textUriToPdf(context, uri1!!, name1).getOrThrow().let { finishSuccess(it, "application/pdf") }
                    "rtf2p" -> PdfProSuiteEngine.rtfOrXmlOrCsvToPdf(context, uri1!!, name1, isRtl).getOrThrow().let { finishSuccess(it, "application/pdf") }
                    "epub2p" -> PdfProSuiteEngine.epubOrOpenDocToPdf(context, uri1!!, name1, isRtl).getOrThrow().let { finishSuccess(it, "application/pdf") }
                    "svg2p" -> PdfProSuiteEngine.svgUriToPdf(context, uri1!!, name1).getOrThrow().let { finishSuccess(it, "application/pdf") }
                    "md2p" -> {
                        val md = context.contentResolver.openInputStream(uri1!!)?.bufferedReader()?.use { it.readText() }.orEmpty()
                        ConverterHeavyEngine.markdownToPdf(context, md, name1, isRtl).getOrThrow().let { finishSuccess(it, "application/pdf") }
                    }
                    "url2p" -> PdfProSuiteEngine.urlToPdf(context, url, "WebPage").getOrThrow().let { finishSuccess(it, "application/pdf") }
                    "any2p_c" -> AliCloudApiClient.uploadAndConvert(context, "/convert/to-pdf", uri1!!, name1, "pdf").getOrThrow().let { finishSuccess(it, "application/pdf") }

                    // --- Category 3 ---
                    "merge" -> PdfHeavyEngine.mergePdfs(context, multi, "Merged_PDF").getOrThrow().let { finishSuccess(it, "application/pdf") }
                    "split" -> {
                        val parts = param.split("-", ":", " ").mapNotNull { it.trim().toIntOrNull() }
                        val from = parts.getOrNull(0) ?: 1
                        val to = parts.getOrNull(1) ?: from
                        PdfHeavyEngine.splitPdfRange(context, uri1!!, from, to, "${name1}_split").getOrThrow().let { finishSuccess(it, "application/pdf") }
                    }
                    "delete_p" -> {
                        val set = param.split(",", " ", "،").mapNotNull { it.trim().toIntOrNull() }.toSet()
                        PdfProSuiteEngine.deletePages(context, uri1!!, set, "${name1}_del").getOrThrow().let { finishSuccess(it, "application/pdf") }
                    }
                    "reorder" -> {
                        val order = param.split(",", " ", "،").mapNotNull { it.trim().toIntOrNull() }
                        PdfProSuiteEngine.reorderPages(context, uri1!!, order, "${name1}_reord").getOrThrow().let { finishSuccess(it, "application/pdf") }
                    }
                    "rotate" -> PdfHeavyEngine.rotateAllPages(context, uri1!!, 90, "${name1}_rot").getOrThrow().let { finishSuccess(it, "application/pdf") }
                    "crop" -> PdfProSuiteEngine.cropPages(context, uri1!!, 36f, 36f, 36f, 36f, "${name1}_crop").getOrThrow().let { finishSuccess(it, "application/pdf") }
                    "compress" -> PdfProSuiteEngine.compressAndOptimize(context, uri1!!, null, "${name1}_opt").getOrThrow().let { finishSuccess(it, "application/pdf") }
                    "quality_off" -> {
                        val q = param.trim().toIntOrNull()?.coerceIn(30, 95) ?: 70
                        PdfProSuiteEngine.compressAndOptimize(context, uri1!!, q, "${name1}_q$q").getOrThrow().let { finishSuccess(it, "application/pdf") }
                    }
                    "quality_c" -> {
                        val preset = param.trim().lowercase().takeIf { it in listOf("screen", "ebook", "printer", "prepress") } ?: "ebook"
                        AliCloudApiClient.uploadAndConvert(context, "/pdf/compress", uri1!!, name1, "pdf", mapOf("preset" to preset)).getOrThrow().let { finishSuccess(it, "application/pdf") }
                    }
                    "encrypt" -> PdfHeavyEngine.encryptPdfAes256(context, uri1!!, param, param, true, "${name1}_locked").getOrThrow().let { finishSuccess(it, "application/pdf") }
                    "decrypt" -> PdfHeavyEngine.decryptPdf(context, uri1!!, param, "${name1}_unlocked").getOrThrow().let { finishSuccess(it, "application/pdf") }
                    "watermark" -> PdfHeavyEngine.addTextWatermark(context, uri1!!, param, "${name1}_wm").getOrThrow().let { finishSuccess(it, "application/pdf") }
                    "header_footer" -> PdfProSuiteEngine.addHeaderFooterAndPageNumbers(context, uri1!!, "", param, true, "${name1}_num").getOrThrow().let { finishSuccess(it, "application/pdf") }
                    "bookmark" -> {
                        val sp = param.split("|")
                        val title = sp.getOrNull(0)?.ifBlank { "Bookmark" } ?: "Bookmark"
                        val pageNum = sp.getOrNull(1)?.trim()?.toIntOrNull() ?: 1
                        PdfProSuiteEngine.addBookmark(context, uri1!!, title, pageNum, "${name1}_bm").getOrThrow().let { finishSuccess(it, "application/pdf") }
                    }
                    "link_add" -> {
                        val targetUrl = param.trim().ifBlank { "https://example.com" }
                        PdfProSuiteEngine.addLinkCommentOrHighlight(context, uri1!!, 1, Rectangle(50f, 700f, 280f, 740f), targetUrl, null, false, "${name1}_link").getOrThrow().let { finishSuccess(it, "application/pdf") }
                    }
                    "highlight" -> PdfProSuiteEngine.addLinkCommentOrHighlight(context, uri1!!, 1, Rectangle(50f, 700f, 250f, 740f), null, param, true, "${name1}_hl").getOrThrow().let { finishSuccess(it, "application/pdf") }
                    "form_add" -> PdfProSuiteEngine.createFillableField(context, uri1!!, param.ifBlank { "Field1" }, "", 1, Rectangle(60f, 680f, 280f, 710f), "${name1}_form").getOrThrow().let { finishSuccess(it, "application/pdf") }
                    "form_fill" -> {
                        val pairs = param.split(",", "،")
                            .mapNotNull { entry ->
                                val idx = entry.indexOf('=')
                                if (idx > 0) entry.substring(0, idx).trim() to entry.substring(idx + 1).trim() else null
                            }.toMap()
                        val res = PdfProSuiteEngine.fillOrExtractForm(context, uri1!!, pairs, false, "${name1}_filled").getOrThrow()
                        finishSuccess(res.outputFile, "application/pdf")
                    }
                    "form_extract" -> {
                        val res = PdfProSuiteEngine.fillOrExtractForm(context, uri1!!).getOrThrow()
                        val txt = File(context.getExternalFilesDir(null) ?: context.filesDir, "${name1}_fields.txt")
                        txt.writeText(res.fields.entries.joinToString("\n") { "${it.key}: ${it.value}" }.ifBlank { "No form fields found." })
                        finishSuccess(txt, "text/plain")
                    }
                    "sign_p12" -> AliCloudApiClient.uploadTwoFilesAndConvert(
                        context = context,
                        endpointPath = "/pdf/sign-p12",
                        firstFieldName = "file",
                        firstUri = uri1!!,
                        firstFileName = name1,
                        secondFieldName = "cert_p12",
                        secondUri = uri2!!,
                        secondFileName = name2,
                        outputExt = "pdf",
                        extraFields = mapOf("password" to param)
                    ).getOrThrow().let { finishSuccess(it, "application/pdf") }
                    "rm_sig" -> PdfProSuiteEngine.removeDigitalSignatures(context, uri1!!, "${name1}_nosig").getOrThrow().let { finishSuccess(it, "application/pdf") }
                    "redact" -> PdfProSuiteEngine.visualRedactAndScrubMetadata(context, uri1!!, 1, listOf(Rectangle(40f, 680f, 300f, 720f)), "${name1}_red").getOrThrow().let { finishSuccess(it, "application/pdf") }
                    "redact_c" -> AliCloudApiClient.uploadAndConvert(context, "/pdf/redact", uri1!!, name1, "pdf", mapOf("phrase" to param)).getOrThrow().let { finishSuccess(it, "application/pdf") }
                    "compare" -> {
                        val rep = PdfProSuiteEngine.compareTwoPdfs(context, uri1!!, uri2!!).getOrThrow()
                        statusMessage = rep.textDiffSummary.take(120)
                        finishSuccess(rep.diffPdfFile, "application/pdf")
                    }
                    "gray" -> PdfProSuiteEngine.convertToGrayscale(context, uri1!!, 85, "${name1}_gray").getOrThrow().let { finishSuccess(it, "application/pdf") }
                    "gray_c" -> AliCloudApiClient.uploadAndConvert(context, "/pdf/grayscale", uri1!!, name1, "pdf").getOrThrow().let { finishSuccess(it, "application/pdf") }
                    "pdfa_c" -> AliCloudApiClient.uploadAndConvert(context, "/pdf/pdfa", uri1!!, name1, "pdf").getOrThrow().let { finishSuccess(it, "application/pdf") }
                    "pdfx_c" -> AliCloudApiClient.uploadAndConvert(context, "/pdf/pdfx", uri1!!, name1, "pdf").getOrThrow().let { finishSuccess(it, "application/pdf") }
                    "lin_c" -> AliCloudApiClient.uploadAndConvert(context, "/pdf/linearize", uri1!!, name1, "pdf").getOrThrow().let { finishSuccess(it, "application/pdf") }
                    "meta_clear" -> PdfProSuiteEngine.editOrClearMetadata(context, uri1!!, clearAll = true, name = "${name1}_nometa").getOrThrow().let { finishSuccess(it, "application/pdf") }
                    "meta_edit" -> PdfProSuiteEngine.editOrClearMetadata(context, uri1!!, title = param, name = "${name1}_meta").getOrThrow().let { finishSuccess(it, "application/pdf") }
                    "assets" -> {
                        val a = PdfProSuiteEngine.extractAllAssets(context, uri1!!, name1).getOrThrow()
                        statusMessage = if (isRtl) {
                            "استخراج شد: ${a.images.size} تصویر، ${a.fonts.size} فونت، ${a.links.size} لینک"
                        } else {
                            "Extracted: ${a.images.size} images, ${a.fonts.size} fonts, ${a.links.size} links"
                        }
                        ConverterHeavyEngine.shareFile(context, a.textFile, "text/plain")
                    }
                    "attach_add" -> PdfProSuiteEngine.addEmbeddedAttachment(context, uri1!!, uri2!!, name2, "${name1}_att").getOrThrow().let { finishSuccess(it, "application/pdf") }
                    "attach_rm" -> PdfProSuiteEngine.removeAllAttachments(context, uri1!!, "${name1}_noatt").getOrThrow().let { finishSuccess(it, "application/pdf") }
                    "layer_add" -> {
                        val sp = param.split("|")
                        val lName = sp.getOrNull(0)?.ifBlank { "AliLayer" } ?: "AliLayer"
                        val lText = sp.getOrNull(1).orEmpty()
                        PdfProSuiteEngine.addOrRemoveLayer(context, uri1!!, lName, lText, false, "${name1}_layer").getOrThrow().let { finishSuccess(it, "application/pdf") }
                    }
                    "layer_rm" -> PdfProSuiteEngine.addOrRemoveLayer(context, uri1!!, removeLayers = true, name = "${name1}_nolayer").getOrThrow().let { finishSuccess(it, "application/pdf") }

                    // --- Category 4 ---
                    "resize_a4" -> PdfProSuiteEngine.resizeOrOrientPages(context, uri1!!, PageSize.A4, false, 20f, "${name1}_A4").getOrThrow().let { finishSuccess(it, "application/pdf") }
                    "resize_land" -> PdfProSuiteEngine.resizeOrOrientPages(context, uri1!!, PageSize.A4, true, 18f, "${name1}_land").getOrThrow().let { finishSuccess(it, "application/pdf") }
                    "resize_custom" -> {
                        val sp = param.split("|")
                        val margin = sp.getOrNull(0)?.trim()?.toFloatOrNull()?.coerceIn(0f, 120f) ?: 24f
                        val isLand = sp.getOrNull(1)?.trim()?.uppercase() == "L"
                        PdfProSuiteEngine.resizeOrOrientPages(context, uri1!!, PageSize.A4, isLand, margin, "${name1}_custom").getOrThrow().let { finishSuccess(it, "application/pdf") }
                    }
                    "letterhead" -> PdfProSuiteEngine.applyLetterhead(context, uri1!!, uri2!!, "${name1}_lh").getOrThrow().let { finishSuccess(it, "application/pdf") }
                    "split_bm" -> PdfProSuiteEngine.splitByBookmarks(context, uri1!!, name1).getOrThrow().let { finishMultiSuccess(it, "application/pdf") }
                    "split_sz" -> {
                        val mb = param.trim().toDoubleOrNull()?.coerceAtLeast(0.2) ?: 2.0
                        PdfProSuiteEngine.splitByMaxSizeBytes(context, uri1!!, (mb * 1024 * 1024).toLong(), name1).getOrThrow().let { finishMultiSuccess(it, "application/pdf") }
                    }

                    // --- Category 5 ---
                    "hyb_w" -> {
                        val w = PdfProSuiteEngine.pdfToDocx(context, uri1!!, name1).getOrThrow()
                        ConverterHeavyEngine.wordToPdf(context, Uri.fromFile(w), w.name, isRtl).getOrThrow().let { finishSuccess(it, "application/pdf") }
                    }
                    "hyb_e" -> {
                        val x = PdfProSuiteEngine.pdfToXlsx(context, uri1!!, name1).getOrThrow()
                        ConverterHeavyEngine.excelToPdf(context, Uri.fromFile(x), x.name, isRtl).getOrThrow().let { finishSuccess(it, "application/pdf") }
                    }
                    "hyb_i" -> {
                        val imgs = PdfProSuiteEngine.pdfToImagesFormat(context, uri1!!, "jpg", name1).getOrThrow()
                        PdfProSuiteEngine.imagesOrScanToPdf(context, imgs.map { Uri.fromFile(it) }, "${name1}_flat").getOrThrow().let { finishSuccess(it, "application/pdf") }
                    }
                    "hyb_h" -> {
                        val h = PdfProSuiteEngine.pdfToHtml(context, uri1!!, name1, isRtl).getOrThrow()
                        ConverterHeavyEngine.htmlToPdf(context, h.readText(), "${name1}_htp").getOrThrow().let { finishSuccess(it, "application/pdf") }
                    }
                    "camera_scan", "scan_pdf" -> PdfProSuiteEngine.imagesOrScanToPdf(context, multi, "Scanned_PDF", true).getOrThrow().let { finishSuccess(it, "application/pdf") }
                    "multi_mix" -> {
                        val pairs = multi.map { it to getFileName(it) }
                        PdfProSuiteEngine.multiFormatMergeToPdf(context, pairs, "Mixed_Merged").getOrThrow().let { finishSuccess(it, "application/pdf") }
                    }

                    // --- Category 6 ---
                    "ocr_pdf" -> PdfProSuiteEngine.runOcrToSearchablePdf(context, uri1!!, true, "eng", "${name1}_ocr").getOrThrow().let { finishSuccess(it, "application/pdf") }
                    "ocr_img" -> PdfProSuiteEngine.runOcrToSearchablePdf(context, uri1!!, false, "eng", "${name1}_ocr").getOrThrow().let { finishSuccess(it, "application/pdf") }
                    "ocr_docx" -> {
                        val searchable = PdfProSuiteEngine.runOcrToSearchablePdf(context, uri1!!, true, "eng", "${name1}_ocr").getOrThrow()
                        PdfProSuiteEngine.pdfToDocx(context, Uri.fromFile(searchable), "${name1}_ocr").getOrThrow().let {
                            finishSuccess(it, "application/vnd.openxmlformats-officedocument.wordprocessingml.document")
                        }
                    }
                    "ocr_xlsx" -> {
                        val searchable = PdfProSuiteEngine.runOcrToSearchablePdf(context, uri1!!, true, "eng", "${name1}_ocr").getOrThrow()
                        PdfProSuiteEngine.pdfToXlsx(context, Uri.fromFile(searchable), "${name1}_ocr").getOrThrow().let {
                            finishSuccess(it, "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet")
                        }
                    }
                    "ocr_txt" -> {
                        val searchable = PdfProSuiteEngine.runOcrToSearchablePdf(context, uri1!!, true, "eng", "${name1}_ocr").getOrThrow()
                        PdfProSuiteEngine.pdfToTxt(context, Uri.fromFile(searchable), "${name1}_ocr").getOrThrow().let {
                            finishSuccess(it, "text/plain")
                        }
                    }
                    "ocr_c" -> AliCloudApiClient.uploadAndConvert(context, "/pdf/ocr", uri1!!, name1, "pdf", mapOf("lang" to "fas+eng")).getOrThrow().let { finishSuccess(it, "application/pdf") }

                    // --- Category 7 ---
                    "watch_local" -> {
                        val out = PdfProSuiteEngine.processWatchFolderOnce(context).getOrThrow()
                        statusMessage = if (isRtl) "پوشه نظارتی: ${out.size} فایل تبدیل شد" else "Watch folder: ${out.size} converted"
                    }
                    "url2p_c" -> AliCloudApiClient.postFormAndDownload(
                        context = context,
                        endpointPath = "/convert/url-to-pdf",
                        fields = mapOf("url" to url),
                        outputBaseName = "WebPage",
                        outputExt = "pdf"
                    ).getOrThrow().let { finishSuccess(it, "application/pdf") }
                }
            }.onFailure { finishError(it) }
            busy = false
        }
    }

    val cameraLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.TakePicture()
    ) { success ->
        val uri = pendingCameraUri
        val act = pendingAction
        if (success && uri != null && act != null) {
            executeAction(act, null, "CameraScan", multi = listOf(uri))
        }
    }

    val secondFileLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        val act = pendingAction ?: return@rememberLauncherForActivityResult
        if (uri != null) {
            pendingSecondUri = uri
            pendingSecondName = getFileName(uri)
            if (act.needsTextParam != null) {
                paramInput = ""
                showParamDialog = true
            } else {
                executeAction(act, pendingFirstUri, pendingFirstName, uri, pendingSecondName)
            }
        }
    }

    val singleFileLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        val act = pendingAction ?: return@rememberLauncherForActivityResult
        if (uri != null) {
            runCatching {
                context.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            pendingFirstUri = uri
            pendingFirstName = getFileName(uri)
            when {
                act.needsSecondFile -> {
                    Toast.makeText(
                        context,
                        if (isRtl) "فایل دوم را انتخاب کنید" else "Select the second file",
                        Toast.LENGTH_SHORT
                    ).show()
                    secondFileLauncher.launch(arrayOf("*/*"))
                }
                act.needsTextParam != null -> {
                    paramInput = ""
                    showParamDialog = true
                }
                else -> executeAction(act, uri, pendingFirstName)
            }
        }
    }

    val multiFileLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments()
    ) { uris ->
        val act = pendingAction ?: return@rememberLauncherForActivityResult
        if (uris.isNotEmpty()) {
            executeAction(act, null, "", multi = uris)
        }
    }

    fun triggerAction(action: ConvAction) {
        pendingAction = action
        when {
            action.id == "watch_local" -> executeAction(action, null, "")
            action.id == "camera_scan" -> {
                val photoFile = File(context.cacheDir, "cam_scan_${System.currentTimeMillis()}.jpg")
                val photoUri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", photoFile)
                pendingCameraUri = photoUri
                cameraLauncher.launch(photoUri)
            }
            action.needsUrl -> {
                urlInput = "https://"
                showUrlDialog = true
            }
            action.multiFile -> multiFileLauncher.launch(arrayOf("*/*"))
            else -> singleFileLauncher.launch(arrayOf("*/*"))
        }
    }

    val actionsInCategory = remember(selectedCategory) {
        AllConvActions.filter { it.category == selectedCategory }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(palette.bg)
    ) {
        // Header + Cloud Settings button
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(palette.surface)
                .border(1.dp, palette.border)
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = if (isRtl) "مرکز کامل تبدیل PDF" else "Pro PDF Converter",
                    color = palette.text,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = if (isRtl) "آفلاین واقعی + اتصال سرور ابری Render" else "Real Offline + Render Cloud",
                    color = palette.textMuted,
                    fontSize = 11.sp
                )
            }
            Surface(
                onClick = { showCloudDialog = true },
                shape = RoundedCornerShape(8.dp),
                color = CloudAccent.copy(alpha = if (palette.isDark) 0.25f else 0.12f),
                modifier = Modifier.border(1.dp, CloudAccent, RoundedCornerShape(8.dp))
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Icon(Icons.Default.Settings, contentDescription = "Cloud", tint = CloudAccent, modifier = Modifier.size(15.dp))
                    Text(
                        text = if (isRtl) "تنظیم Render" else "Render",
                        color = CloudAccent,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }

        if (busy) {
            LinearProgressIndicator(modifier = Modifier.fillMaxWidth(), color = ConvAccent)
        }

        if (statusMessage.isNotBlank()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(palette.card)
                    .border(1.dp, palette.border)
                    .padding(horizontal = 12.dp, vertical = 6.dp)
            ) {
                Text(
                    text = statusMessage,
                    color = palette.text,
                    fontSize = 11.5.sp,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        // Category Tabs
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(palette.surface)
                .border(1.dp, palette.border)
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 8.dp, vertical = 7.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            ConvCategory.entries.forEach { cat ->
                val sel = cat == selectedCategory
                Surface(
                    onClick = { selectedCategory = cat },
                    shape = RoundedCornerShape(8.dp),
                    color = if (sel) ConvAccent.copy(alpha = if (palette.isDark) 0.30f else 0.15f) else palette.card,
                    modifier = Modifier.border(1.dp, if (sel) ConvAccent else palette.border, RoundedCornerShape(8.dp))
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Icon(
                            imageVector = cat.icon,
                            contentDescription = null,
                            tint = if (sel) ConvAccent else palette.textMuted,
                            modifier = Modifier.size(15.dp)
                        )
                        Text(
                            text = if (isRtl) cat.titleFa else cat.titleEn,
                            color = if (sel) ConvAccent else palette.textMuted,
                            fontSize = 11.sp,
                            fontWeight = if (sel) FontWeight.Bold else FontWeight.Medium,
                            maxLines = 1
                        )
                    }
                }
            }
        }

        // Actions List
        LazyColumn(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(7.dp)
        ) {
            items(actionsInCategory, key = { it.id }) { act ->
                val badgeColor = if (act.isCloud) CloudAccent else ConvAccent
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(palette.card)
                        .border(1.dp, palette.border, RoundedCornerShape(10.dp))
                        .clickable(enabled = !busy) { triggerAction(act) }
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(badgeColor.copy(alpha = if (palette.isDark) 0.25f else 0.12f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = if (act.isCloud) Icons.Default.CloudUpload else Icons.Default.Bolt,
                            contentDescription = null,
                            tint = badgeColor,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (isRtl) act.titleFa else act.titleEn,
                            color = palette.text,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = if (isRtl) act.descFa else act.descEn,
                            color = palette.textMuted,
                            fontSize = 11.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Surface(
                        shape = RoundedCornerShape(5.dp),
                        color = badgeColor.copy(alpha = if (palette.isDark) 0.22f else 0.10f)
                    ) {
                        Text(
                            text = if (act.isCloud) {
                                if (isRtl) "ابری" else "Cloud"
                            } else {
                                if (isRtl) "آفلاین" else "Offline"
                            },
                            color = badgeColor,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                        )
                    }
                }
            }
        }
    }

    // Param Input Dialog
    if (showParamDialog && pendingAction != null) {
        val act = pendingAction!!
        AlertDialog(
            onDismissRequest = { showParamDialog = false },
            containerColor = palette.card,
            title = {
                Text(
                    text = if (isRtl) act.titleFa else act.titleEn,
                    color = palette.text,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                OutlinedTextField(
                    value = paramInput,
                    onValueChange = { paramInput = it },
                    label = { Text(act.needsTextParam ?: "Value") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showParamDialog = false
                        executeAction(act, pendingFirstUri, pendingFirstName, pendingSecondUri, pendingSecondName, param = paramInput)
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = ConvAccent, contentColor = Color.White)
                ) { Text(if (isRtl) "اجرا" else "Run") }
            },
            dismissButton = {
                TextButton(onClick = { showParamDialog = false }) {
                    Text(if (isRtl) "لغو" else "Cancel", color = palette.textMuted)
                }
            }
        )
    }

    // URL Input Dialog
    if (showUrlDialog && pendingAction != null) {
        val act = pendingAction!!
        AlertDialog(
            onDismissRequest = { showUrlDialog = false },
            containerColor = palette.card,
            title = {
                Text(
                    text = if (isRtl) "تبدیل لینک وب به PDF" else "Web URL to PDF",
                    color = palette.text,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                OutlinedTextField(
                    value = urlInput,
                    onValueChange = { urlInput = it },
                    label = { Text("https://example.com") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showUrlDialog = false
                        executeAction(act, null, "WebPage", url = urlInput.trim())
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = ConvAccent, contentColor = Color.White)
                ) { Text(if (isRtl) "تبدیل" else "Convert") }
            },
            dismissButton = {
                TextButton(onClick = { showUrlDialog = false }) {
                    Text(if (isRtl) "لغو" else "Cancel", color = palette.textMuted)
                }
            }
        )
    }

    // Cloud Render Settings Dialog
    if (showCloudDialog) {
        var urlDraft by remember { mutableStateOf(AliCloudApiClient.baseUrl) }
        var keyDraft by remember { mutableStateOf(AliCloudApiClient.apiKey) }
        AlertDialog(
            onDismissRequest = { showCloudDialog = false },
            containerColor = palette.card,
            title = {
                Text(
                    text = if (isRtl) "تنظیمات سرور ابری Render" else "Render Cloud Settings",
                    color = palette.text,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = urlDraft,
                        onValueChange = { urlDraft = it },
                        label = { Text("Render Base URL") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = keyDraft,
                        onValueChange = { keyDraft = it },
                        label = { Text("API Key (اختیاری)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        AliCloudApiClient.baseUrl = urlDraft.trim()
                        AliCloudApiClient.apiKey = keyDraft.trim()
                        showCloudDialog = false
                        Toast.makeText(
                            context,
                            if (isRtl) "تنظیمات سرور ذخیره شد" else "Server settings saved",
                            Toast.LENGTH_SHORT
                        ).show()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = CloudAccent, contentColor = Color.White)
                ) { Text(if (isRtl) "ذخیره" else "Save") }
            },
            dismissButton = {
                TextButton(onClick = { showCloudDialog = false }) {
                    Text(if (isRtl) "بستن" else "Close", color = palette.textMuted)
                }
            }
        )
    }
}
