# Photomax

App de cámara Android con controles manuales. Proyecto personal, con nombre y diseño propios.
Celular de prueba: Samsung Galaxy S21 Ultra.

## Reglas del proyecto

- **Una fase a la vez.** Al cerrar cada fase: compilar, pruebas, lint, commit, entregar el APK y una lista corta de
  pruebas a mano. Esperar la respuesta antes de seguir con la siguiente.
- No decir que algo funciona si no se compiló o se probó. Distinguir siempre emulador de celular real.
- Versiones y APIs se confirman en developer.android.com o en el código fuente publicado, no de memoria.
- Ajustes manuales solo con Camera2Interop **V2** (paquete `androidx.camera.camera2.interop`): `camera2Interop { }`,
  `CameraControl.applyCamera2Interop { }`, `CameraInfo.cameraCharacteristics`.
  Prohibidas las clases V1: `Camera2Interop.Extender`, `Camera2CameraControl`, `Camera2CameraInfo`, `CaptureRequestOptions`.
- Si la cámara no soporta un control, se oculta. Los rangos salen de `CameraCharacteristics`, nunca se inventan.
- Textos en español y en `strings.xml`. Identificadores en inglés; comentarios en español, solo cuando expliquen un porqué.
- Fuera de alcance: video, LUT, light painting, cuentas, anuncios, ubicación e internet. Único permiso: `CAMERA`.
- El repositorio es **público**: nunca subir claves de firma, `local.properties` ni datos personales.

## Comandos

Necesitan JDK 17 o superior y el SDK de Android: `ANDROID_HOME`, o `sdk.dir` en `local.properties`.

```bash
./gradlew :app:assembleRelease          # el APK que se entrega: app/build/outputs/apk/release/app-release.apk
./gradlew :app:assembleDebug            # APK para desarrollar: app/build/outputs/apk/debug/app-debug.apk
./gradlew :app:testDebugUnitTest        # pruebas unitarias, sin dispositivo
./gradlew :app:lintDebug                # los avisos cuentan como errores
./gradlew :app:connectedDebugAndroidTest  # pruebas con cámara: celular conectado por USB o emulador
adb install -r app/build/outputs/apk/release/app-release.apk
```

Para usar la app o juzgar si va fluida, siempre el de release: R8 lo deja en 3,4 MB y el anillo gira parejo; el de
depuración pesa 42 MB y se traba. Los dos se firman con la clave de depuración de cada equipo.

### Sesión en la nube (contenedor nuevo)

El JDK 21 ya viene; el SDK no. La red del entorno debe permitir `dl.google.com`.

```bash
export ANDROID_HOME=/opt/android-sdk
mkdir -p $ANDROID_HOME/cmdline-tools && cd "$(mktemp -d)"
curl -sSO https://dl.google.com/android/repository/commandlinetools-linux-17093898_latest.zip
unzip -q commandlinetools-linux-*.zip && mv cmdline-tools $ANDROID_HOME/cmdline-tools/latest
alias sdk="$ANDROID_HOME/cmdline-tools/latest/bin/android --no-metrics --sdk=$ANDROID_HOME"
sdk sdk install platform-tools platforms/android-37.1 build-tools/36.0.0
```

- Maven Central responde a veces 429 («Too Many Requests»): no es una versión mal escrita, se repite el comando.
- `sdk preview render --fqn=<paquete.ArchivoKt.Función> --output=<carpeta>` convierte un `@Preview` en PNG sin dispositivo.
- Emulador: no hay KVM, así que va por software. Arranca en unos 5 minutos y es lento; uno solo a la vez, o Android se
  reinicia. La cámara emulada tiene control manual completo: ISO 100–1600 y hasta 0,3 s la trasera, ISO 100–1000 y
  hasta 10 s la frontal.
  ```bash
  sdk sdk install emulator system-images/android-30/aosp_atd/x86_64
  echo no | $ANDROID_HOME/cmdline-tools/latest/bin/avdmanager create avd -n atd30 -k "system-images;android-30;aosp_atd;x86_64" -d pixel_5
  # en ~/.android/avd/atd30.avd/config.ini: cámara frontal «emulated», pantalla 540x1200 a 210 dpi (mismos dp que el S21 Ultra)
  ANDROID_I_WANT_MY_TCG=yes $ANDROID_HOME/emulator/emulator -avd atd30 -accel off -no-window -no-audio -no-snapshot \
    -gpu swiftshader_indirect -camera-back emulated -camera-front emulated
  ```
  - Antes de abrir la app: `adb shell setprop debug.hwui.drawing_enabled 1` (la imagen ATD no dibuja nada) y
    `adb shell cmd overlay disable com.android.internal.emulation.pixel_5` (le quita el recorte de pantalla del Pixel).
  - La app depurable da ANR ahí. Las pruebas se corren en una copia del proyecto con `isDebuggable = false` en `debug`.
  - Recién instalada va interpretada, y así da ANR y pierde fotos: antes de abrirla,
    `adb shell cmd package compile -m speed -f com.photomax.app`. Con la copia de pruebas tarda hasta 10 minutos; no
    seguir hasta que `adb shell dumpsys package dexopt` diga `status=speed`.
  - `adb shell input` y `screencap` se cuelgan con la cámara abierta. Capturas: `adb emu screenrecord screenshot <carpeta>`;
    toques: `event mouse <x> <y> 0 <1|0>` en la consola del emulador (puerto 5554, clave en `~/.emulator_console_auth_token`).
  - Las teclas de volumen no llegan por esa consola: `adb root` y `sendevent /dev/input/event1 1 114 1`, luego `… 0 0 0`;
    para soltarla, lo mismo con `1 114 0`. Girar el teléfono: `adb emu sensor set acceleration 9.81:0:0`.
  - No trae la app de Ajustes ni una galería. La cámara tarda más de 10 s en abrir o en cambiar de formato.
  - Si sale «isn't responding» y el sistema entero va lento, es falta de procesador, no un bloqueo de la app.
  - Con Android 15 solo sirven las pruebas de `camera/`: al dibujar la app entera, el emulador se cierra.

## Estado

Las cuatro fases del pedido original están hechas: base, controles manuales, RAW y ayudas. Las pruebas con cámara pasan
en emulador, con Android 11 y 15.

- Falta ver en el S21 Ultra: los rangos reales (Samsung puede acortar la exposición a otras apps), si calcula el
  histograma con cada formato, si el enfoque viene en metros, cuánto tarda en prepararse una foto larga y cómo muestra
  su galería un DNG.
- Sin probar en ningún equipo, porque piden Android 16: fijar solo ISO o solo obturador, y los Kelvin.

## Versiones

En `gradle/libs.versions.toml`. Kotlin 2.5.0, AGP 9.5.3 (trae Kotlin integrado: no aplicar `org.jetbrains.kotlin.android`),
Gradle 9.9.4, CameraX 1.7.0, Compose BOM 2026.12.00, minSdk 29, targetSdk 37, compileSdk 37.1 (lo exige Compose UI 1.13).

## Arquitectura

Un solo módulo `:app`, paquete `com.photomax.app`:

- `camera/` — `CameraEngine` es el contrato y `CameraXEngine` lo cumple con CameraX: `PhotoCapture` toma y guarda las
  fotos y `HistogramAnalyzer` cuenta los tonos. Sin Compose.
- `ui/` — `CameraViewModel` (StateFlow de `CameraUiState`) y pantallas en Compose. No conoce Camera2.
- `ui/dial/` — Kotlin puro: qué valores tiene cada control, dónde quedan en el anillo y qué pasa al girarlo.
- `ui/components/` — lo que se dibuja. `ScreenPlan` reparte la pantalla y `LensRing` es el dial.
- La lógica que decide algo va en funciones puras de Kotlin con pruebas en `app/src/test`.
- `app/src/debug/.../ScreenSamples.kt` tiene una muestra de cada pantalla en tres tamaños, para verla sin celular.

## Diseño

La mitad de abajo es **un lente visto de frente**: el anillo, con los valores grabados, es el único dial; el valor y el
disparador van en el vidrio. Todas las pantallas usan el mismo lente (`LensLayout`), también la del permiso.

- **El color significa «lo fijaste tú»**: blanco es Auto; ISO ámbar, obturador azul, enfoque verde, blancos rosa.
- Letra National Park (licencia OFL en `assets/licencias`), por su trazo de grabado. Solo los estilos de `Type.kt`.
- Dos toques en el anillo o en la pestaña vuelven a Auto; el botón AUTO va y viene. Un toque en un número va a él.
- Lo que flota sobre la imagen lleva fondo negro o filo oscuro, para leerse con cualquier escena.
- Todo lo que se toca mide 48 dp o más. La letra del sistema agranda los controles hasta 1,3 veces.

## Decisiones

- El archivo se llama `PMX_aaaammdd_hhmmss_mmm` y va a `Pictures/Photomax/`. La selfie se guarda sin espejo.
- La pantalla está fija en vertical; la orientación de la foto sale del sensor de movimiento (`setAutoRotationEnabled`).
- Mientras `surfaceRequest` no sea nulo tiene que haber un visor en pantalla que lo atienda: CameraX espera 5 s y no
  reintenta hasta salir de la app.
- Las opciones de una foto fija se deciden al construir `ImageCapture`; las de la vista previa, con `applyCamera2Interop`.
- Exposición larga: la vista previa nunca pasa de 1/15 s y lo compensa con ISO (`previewExposure`). El tiempo real va en
  un `ImageCapture` propio que se enlaza al disparar, con la misma `Preview`; si la siguiente foto dura igual, ya está.
- Los DNG los escribe la app con `DngCreator` (`PhotoCapture`), no CameraX: la 1.7.0 repite en todos los RAW de un mismo
  `ImageCapture` los datos del primero (`ProcessingNode.saveRawToDisk`; corregido en 1.8.0-alpha01). No subir de versión
  sin preguntar. Al pasar a una 1.8 estable se puede volver a dejarle el archivo a CameraX.
- El histograma sale de un `ImageAnalysis` de 640x480 en YUV. Antes de ofrecerlo se pregunta por cada formato con
  `isSessionConfigSupported`; si el equipo no puede, el menú lo dice y no se enlaza nada.
- Formato, cuadrícula e histograma se recuerdan; los ajustes manuales no: la app siempre abre en Auto. Cada cámara
  guarda los suyos mientras la app siga abierta.
- Si el enfoque no está calibrado (`LENS_INFO_FOCUS_DISTANCE_CALIBRATION`), se muestra de 0 a 10 en vez de metros.
- Para que el anillo gire parejo, las estrías van en su propia capa, que solo rota, y el valor se ajusta con
  `FitInOneLine`, que lo mide una vez (`TextAutoSize.StepBased` prueba siete tamaños). La fluidez se mide con
  `adb shell dumpsys gfxinfo com.photomax.app framestats`.
- El celular no vibra al disparar, para no mover la foto.
- La clave de depuración se crea en cada contenedor: para instalar un APK de otra sesión hay que desinstalar antes el
  anterior. Las fotos se quedan.
