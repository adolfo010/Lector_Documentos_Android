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
    val xmlFiles = mutableListOf<Pair<String, ByteArray>>()
    ZipInputStream(input).use { zip ->
        var entry = zip.nextEntry
        while (entry != null) {
            val p = entry.name
            val wanted = p == "word/document.xml" || p == "xl/sharedStrings.xml" ||
                p.startsWith("xl/worksheets/sheet") || p.startsWith("ppt/slides/slide")
            if (!entry.isDirectory && p.endsWith(".xml") && wanted) xmlFiles.add(p to zip.readBytes())
            zip.closeEntry()
            entry = zip.nextEntry
        }
    }
    val result = mutableListOf<String>()
    val shared = mutableListOf<String>()
    for ((path, data) in xmlFiles.sortedBy { it.first }) {
        val parser = Xml.newPullParser()
        parser.setInput(ByteArrayInputStream(data), "UTF-8")
        var event = parser.eventType
        val row = StringBuilder()
        var inCell = false
        var cellType = ""
        var cellValue = ""
        val isShared = path == "xl/sharedStrings.xml"
        while (event != XmlPullParser.END_DOCUMENT) {
            if (event == XmlPullParser.START_TAG) {
                if (parser.name == "row") row.clear()
                if (parser.name == "c") {
                    inCell = true
                    cellType = parser.getAttributeValue(null, "t") ?: ""
                    cellValue = ""
                }
            } else if (event == XmlPullParser.TEXT) {
                val value = parser.text.trim()
                if (value.isNotEmpty()) {
                    when {
                        isShared -> shared.add(value)
                        path.startsWith("xl/worksheets/") && inCell -> cellValue = value
                        else -> result.add(value)
                    }
                }
            } else if (event == XmlPullParser.END_TAG) {
                if (parser.name == "c") {
                    val value = if (cellType == "s") shared.getOrNull(cellValue.toIntOrNull() ?: -1) ?: cellValue else cellValue
                    if (value.isNotBlank()) { if (row.isNotEmpty()) row.append("   |   "); row.append(value) }
                    inCell = false
                }
                if (parser.name == "row" && row.isNotEmpty()) result.add(row.toString())
            }
            event = parser.next()
        }
        if (path.startsWith("ppt/slides/")) result.add(0, "— " + path.substringAfterLast('/').removeSuffix(".xml").replace("slide", "Diapositiva ") + " —")
    }
    return result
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
