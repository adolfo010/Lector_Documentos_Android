# Lector Documentos para Android

Lector móvil nativo para archivos PDF y documentos Office Open XML, desarrollado con Kotlin y Jetpack Compose.

## Funcionalidades
- Abrir archivos desde el selector de Android.
- Recibir archivos mediante la acción **Abrir con / Compartir** compatible de otras aplicaciones.
- PDF: visor por página con navegación anterior/siguiente.
- DOCX: extracción y lectura de texto.
- XLSX: extracción básica de valores de celdas.
- PPTX: extracción de texto de diapositivas.

## Limitaciones conocidas
- DOC, XLS y PPT antiguos no se interpretan; se recomienda convertirlos a DOCX, XLSX o PPTX.
- Los formatos Office Open XML se muestran como texto extraído, no como renderizado fiel de página: no se conservan plenamente imágenes, estilos, fórmulas, diagramas, gráficos ni diseño original.
- El visor PDF actualmente ofrece navegación de páginas sin zoom avanzado ni herramientas de anotación.

## APK
El flujo de GitHub Actions **Android APK** compila el APK de depuración en las ramas `main` y `release/lector-funcional`, y lo publica como artefacto descargable `Lector-Documentos-APK`.

Desde GitHub: pestaña **Actions** → ejecución exitosa **Android APK** → sección **Artifacts** → descargar el ZIP del APK.

## Requisitos
Android 8.0 (API 26) o superior.
