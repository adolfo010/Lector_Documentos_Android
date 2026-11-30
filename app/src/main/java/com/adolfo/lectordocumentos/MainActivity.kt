package com.adolfo.lectordocumentos

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material.icons.rounded.TableChart
import androidx.compose.material.icons.rounded.Slideshow
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

class MainActivity : ComponentActivity() {
    private var incomingUri by mutableStateOf<Uri?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        incomingUri = intent?.data
        setContent { LectorApp(incomingUri, ::openIncoming) }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        incomingUri = intent.data
    }

    private fun openIncoming(uri: Uri?) {
        incomingUri = uri
    }
}

@Composable
private fun LectorApp(incomingUri: Uri?, onIncomingHandled: (Uri?) -> Unit) {
    val context = androidx.compose.ui.platform.LocalContext.current
    var selectedUri by remember { mutableStateOf<Uri?>(incomingUri) }
    var selectedName by remember { mutableStateOf("Todavía no abriste documentos") }
    var message by remember { mutableStateOf("Tus documentos, en un solo lugar.") }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            context.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
            selectedUri = uri
            selectedName = uri.lastPathSegment?.substringAfterLast('/') ?: "Documento seleccionado"
            message = "Documento recibido. Preparando visor."
        }
    }

    LaunchedEffect(incomingUri) {
        if (incomingUri != null) {
            selectedUri = incomingUri
            selectedName = incomingUri.lastPathSegment?.substringAfterLast('/') ?: "Documento recibido"
            message = "Archivo abierto desde otra aplicación."
            onIncomingHandled(null)
        }
    }

    MaterialTheme(
        colorScheme = lightColorScheme(
            primary = Color(0xFF3157D5),
            secondary = Color(0xFF17A6A0),
            background = Color(0xFFF5F7FC),
            surface = Color.White
        )
    ) {
        Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(22.dp),
                verticalArrangement = Arrangement.spacedBy(18.dp)
            ) {
                item {
                    Text("LECTOR", color = Color(0xFF3157D5), fontSize = 13.sp, fontWeight = FontWeight.Bold, letterSpacing = 3.sp)
                    Text("Documentos", fontSize = 32.sp, fontWeight = FontWeight.ExtraBold, color = Color(0xFF17233F))
                    Text("PDF, Word, Excel y PowerPoint", color = Color(0xFF65718A), fontSize = 14.sp)
                }
                item {
                    Box(
                        Modifier.fillMaxWidth().background(
                            Brush.linearGradient(listOf(Color(0xFF3157D5), Color(0xFF18358F))),
                            RoundedCornerShape(26.dp)
                        ).padding(22.dp)
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            Text("Todo lo que necesitás leer", color = Color.White, fontSize = 21.sp, fontWeight = FontWeight.Bold)
                            Text("Abrí archivos del teléfono o compartidos desde WhatsApp.", color = Color(0xFFE0E7FF), fontSize = 14.sp)
                            Button(
                                onClick = { picker.launch(arrayOf("application/pdf", "application/msword", "application/vnd.openxmlformats-officedocument.wordprocessingml.document", "application/vnd.ms-excel", "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet", "application/vnd.ms-powerpoint", "application/vnd.openxmlformats-officedocument.presentationml.presentation", "application/octet-stream")) },
                                colors = ButtonDefaults.buttonColors(containerColor = Color.White, contentColor = Color(0xFF2447B8))
                            ) {
                                Icon(Icons.Rounded.FolderOpen, contentDescription = null)
                                Spacer(Modifier.width(8.dp))
                                Text("Abrir documento", fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
                item { Text("FORMATOS COMPATIBLES", fontWeight = FontWeight.Bold, color = Color(0xFF65718A), fontSize = 12.sp, letterSpacing = 1.4.sp) }
                item { FormatTile("PDF", "Documentos PDF", Icons.Rounded.PictureAsPdf, Color(0xFFE84C4C)) }
                item { FormatTile("WORD", "DOC y DOCX", Icons.Rounded.Description, Color(0xFF3478D4)) }
                item { FormatTile("EXCEL", "XLS y XLSX", Icons.Rounded.TableChart, Color(0xFF239B69)) }
                item { FormatTile("POWERPOINT", "PPT y PPTX", Icons.Rounded.Slideshow, Color(0xFFE78336)) }
                item {
                    Card(colors = CardDefaults.cardColors(containerColor = Color.White), shape = RoundedCornerShape(20.dp)) {
                        Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text("Documento seleccionado", fontWeight = FontWeight.Bold, color = Color(0xFF263452))
                            Text(selectedName, color = Color(0xFF65718A))
                            Text(message, color = Color(0xFF3157D5), fontSize = 13.sp)
                            if (selectedUri != null) {
                                Text("URI: $selectedUri", color = Color(0xFF8993A7), fontSize = 10.sp)
                            }
                        }
                    }
                }
                item {
                    Text("Lector Documentos · Versión 1.0", color = Color(0xFF9AA3B5), fontSize = 11.sp, modifier = Modifier.fillMaxWidth(), textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                }
            }
        }
    }
}

@Composable
private fun FormatTile(title: String, subtitle: String, icon: androidx.compose.ui.graphics.vector.ImageVector, tint: Color) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = Color.White),
        shape = RoundedCornerShape(18.dp)
    ) {
        Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(48.dp).background(tint.copy(alpha = 0.12f), RoundedCornerShape(14.dp)), contentAlignment = Alignment.Center) {
                Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(25.dp))
            }
            Spacer(Modifier.width(14.dp))
            Column {
                Text(title, fontWeight = FontWeight.Bold, color = Color(0xFF263452))
                Text(subtitle, color = Color(0xFF7B879D), fontSize = 13.sp)
            }
        }
    }
}
