<div align="center">

# 🎵 Sonora

**Reproductor de música moderno para Android, con tu biblioteca local, listas de reproducción y reproducción en segundo plano.**

![Android](https://img.shields.io/badge/Android-7.0%2B-3DDC84?logo=android&logoColor=white)
![Kotlin](https://img.shields.io/badge/Kotlin-2.4-7F52FF?logo=kotlin&logoColor=white)
![Jetpack Compose](https://img.shields.io/badge/Jetpack%20Compose-Material%203-4285F4?logo=jetpackcompose&logoColor=white)
![Media3](https://img.shields.io/badge/Media3-ExoPlayer-FF6F00)
[![Build](https://github.com/MeguinE/sonora/actions/workflows/build-apk.yml/badge.svg)](https://github.com/MeguinE/sonora/actions)

</div>

---

## ✨ Características

- **Biblioteca local**: escanea el audio del dispositivo y lo organiza en una sola vista.
- **Listas de reproducción**: crea, edita y reproduce tus propias playlists.
- **Favoritos**: marca canciones y filtra la biblioteca con un toque.
- **Cola de reproducción**: agrega canciones a la cola y reproduce en orden aleatorio.
- **Modos de reproducción**: aleatorio y repetición, con preferencias guardadas entre sesiones.
- **Temporizador de sueño**: 5, 15 o 30 minutos, o al terminar la canción actual.
- **Reproducción en segundo plano**: servicio multimedia con notificación y controles de sistema (Media3 `MediaSession`).
- **Modo pantalla de bloqueo**: reproductor a pantalla completa que se abre al apagar la pantalla (opcional).
- **Carátulas**: extracción y visualización de la portada de cada canción.

## 🧱 Stack

| Capa | Tecnología |
| --- | --- |
| Lenguaje | Kotlin 2.4 |
| UI | Jetpack Compose, Material 3, Navigation Compose |
| Audio | AndroidX Media3 (ExoPlayer + MediaSession) |
| Datos | Room (con KSP), DataStore Preferences |
| Imágenes | Coil |
| Asincronía | Kotlin Coroutines y Flow |
| Serialización | kotlinx.serialization |
| Build | Gradle (Kotlin DSL), Android Gradle Plugin 9.1 |

## 🏗️ Arquitectura

La app sigue una separación por capas con un `ViewModel` central y un contenedor de dependencias manual.

```
app/src/main/java/com/example/
├── MainActivity.kt
├── data/
│   ├── SonoraContainer.kt        # Contenedor de dependencias
│   ├── local/                    # Room (entidades, DAO, base de datos) y DataStore
│   └── repository/               # MusicRepository: escaneo y acceso a datos
├── player/
│   ├── PlaybackService.kt        # Servicio multimedia en primer plano
│   ├── PlaybackController.kt     # Control de cola, shuffle, repeat y temporizador
│   └── MediaItemMapper.kt
└── ui/
    ├── MusicViewModel.kt         # Estado de la UI
    ├── SonoraApp.kt              # Raíz de Compose y navegación
    ├── navigation/               # Rutas tipadas
    ├── screens/                  # Biblioteca, Playlists, Reproduciendo, Pantalla de bloqueo
    ├── components/               # TrackRow, MiniPlayerBar, diálogos, carátulas
    └── theme/                    # Color, tipografía y tema
```

## 📲 Instalación

El APK de cada commit se compila automáticamente con GitHub Actions.

1. Abre la pestaña [**Actions**](https://github.com/MeguinE/sonora/actions) del repositorio.
2. Entra a la ejecución más reciente de **Build Sonora APK**.
3. Descarga el artefacto **Sonora-APK** (un `.zip` que contiene `app-debug.apk`).
4. Copia el APK al teléfono e instálalo. Android te pedirá permitir la instalación desde orígenes desconocidos.

> El APK generado es una build de **debug**.

## 🛠️ Compilar desde el código

**Requisitos**

- JDK 21
- Android SDK con API 36
- Android Studio reciente (compatible con AGP 9.1)

**Pasos**

```bash
git clone git@github.com:MeguinE/sonora.git
cd sonora

# La build de debug firma con debug.keystore. Genéralo una vez:
keytool -genkeypair -keystore debug.keystore \
  -storepass android -alias androiddebugkey -keypass android \
  -keyalg RSA -keysize 2048 -validity 10000 \
  -dname "CN=Android Debug,O=Android,C=US"

./gradlew :app:assembleDebug
```

El APK queda en `app/build/outputs/apk/debug/app-debug.apk`.

Para ejecutar las pruebas unitarias:

```bash
./gradlew :app:testDebugUnitTest
```

## 🔐 Permisos

| Permiso | Para qué se usa |
| --- | --- |
| `READ_MEDIA_AUDIO` / `READ_EXTERNAL_STORAGE` (hasta Android 12) | Leer la música del dispositivo |
| `POST_NOTIFICATIONS` | Mostrar los controles de reproducción |
| `FOREGROUND_SERVICE`, `FOREGROUND_SERVICE_MEDIA_PLAYBACK` | Mantener la música sonando en segundo plano |
| `SYSTEM_ALERT_WINDOW` | Mostrar el reproductor sobre la pantalla de bloqueo |

La app no se conecta a internet ni envía datos fuera del dispositivo.

## 📋 Requisitos del dispositivo

- Android 7.0 (API 24) o superior
- Target SDK 36

## 🗺️ Estado del proyecto

Versión `1.0`, en desarrollo activo.

## 👤 Autor

**Guillermo Díaz Ramos** · [@MeguinE](https://github.com/MeguinE)
