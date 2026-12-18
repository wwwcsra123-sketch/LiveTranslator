# LiveTranslate 1.0.0 — versión de prueba

## Compilar

Proyecto Gradle de un módulo en esta carpeta. Usa JDK 17, Android SDK Platform 36, Build Tools 35.0.0, `ANDROID_HOME` o `local.properties` y `./gradlew testDebugUnitTest assembleDebug`. La salida está en `build/outputs/apk/debug/LiveTranslate-debug.apk`. Para publicar la misma compilación en el configurador copia el archivo a `../public/LiveTranslate.apk`. Al regenerar con otra clave de depuración, desinstala primero la anterior (se borran los datos). La clave no se distribuye. No apta para producción ni Google Play.

[Android 10+](https://developer.android.com/media/platform/av-capture), target 36, solo arm64-v8a. [23117RA68G](https://xiaomiui.net/smartphones/redmi-note-13-pro-4g/) se asocia a Redmi Note 13 Pro 4G. [Xiaomi](https://www.mi.com/global/product/redmi-note-13-pro/specs/) indica Helio G99-Ultra, Mali-G57 MC2 y variantes de 8 y 12 GB. No se ha identificado la RAM del equipo concreto ni se ha verificado una NPU. No se presupone aceleración por GLES: se usa CPU para ASR.

## Uso

Instala la APK y con Wi-Fi prepara los modelos (espacio libre recomendado: 500 MB). Si falla la descarga, comprueba acceso a Hugging Face, GitHub y los servicios de modelos de Google. La primera carga requiere red. Los modelos se conservan en la aplicación. Opcionalmente importa el JSON de la web; reemplaza los términos y el estilo. Elige la app por UID o multimedia y juegos. Android puede agrupar varias apps por UID. No selecciones una fuente que contenga conversaciones privadas. La selección de ventana en el diálogo del sistema no sustituye al filtro de UID. Autoriza la superposición o desactívala. Otorga RECORD_AUDIO y comienza una proyección nueva. No se crea una superficie de vídeo, no se usa una fuente de micrófono ni se escribe audio. La notificación permite pausar o detener; pausar cancela la unidad pendiente y reinicia contexto al reanudar. Otras apps pueden impedir la captura o las superposiciones.

## Motor

- [sherpa-onnx 1.12.35 AAR](https://github.com/k2-fsa/sherpa-onnx/releases/download/v1.12.35/sherpa-onnx-1.12.35.aar), Apache 2.0, incluido sin modificaciones en libs/sherpa.aar (SHA-256 `43cfb818461da559016bd10647c95192f4683c02792b9d9116aba30e2324858e`). Incluye ONNX Runtime (MIT). [ReazonSpeech k2 v2](https://huggingface.co/reazon-research/reazonspeech-k2-v2) Apache 2.0, Zipformer RNN-T INT8, [Silero VAD](https://github.com/snakers4/silero-vad) MIT. Descargas verificadas mediante SHA-256. [ML Kit](https://developers.google.com/ml-kit/language/translation/android) bajo términos de Google. Traducción local vía inglés, no traducción directa ni un LLM de contexto. Puede perder matices y negaciones. No se demuestra que el pivote sea mejor. Se eligió una ruta móvil local disponible. NLLB, Marian, Whisper y otros motores no se midieron ni se excluyen por rendimiento.
- PCM mono 16 kHz, bloques de 20 ms, 400 bloques disponibles, memoria de audio circular previa de 400 ms. Detección neural seguida de ventanas crecientes, consenso de prefijo, cierre por pausa/estructura/estabilidad, límite de seguridad de unos 15,6 s. En el límite o sin pausa se indica revisión. El corte de emergencia no tiene alineación por token; puede partir palabras. No hay separación de voces. La memoria reciente ayuda solo a comprobar contexto de términos exactos. Los segmentos confirmados no son una garantía de certeza semántica.
- P95 móvil de 100 unidades no vacías: desde inicio estimado por VAD al primer texto en español y desde el último bloque detectado como voz al resultado final. No incluye el render del compositor ni detección de huecos internos de Android. La cola y pérdidas se refieren al búfer de la app. Con carga se reducen parciales. Los ajustes son heurísticos, no una garantía de latencia. Una interrupción de AudioRecord requiere nuevo inicio. El modo multimedia global no identifica automáticamente un cambio de vídeo.

## Ensayos realizados en servidor, no en Android

CPU x86, `sherpa-onnx` Python 2.0.4, 2 hilos, mismos pesos INT8, frente a `vosk` Python 0.3.45 con [small-ja-0.22](https://alphacephei.com/vosk/models) Apache 2.0. Una pasada sobre `test_wavs` del [paquete 2024-08-01](https://github.com/k2-fsa/sherpa-onnx/releases/download/asr-models/sherpa-onnx-zipformer-ja-reazonspeech-2024-08-01.tar.bz2). Segundos de decodificación sin carga, por clip:

| Clip | Audio | Reazon | Vosk |
|---|---:|---:|---:|
|1|13,433|0,395|2,881|
|2|6,622|0,178|3,303|
|3|6,230|0,177|2,474|
|4|10,262|0,387|3,245|
|5|13,962|0,389|3,248|

Los textos de Reazon conservaron mejor 落雪, H2A y 持ち主とはぐれた傘. Estos ejemplos del paquete no son evaluación independiente ni cubren conversaciones reales. En la muestra web sintetizada con Open JTalk, voz Mei de MMDAgent Project Team (CC BY 3.0), Reazon reconoce 東京タワー mejor, pero pierde parte de la cuarta frase y confunde 帰ろう con 北海道 en la sexta. Los textos de la web son referencias manuales. No se midió la traducción en el servidor.

Pendiente en teléfono: instalación y primera carga, permiso revocado, bloqueo, BT, rotación, cambios de fuente, overlay, ausencia de falsos positivos, conversación, ruido, revisión bilingüe a ciegas, consumo, temperatura y percentiles en sesiones de 30 minutos o más. No hay resultados físicos de estos ensayos.
