# Walrus

Aplicación nativa de Android para descargar video y audio de forma local usando **yt-dlp** y **FFmpeg**, construida con **Kotlin** y **Jetpack Compose (Material 3)**.

## Características

- **Formatos de descarga:**
  - **Video MP4** (mejor calidad de video y audio combinados)
  - **Audio M4A** (AAC)
  - **Audio MP3**
- **Vista previa de metadatos:** Analiza enlaces antes de descargar para mostrar miniatura, título, canal/autor, duración y extractor.
- **Integración con el menú Compartir:** Recibe enlaces enviados directamente desde otras aplicaciones (navegadores, YouTube, etc.).
- **Descargas en segundo plano:** Ejecutadas mediante un *Foreground Service* (`DownloadService`) con `WakeLock`, notificación con progreso en tiempo real (porcentaje, velocidad, ETA), botón de cancelación y acceso directo al archivo al finalizar.
- **Reintentos y resiliencia:** Configuración automática de reintentos, IPv4 forzado y cambio automático de cliente de reproductor en YouTube (`android,web` → `tv,mweb`) ante errores 403 o restricciones SABR.
- **Actualización integrada de `yt-dlp`:** Permite actualizar el motor directamente desde la app en canal `STABLE` o `NIGHTLY`, además de incluir auto-actualización silenciosa si el binario local tiene más de 30 días.
- **Almacenamiento flexible:** Guarda los archivos en `Download/Walrus`, usando escritura directa cuando se concede permiso o `MediaStore.Downloads` automáticamente como respaldo en Android 10+.
- **Interfaz y localización:** Material 3 con soporte para color dinámico (*Material You* en Android 12+), modos Claro/Oscuro/Sistema, diseño *edge-to-edge* y soporte para **español** e **inglés**.

## Tecnologías principales

- **Lenguaje:** Kotlin (`2.2.10`) / JVM 17
- **UI:** Jetpack Compose (BOM `2025.01.00`), Material 3, Coil (`2.7.0`)
- **Motor de descarga:** `io.github.junkfood02.youtubedl-android` (`library` + `ffmpeg` `0.18.1`)
- **Asincronía:** Kotlin Coroutines & StateFlow
- **Build:** Android Gradle Plugin `9.5.3` / Gradle `9.6.0`

## Requisitos

- **Android mínimo:** API 24 (Android 7.0)
- **Target / Compile SDK:** API 35 (Android 15)
- **JDK:** 17
- **Android Studio** (o entorno con Android SDK configurado en `local.properties`)
- **Arquitecturas soportadas:** `armeabi-v7a`, `arm64-v8a`, `x86`, `x86_64`

## Estructura del proyecto

```text
app/src/main/java/com/walrus/app/
├── MainActivity.kt                  # Punto de entrada y manejo de intents ACTION_SEND
├── model/
│   └── WalrusModels.kt              # Modelos de UI, formatos, progreso y estado del motor
├── data/
│   ├── DownloadStateRepository.kt   # Estado compartido entre el servicio y la UI
│   ├── MediaStorageHelper.kt        # Gestión de Download/Walrus, MediaStore y FileProvider
│   └── YoutubeDlRequestFactory.kt   # Construcción de comandos yt-dlp y fallback de clientes
├── service/
│   └── DownloadService.kt           # Foreground Service para descargas y notificaciones
└── ui/
    ├── MainScreen.kt                # Interfaz principal en Jetpack Compose
    ├── WalrusViewModel.kt           # Lógica de presentación e inicialización de yt-dlp/FFmpeg
    └── theme/                       # Tema Material 3, colores y tipografía
```

## Compilación

1. Clona el repositorio y ábrelo en **Android Studio** (o asegúrate de tener `sdk.dir` configurado en `local.properties`).
2. Compila la variante debug desde Android Studio o con Gradle instalado en tu sistema (`9.6.0` según `gradle/wrapper/gradle-wrapper.properties`):

```bash
gradle assembleDebug
```

El APK generado se ubicará en `app/build/outputs/apk/debug/`.
