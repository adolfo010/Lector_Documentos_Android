package com.adolfo.lectordocumentos

// Android y Compose
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Color as NativeColor
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.Bundle
import android.provider.OpenableColumns
import android.util.Xml
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.xmlpull.v1.XmlPullParser
import java.io.ByteArrayInputStream
import java.util.zip.ZipInputStream

// Actividad: apertura desde WhatsApp y otras aplicaciones
class MainActivity : ComponentActivity() {
    private var incoming by mutableStateOf<Uri?>(null)
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        incoming = intent?.data ?: intent?.clipData?.getItemAt(0)?.uri ?: intent?.getParcelableExtra<Uri>(Intent.EXTRA_STREAM)
        setContent { ReaderScreen(incoming) { incoming = null } }
    }
    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        incoming = intent.data ?: intent.clipData?.getItemAt(0)?.uri ?: intent.getParcelableExtra<Uri>(Intent.EXTRA_STREAM)
    }
}

// Pantalla principal, selector y visor
@Composable
private fun ReaderScreen(incoming: Uri?, clearIncoming: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var uri by remember { mutableStateOf<Uri?>(null) }
    var name by remember { mutableStateOf("") }
    var lines by remember { mutableStateOf<List<String>>(emptyList()) }
    var error by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var renderer by remember { mutableStateOf<PdfRenderer?>(null) }
    var descriptor by remember { mutableStateOf<android.os.ParcelFileDescriptor?>(null) }
    var pageIndex by remember { mutableIntStateOf(0) }
    var pageCount by remember { mutableIntStateOf(0) }
    var bitmap by remember { mutableStateOf<Bitmap?>(null) }

    fun closePdf() {
        try { renderer?.close() } catch (_: Exception) {}
        try { descriptor?.close() } catch (_: Exception) {}
        renderer = null; descriptor = null; bitmap = null; pageIndex = 0; pageCount = 0
    }

    suspend fun openFile(file: Uri) {
        busy = true; error = ""; closePdf()
        uri = file; name = displayName(context, file); lines = emptyList()
        val ext = name.substringAfterLast('.', "").lowercase()
        try {
            when (ext) {
                "pdf" -> {
                    val pair = withContext(Dispatchers.IO) {
                        val fd = context.contentResolver.openFileDescriptor(file, "r") ?: throw IllegalStateException("No se pudo abrir el PDF")
                        try { fd to PdfRenderer(fd) } catch (e: Exception) { fd.close(); throw e }
                    }
                    descriptor = pair.first; renderer = pair.second; pageCount = pair.second.pageCount
                }
                "docx", "xlsx", "pptx" -> {
                    lines = withContext(Dispatchers.IO) { extractOffice(context.contentResolver.openInputStream(file), ext) }
                    if (lines.isEmpty()) error = "El archivo no contiene texto que se pueda mostrar."
                }
                "doc", "xls", "ppt" -> error = "Formato antiguo de Office. Convertí este archivo a " + when(ext) { "doc" -> "DOCX"; "xls" -> "XLSX"; else -> "PPTX" } + " para abrirlo aquí."
                else -> error = "Formato no compatible. Se admiten PDF, DOCX, XLSX y PPTX."
            }
        } catch (e: Exception) { error = "No se pudo leer el archivo: " + (e.localizedMessage ?: "formato inválido") }
        busy = false
    }

    // Renderizado de una página PDF por vez para evitar consumir demasiada memoria
    LaunchedEffect(renderer, pageIndex) {
        val pdf = renderer ?: return@LaunchedEffect
        bitmap = withContext(Dispatchers.IO) {
            val page = pdf.openPage(pageIndex)
            try {
                val w = 1200
                val h = (w.toFloat() * page.height / page.width).toInt().coerceAtLeast(1)
                Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).also {
                    it.eraseColor(NativeColor.WHITE)
                    page.render(it, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                }
            } finally { page.close() }
        }
    }

    LaunchedEffect(incoming) { incoming?.let { openFile(it); clearIncoming() } }
    DisposableEffect(Unit) { onDispose { closePdf() } }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { selected ->
        if (selected != null) {
            try { context.contentResolver.takePersistableUriPermission(selected, Intent.FLAG_GRANT_READ_URI_PERMISSION) } catch (_: Exception) {}
            scope.launch { openFile(selected) }
        }
    }

    MaterialTheme(colorScheme = lightColorScheme(primary = Color(0xFF3157D5), background = Color(0xFFF4F6FC), surface = Color.White)) {
        Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
            if (uri == null) {
                LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(22.dp), verticalArrangement = Arrangement.spacedBy(17.dp)) {
                    item {
                        Text("LECTOR", color = Color(0xFF3157D5), fontWeight = FontWeight.Bold, letterSpacing = 3.sp)
                        Text("Documentos", fontSize = 32.sp, fontWeight = FontWeight.ExtraBold, color = Color(0xFF17233F))
                        Text("Tus archivos, en un solo lugar.", color = Color(0xFF65718A))
                    }
                    item {
                        Column(Modifier.fillMaxWidth().background(Brush.linearGradient(listOf(Color(0xFF3157D5), Color(0xFF18358F))), RoundedCornerShape(24.dp)).padding(22.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            Text("Leé tus documentos", color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.Bold)
                            Text("Abrí archivos del teléfono o recibidos por WhatsApp.", color = Color(0xFFE0E7FF))
                            Button(onClick = { picker.launch(arrayOf("application/pdf", "application/vnd.openxmlformats-officedocument.wordprocessingml.document", "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet", "application/vnd.openxmlformats-officedocument.presentationml.presentation", "application/msword", "application/vnd.ms-excel", "application/vnd.ms-powerpoint")) }, colors = ButtonDefaults.buttonColors(containerColor = Color.White, contentColor = Color(0xFF2447B8))) {
                                Icon(Icons.Rounded.FolderOpen, null); Spacer(Modifier.width(8.dp)); Text("Abrir documento")
                            }
                        }
                    }
                    item { FormatRow("PDF", "Visor con navegación por páginas", Icons.Rounded.PictureAsPdf, Color(0xFFE84C4C)) }
                    item { FormatRow("WORD", "DOCX · lectura de texto", Icons.Rounded.Description, Color(0xFF3478D4)) }
                    item { FormatRow("EXCEL", "XLSX · lectura de celdas", Icons.Rounded.TableChart, Color(0xFF239B69)) }
                    item { FormatRow("POWERPOINT", "PPTX · texto de diapositivas", Icons.Rounded.Slideshow, Color(0xFFE78336)) }
                    item { Text("Los formatos antiguos DOC, XLS y PPT deben convertirse a DOCX, XLSX y PPTX.", color = Color(0xFF78849A), fontSize = 12.sp) }
                }
            } else {
                Column(Modifier.fillMaxSize()) {
                    Row(Modifier.fillMaxWidth().background(Color.White).padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        IconButton(onClick = { closePdf(); uri = null; lines = emptyList(); error = "" }) { Icon(Icons.Rounded.ArrowBack, "Volver") }
                        Text(name, modifier = Modifier.weight(1f), maxLines = 1, fontWeight = FontWeight.SemiBold)
                    }
                    when {
                        busy -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
                        error.isNotBlank() -> Box(Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) { Text(error, color = Color(0xFFB3261E), textAlign = TextAlign.Center) }
                        renderer != null -> {
                            Row(Modifier.fillMaxWidth().background(Color.White), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                                IconButton(onClick = { if (pageIndex > 0) pageIndex-- }, enabled = pageIndex > 0) { Icon(Icons.Rounded.ChevronLeft, "Anterior") }
                                Text("Página " + (pageIndex + 1) + " de " + pageCount)
                                IconButton(onClick = { if (pageIndex < pageCount - 1) pageIndex++ }, enabled = pageIndex < pageCount - 1) { Icon(Icons.Rounded.ChevronRight, "Siguiente") }
                            }
                            Box(Modifier.fillMaxSize().padding(8.dp), contentAlignment = Alignment.TopCenter) {
                                bitmap?.let { Image(it.asImageBitmap(), null, Modifier.fillMaxWidth(), contentScale = ContentScale.Fit) } ?: CircularProgressIndicator()
                            }
                        }
                        else -> LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) {
                            items(lines) { line -> Text(line, Modifier.fillMaxWidth().background(Color.White, RoundedCornerShape(9.dp)).padding(12.dp), color = Color(0xFF263452), fontSize = 15.sp) }
                        }
                    }
                }
            }
        }
    }
}

// Obtiene el nombre real del archivo desde Android
private fun displayName(context: android.content.Context, uri: Uri): String {
    return try {
        val cursor = context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
        cursor?.use { if (it.moveToFirst()) it.getString(0) else null } ?: (uri.lastPathSegment ?: "Documento")
    } catch (_: Exception) { uri.lastPathSegment ?: "Documento" }
}

// Lee texto de DOCX, XLSX y PPTX (paquetes Office Open XML)
private fun extractOffice(input: java.io.InputStream?, ext: String): List<String> {
    if (input == null) throw IllegalStateException("No se pudo acceder al archivo")
    val entries = mutableMapOf<String, ByteArray>()
    ZipInputStream(input).use { zip ->
        var entry = zip.nextEntry
        while (entry != null) {
            val path = entry.name
            if (!entry.isDirectory && path.endsWith(".xml") &&
                (path == "word/document.xml" || path == "xl/sharedStrings.xml" ||
                 path.startsWith("xl/worksheets/sheet") || path.startsWith("ppt/slides/slide"))) {
                entries[path] = zip.readBytes()
            }
            zip.closeEntry()
            entry = zip.nextEntry
        }
    }
    fun texts(data: ByteArray, tag: String = "t"): List<String> {
        val parser = Xml.newPullParser()
        parser.setInput(ByteArrayInputStream(data), "UTF-8")
        val out = mutableListOf<String>()
        var inTag = false
        var builder = StringBuilder()
        var event = parser.eventType
        while (event != XmlPullParser.END_DOCUMENT) {
            if (event == XmlPullParser.START_TAG && parser.name == tag) { inTag = true; builder.clear() }
            else if (event == XmlPullParser.TEXT && inTag) builder.append(parser.text)
            else if (event == XmlPullParser.END_TAG && parser.name == tag && inTag) {
                val value = builder.toString().trim()
                if (value.isNotEmpty()) out.add(value)
                inTag = false
            }
            event = parser.next()
        }
        return out
    }
    fun numericSlide(path: String) = path.substringAfterLast("slide").substringBefore(".xml").toIntOrNull() ?: 0
    when (ext) {
        "docx" -> {
            val data = entries["word/document.xml"] ?: return emptyList()
            val parser = Xml.newPullParser(); parser.setInput(ByteArrayInputStream(data), "UTF-8")
            val out = mutableListOf<String>(); val para = StringBuilder()
            var inText = false; var event = parser.eventType
            while (event != XmlPullParser.END_DOCUMENT) {
                if (event == XmlPullParser.START_TAG && parser.name == "p") para.clear()
                if (event == XmlPullParser.START_TAG && parser.name == "t") inText = true
                else if (event == XmlPullParser.TEXT && inText) para.append(parser.text)
                else if (event == XmlPullParser.END_TAG && parser.name == "t") inText = false
                else if (event == XmlPullParser.END_TAG && parser.name == "p") {
                    val s = para.toString().trim(); if (s.isNotEmpty()) out.add(s)
                }
                event = parser.next()
            }
            return out
        }
        "xlsx" -> {
            val sharedData = entries["xl/sharedStrings.xml"]
            val shared = sharedData?.let { texts(it, "si") } ?: emptyList()
            val out = mutableListOf<String>()
            val sheets = entries.keys.filter { it.startsWith("xl/worksheets/sheet") }
                .sortedBy { it.substringAfter("sheet").substringBefore(".xml").toIntOrNull() ?: 0 }
            for ((sheetIndex, sheet) in sheets.withIndex()) {
                out.add("— Hoja ${sheetIndex + 1} —")
                val data = entries[sheet] ?: continue
                val parser = Xml.newPullParser(); parser.setInput(ByteArrayInputStream(data), "UTF-8")
                var event = parser.eventType
                var cellType = ""; var cellValue = ""; var cellColumn = 0; var inValue = false
                var rowNumber = 0; val row = mutableMapOf<Int, String>(); var rowActive = false
                fun columnIndex(ref: String): Int {
                    var result = 0
                    for (ch in ref.takeWhile { it.isLetter() }.uppercase()) {
                        result = result * 26 + (ch.code - 'A'.code + 1)
                    }
                    return (result - 1).coerceAtLeast(0)
                }
                while (event != XmlPullParser.END_DOCUMENT) {
                    if (event == XmlPullParser.START_TAG && parser.name == "row") {
                        row.clear(); rowActive = true
                        rowNumber = parser.getAttributeValue(null, "r")?.toIntOrNull() ?: (rowNumber + 1)
                    } else if (event == XmlPullParser.START_TAG && parser.name == "c") {
                        cellType = parser.getAttributeValue(null, "t") ?: ""
                        val ref = parser.getAttributeValue(null, "r") ?: ""
                        cellColumn = columnIndex(ref); cellValue = ""
                    } else if (event == XmlPullParser.START_TAG && (parser.name == "v" || parser.name == "t")) inValue = true
                    else if (event == XmlPullParser.TEXT && inValue) cellValue += parser.text
                    else if (event == XmlPullParser.END_TAG && (parser.name == "v" || parser.name == "t")) inValue = false
                    else if (event == XmlPullParser.END_TAG && parser.name == "c") {
                        val value = if (cellType == "s") shared.getOrNull(cellValue.toIntOrNull() ?: -1) ?: ""
                            else cellValue.trim()
                        row[cellColumn] = value
                    } else if (event == XmlPullParser.END_TAG && parser.name == "row" && rowActive) {
                        if (row.values.any { it.isNotBlank() }) {
                            val maxCol = row.keys.maxOrNull() ?: 0
                            out.add(rowNumber.toString() + "  |  " + (0..maxCol).joinToString("  |  ") { row[it] ?: "" })
                        }
                        rowActive = false
                    }
                    event = parser.next()
                }
            }
            return out
        }
        "pptx" -> {
            val slides = entries.keys.filter { it.startsWith("ppt/slides/slide") }.sortedBy { numericSlide(it) }
            val out = mutableListOf<String>()
            for (slide in slides) {
                out.add("— Diapositiva ${numericSlide(slide)} —")
                entries[slide]?.let { out.addAll(texts(it).filter { s -> s.isNotBlank() }) }
            }
            return out
        }
    }
    return emptyList()
}

// Tarjeta de formato de archivo
@Composable
private fun FormatRow(title: String, subtitle: String, icon: androidx.compose.ui.graphics.vector.ImageVector, tint: Color) {
    Card(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = Color.White), shape = RoundedCornerShape(18.dp)) {
        Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(48.dp).background(tint.copy(alpha = .12f), RoundedCornerShape(14.dp)), contentAlignment = Alignment.Center) { Icon(icon, null, tint = tint) }
            Spacer(Modifier.width(14.dp))
            Column { Text(title, fontWeight = FontWeight.Bold, color = Color(0xFF263452)); Text(subtitle, color = Color(0xFF7B879D), fontSize = 13.sp) }
        }
    }
}
