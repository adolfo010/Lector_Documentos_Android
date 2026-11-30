# Lector Documentos para Android

Aplicación Android nativa desarrollada con Kotlin y Jetpack Compose.

## Objetivo
Crear un lector con interfaz moderna para documentos PDF, Word, Excel y PowerPoint, con integración en el menú **Abrir con** de Android.

## Formatos previstos
- PDF
- DOC / DOCX
- XLS / XLSX
- PPT / PPTX

## Compilación
GitHub Actions compila automáticamente el APK de depuración al hacer push a `main`, o manualmente desde **Actions → Android APK → Run workflow**.

El archivo se descarga desde los artefactos de la ejecución.

## Estado
Estructura inicial del proyecto. La interfaz y la recepción de archivos están iniciadas; los motores de visualización de PDF y Office se incorporarán en las siguientes etapas.
