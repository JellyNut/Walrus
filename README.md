# Walrus

Aplicación nativa de Android para descargar video y audio de forma local usando **yt-dlp** y **FFmpeg**, construida con **Kotlin** y **Jetpack Compose (Material 3)**.

## Descarga e instalación

Puedes descargar el APK firmado más reciente directamente desde la sección de [Releases](https://github.com/JellyNut/Walrus/releases/latest):

- **`app-arm64-v8a-release.apk`**: recomendada para la mayoría de los dispositivos Android modernos (más ligera).
- **`app-universal-release.apk`**: compatible con todas las arquitecturas (`armeabi-v7a`, `arm64-v8a`, `x86`, `x86_64`).

Una vez instalada, Walrus puede comprobar, descargar e instalar nuevas versiones directamente desde GitHub Releases.

## Características

- **Formatos de descarga:**
  - **Video MP4** (mejor calidad de video y audio combinados)
  - **Audio M4A** (AAC)
  - **Audio MP3**
- **Vista previa de videos y playlists:** Analiza enlaces antes de descargar para mostrar miniatura, título, canal/autor y duración. En playlists de YouTube lista los videos disponibles y permite desmarcar los que no te interese descargar.
- **Integración con el menú Compartir:** Recibe enlaces enviados directamente desde otras aplicaciones (navegadores, YouTube, etc.).
- **Descargas en segundo plano:** Ejecutadas mediante un *Foreground Service* (`DownloadService`) con `WakeLock`, notificación con progreso en tiempo real (porcentaje, velocidad, ETA y avance por video en playlists), botón de cancelación y acceso directo al archivo al finalizar.
- **Reintentos y resiliencia:** Configuración automática de reintentos, IPv4 forzado y cambio automático de cliente de reproductor en YouTube (`android,web` → `tv,mweb`) ante errores 403 o restricciones SABR.
- **Actualizaciones integradas:** Actualiza el motor `yt-dlp` desde la app en canal `STABLE` o `NIGHTLY` (con auto-actualización silenciosa si el binario local tiene más de 30 días) y comprueba nuevas versiones de Walrus desde GitHub Releases.
- **Almacenamiento flexible:** Guarda los archivos en `Download/Walrus`, usando escritura directa cuando se concede permiso o `MediaStore.Downloads` automáticamente como respaldo en Android 10+.
- **Interfaz y localización:** Material 3 con soporte para color dinámico (*Material You* en Android 12+), ícono adaptativo monocromático (Monet en Android 13+), modos Claro/Oscuro/Sistema, diseño *edge-to-edge* y soporte para **español** e **inglés**.

## Permisos

Walrus solicita únicamente los permisos necesarios para su funcionamiento local:

| Permiso | Por qué se necesita |
| :--- | :--- |
| `INTERNET` y `ACCESS_NETWORK_STATE` | Extraer metadatos de enlaces/playlists, descargar video y audio, actualizar el motor `yt-dlp` y comprobar nuevas versiones de Walrus en GitHub Releases. |
| `FOREGROUND_SERVICE`, `FOREGROUND_SERVICE_DATA_SYNC` y `WAKE_LOCK` | Mantener las descargas activas en segundo plano (incluidas playlists en cola) evitando que el sistema suspenda el proceso o corte la red/DNS al salir de la app o apagar la pantalla. |
| `POST_NOTIFICATIONS` *(Android 13+)* | Mostrar la notificación persistente con progreso en tiempo real (porcentaje, velocidad, ETA y botón de cancelar) y avisar al finalizar o fallar una descarga. |
| `MANAGE_EXTERNAL_STORAGE` *(Android 11+, opcional)* | Permitir que el proceso nativo de `yt-dlp` escriba directamente en `Download/Walrus`. Si no se concede, la app exporta los archivos automáticamente mediante `MediaStore.Downloads`. |
| `WRITE_EXTERNAL_STORAGE` *(hasta Android 10)* y `READ_EXTERNAL_STORAGE` *(hasta Android 12)* | Guardar archivos en `Download/Walrus` e indexarlos en la galería/reproductor en versiones anteriores de Android. |
| `READ_MEDIA_VIDEO` y `READ_MEDIA_AUDIO` *(Android 13+)* | Acceso de lectura a los archivos multimedia descargados para su correcta integración con el almacenamiento multimedia del sistema. |
| `REQUEST_INSTALL_PACKAGES` | Abrir el instalador del sistema cuando decides descargar e instalar una nueva versión de Walrus desde el actualizador integrado. |

## Requisitos

- **Android mínimo:** Android 7.0 (API 24)
- **Target SDK:** Android 15 (API 35)
- **Arquitecturas soportadas:** `armeabi-v7a`, `arm64-v8a`, `x86`, `x86_64`

## Tecnologías principales

- **Lenguaje:** Kotlin / JVM 17
- **UI:** Jetpack Compose, Material 3, Coil
- **Motor de descarga:** `io.github.junkfood02.youtubedl-android` (`library` + `ffmpeg`)
- **Red y asincronía:** OkHttp, Kotlin Coroutines & StateFlow
