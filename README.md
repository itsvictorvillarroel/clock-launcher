# Zulia Clock Launcher — Edición Ciudad Ojeda, Lagunillas (Galaxy A3 2015)

Launcher principal ultraligero para Android 5.0+ (API 21+) optimizado para el **Samsung Galaxy A3 (2015)**, con estilo **Glassmorphism / Liquid Glass**, paisaje animado del **Puente sobre el Lago + Relámpago del Catatumbo** y funciones en tiempo real:

## Funciones integradas
- **Clima en vivo de Ciudad Ojeda, Lagunillas (Zulia):** Open-Meteo (`10.1963, -71.3082`, gratis sin API key) con cambio automático del paisaje según el clima y la hora.
- **Registro de Sismos en Venezuela:** Consulta en vivo a la red sísmica **USGS** filtrada para todo el territorio venezolano y Zulia, con etiquetas de magnitud, profundidad y tiempo transcurrido.
- **Barra sutil de Noticias (VE & Mundo):** Rotador inferior en cristal oscuro con titulares reales de **Google News Venezuela** y **BBC Mundo** (obtenidos de forma nativa en Java, sin errores CORS).
- **Guarimba Digital (`@bowerytv`) → NewPipe:** Detecta automáticamente si el canal está transmitiendo **EN VIVO** y abre el streaming directo en **NewPipe**; si no hay transmisión activa, abre automáticamente su streaming/video más reciente.
- **Música con OpenTune:** Detecta y lanza automáticamente **OpenTune** (`com.Arturo254.opentune`, `com.opentune`, etc.).
- **Asistente por Voz con Gemini GRATIS (y control de apps):**
  - En lugar de la app oficial pesada de Gemini (que exige Android 10+), integra directamente la **Gemini API gratuita** (`gemini-2.5-flash`).
  - Funciona en Android 5/6 con 1 GB de RAM, responde hablando en español (`es-VE`) y ejecuta acciones directas (abrir OpenTune, abrir Guarimba Digital en NewPipe, leer sismos/noticias/clima, poner alarmas).
  - También incluye un **modo local sin API key** para los comandos principales.

## Cómo activar Gemini gratis en 30 segundos
1. Entra desde tu PC o celular a [Google AI Studio](https://aistudio.google.com/apikey) con tu cuenta de Google.
2. Haz clic en **Create API Key** (el nivel gratuito no requiere tarjeta).
3. En el Launcher, abre la pestaña **Gemini**, pega tu clave y presiona **Guardar**. ¡Listo!

## Compilar el APK
- **Android Studio:** Abre esta carpeta y selecciona **Build > Build APK(s)**.
- **GitHub Actions (sin instalar nada en PC):** Sube esta carpeta a GitHub y descarga el APK desde la pestaña **Actions** (`.github/workflows/build-apk.yml`).

> **Nota de compatibilidad para Galaxy A3 (2015):**
> - **NewPipe** funciona sin problemas desde Android 5.0+.
> - **OpenTune** suele requerir Android 7.0/8.0+ en versiones recientes; si tu A3 está en Android 6.0.1 de fábrica y no te deja instalar el APK de OpenTune, te convendrá instalar una Custom ROM ligera como **LineageOS 15.1/16/17.1** (según tu submodelo `SM-A300*`), lo que además mejorará el WebView y el efecto de desenfoque glassmorphism.
