# GuardianOS Senior

Launcher Android asistencial para personas mayores (+65), con enfoque local-first, accesibilidad y flujos simplificados de uso diario.

[![License](https://img.shields.io/badge/License-Apache%202.0-blue.svg)](LICENSE)
[![Kotlin](https://img.shields.io/badge/Kotlin-2.0.21-7F52FF.svg)](https://kotlinlang.org/)
[![Compose](https://img.shields.io/badge/Jetpack%20Compose-BOM%202024.10.01-4285F4.svg)](https://developer.android.com/jetpack/compose)

## Estado actual

El proyecto compila correctamente con el wrapper local y el script de entorno incluido:

```bash
scripts/build.sh :app:assembleDebug
```

Build y tests validados el 11 de diciembre de 2026:

- `:app:assembleDebug` → APK de ~13,4 MB (`app/build/outputs/apk/debug/app-debug.apk`).
- `:app:testDebugUnitTest` → 13 tests, 0 fallos.
- `:core:test` → 86 tests en 10 clases, 0 fallos (incluye voz, contactos, previsión, PIN, palabra
  secreta, modo tranquilo y filtro de llamadas).

Entorno de compilación comprobado (detalle en [docs/BUILD.md](docs/BUILD.md)): JDK 21 Temurin
completo en `~/jdk21` y Android SDK 35 en `~/Android/Sdk`.

Además se instaló y probó en un móvil real (OPPO CPH2135, Android 12 / SDK 31, 720×1600):
Home, MÁS COSAS, EL TIEMPO (datos reales de Madrid), NOTICIAS (titulares reales de El Mundo),
RADIO (Cadena SER sonando con foco de audio y PARAR), AQUÍ ESTOY (estado de permiso honesto) y
PREGUNTAR (diálogo de micrófono y estado "te escucho").

## UX actual del launcher

Pantalla principal senior con accesos grandes:

- PREGUNTAR (voz: hora, fecha, tiempo, noticias, avisos, «llama a…» o «llama a mi hija», radio)
- MÁS COSAS (tiempo, noticias, radio, dónde estoy, cámara con lupa y linterna)
- LLAMAR (hija, hijo, cuidador, médico, vecino, 112 y marcador libre)
- FOTOS
- WHATSAPP
- AYUDANTE
- EMERGENCIA (pulsación mantenida de 500 ms con barra de progreso)

Acceso de mantenimiento (cuidador/configuración): pulsación larga sobre el título de la Home.

El AYUDANTE tiene pantalla propia: saluda, enseña **todo el plan del día ordenado por horas** (hecho
y pendiente), lo resume en voz alta, deja confirmarlo con un botón grande, repite la voz cuando hace
falta, explica para qué sirve EMERGENCIA y ofrece llamar a la familia o añadir/cambiar avisos (esa
gestión entra con el PIN o la palabra secreta de la familia).

### ¿Para qué sirve EMERGENCIA?

El botón rojo no llama solo: **activa la vigilancia de caídas**. Al mantenerlo pulsado (500 ms con
barra de progreso) arranca `FallDetectionService`, que escucha el acelerómetro. Si nota un golpe,
avisa en voz alta, deja 10 segundos para arrepentirse (botón PARAR en la notificación fija) y, si no
se cancela, abre el 112. Un segundo toque lo apaga. Para una urgencia inmediata está el 112 de la
pantalla LLAMAR, que abre el marcador con el número puesto.

Las pantallas nuevas siguen las mismas reglas que la Home: letra grande (Atkinson Hyperlegible Next),
botones de 96 dp o más con press guard, texto que explica lo que va a pasar y un VOLVER siempre
visible. Si algo no se puede hacer (sin internet, sin permiso, sin GPS), se dice claro en castellano
en vez de dejar la pantalla vacía.

## Paridad con AbueloOS (htsecurity/movil-abuelos)

| Función de AbueloOS | Estado en GuardianOS Senior |
| --- | --- |
| Botones gigantes con press guard | Sí (`SeniorTapSurface`, 90 ms) |
| Caras/nombres de la familia para llamar | Sí (`CallActivity`: hija/hijo/cuidador/médico/vecino, principal, 112 y marcador) |
| PREGUNTAR por voz (hora, tiempo, noticias, llamar) | Sí (`AskActivity`, reconocedor del sistema + TTS) |
| Avisos de medicinas en voz alta | Sí (recordatorios + TTS) |
| Radio | Sí (`RadioService` en primer plano con PARAR) |
| El tiempo | Sí (MET Norway, sin clave; ciudad configurable en el panel) |
| Noticias | Sí (RSS de El Mundo, ABC y Europa Press + titulares de tu zona) |
| ¿Dónde estoy? | Sí (posición GPS de ahora, último dato si no hay GPS) y aviso por SMS |
| Linterna | Sí (`Flashlight`, sin abrir la cámara) |
| Cámara con lupa | Sí (`CameraActivity` + `CameraScreen`: 1x a 5x y linterna) |
| Silencio automático (misa/médico) | Sí (Modo tranquilo: ventanas por día y hora, con vuelta al sonido anterior) |
| Bloqueo de llamadas de desconocidos | Sí (`CallGuardService` + rol de filtrado; agenda de casa y 112 como lista blanca) |
| Palabra secreta en vez de PIN | Sí (`SecretWordPolicy`, alternativa al PIN del panel) |
| App de familia + órdenes remotas (Supabase) | Fuera de alcance de este repositorio |

## Funcionalidades implementadas

### Senior (uso diario)

- Launcher simplificado con botones de gran tamaño.
- PREGUNTAR (`AskActivity`): reconocimiento de voz del sistema (es-ES) con respuestas habladas para
  hora, fecha, tiempo, noticias, avisos de hoy, ubicación y «llama a <nombre>» o «llama a mi hija»
  (por el papel del contacto). Si no entiende, lo dice; nunca se inventa una respuesta.
- LLAMAR (`CallActivity`): agenda de casa con el papel delante (hija, hijo, cuidador, médico, vecino,
  otros), cuidador principal primero, 112 y marcador libre. Nada se marca solo: se abre el marcador.
- EL TIEMPO (`WeatherActivity`): temperatura actual y tres días (MET Norway), con OÍR y reintento. La
  ciudad puede fijarla la familia en el panel; si no, se usa el GPS.
- NOTICIAS (`NewsActivity`): primero los titulares de tu zona (si hay ciudad configurada) y luego El
  Mundo, ABC y Europa Press mezclados, con OÍR.
- RADIO (`RadioActivity` + `RadioService`): Cadena SER, LOS40 y Cadena Dial; sigue sonando al salir y
  la notificación permite PARAR.
- AQUÍ ESTOY (`WhereAmIActivity`): pide la posición de ahora (GPS con 12 s de margen; si no llega, la
  última conocida y lo dice), dirección grande, OÍR y envío de la posición a la familia por SMS
  (el mayor ve el mensaje antes de enviarlo). Si el GPS está apagado, ofrece activarlo.
- Linterna desde MÁS COSAS, sin abrir la cámara.
- Cámara con lupa (`CameraActivity` + `CameraScreen`, CameraX): vista en directo con ACERCAR y
  ALEJAR por pasos hasta 5 aumentos, vuelta a 1x, LUZ cuando el móvil tiene linterna y la cámara
  liberada al salir. El botón solo aparece si el móvil tiene cámara.
- Llamada rápida con marcador del sistema.
- Galería interna (`PhotoGalleryActivity`) con permisos runtime y visualización Compose.
- Bandeja segura de mensajes (`SafeInboxActivity` + `SafeInboxScreen`).
- Ayudante con pantalla propia (`HelperActivity` + `HelperScreen`) y voz (TTS) silenciable.
- Modo tranquilo: cuando llega una ventana de silencio, el AYUDANTE enseña «Móvil en silencio hasta
  las 12:30» y explica que las llamadas que hace el mayor funcionan igual. Durante ese rato los
  avisos aparecen en pantalla pero no suenan ni hablan.
- Confirmación de recordatorios (`ReminderPromptActivity`) con cuenta atrás, snooze y repetición en
  voz alta.
- Emergencia/detección de caídas (`FallDetectionService`) con aviso hablado y PARAR desde la
  notificación antes de llamar al 112.

### Asistencia cognitiva

- Recordatorios recurrentes por hora y día (`ReminderEntity.daysOfWeek`).
- Citas de un solo día (`ReminderEntity.onDate`): se crean con una fecha concreta y no se repiten.
- Confirmación de tarea y opción de posponer (snooze).
- Escalado por recordatorio no confirmado (SMS al cuidador) si corresponde.
- Reorientación temporal y recordatorio diario de compra.

### Mantenimiento / cuidador

- Panel interno protegido por PIN (`CaregiverSettingsActivity`).
- Palabra secreta de la familia como alternativa al PIN (crear, cambiar o borrar): si el cuidador no
  recuerda los números, entra escribiéndola. Comparte intentos y bloqueo con el PIN.
- Gestión de recordatorios (alta, edición, eliminación) con los seis tipos: medicación, comida, cita,
  higiene, orientación y seguridad, y fecha única para citas.
- Gestión de cuidadores con su papel (hija, hijo, cuidador, médico, vecino, otro), cuidador principal
  y borrado. El papel es lo que ve el mayor en LLAMAR.
- Ciudad del tiempo y de las noticias locales (se busca por nombre y se guarda con coordenadas), o
  vuelta al GPS del móvil.
- Modo tranquilo: ventanas con nombre, días y hora de inicio y fin (también de un día para otro, como
  de 23:00 a 08:00). Se activa o desactiva sin borrar los ratos ya guardados y avisa de si falta el
  permiso de sonido del sistema.
- Llamadas de desconocidos: filtro con la agenda de Familia como lista blanca, 112 siempre permitido,
  números extra que la familia añade a mano, opción de bloquear también los ocultos y aviso de la
  última llamada bloqueada. Requiere el permiso de filtrado del sistema (Android 10 o superior).
- Lista de compra (pendiente/comprado).
- Solicitud guiada de permisos críticos (SMS y notificaciones).

## Arquitectura del proyecto

```text
app/src/main/java/es/guardianos/senior/
    data/         Room + DataStore + ViewModels; clientes de tiempo, noticias y emisoras
    service/      WorkManager, Alarm/Reminder, TTS, emergencia, radio, linterna, ubicación
    integration/  Monitor de notificaciones WhatsApp + export de auditoría
    ui/           Activities Compose
    ui/components/ Botones senior, press guard, andamio de pantalla y voz bajo demanda
    ui/scenes/    Home principal y reglas de "qué toca hoy" (HomeContext)
    ui/screens/   Inbox, galería, ayudante, llamar, tiempo, noticias, radio, ubicación, cámara y PREGUNTAR
    ui/theme/     Tema Compose + Atkinson Hyperlegible Next
core/src/main/kotlin/es/guardianos/senior/core/
    calls/        Filtro de llamadas de desconocidos (prefijos, ocultos y agenda de casa)
    contacts/     Orden y papeles de la pantalla LLAMAR (hija, médico, vecino...)
    home/         Orden de botones del launcher
    quiet/        Ventanas del modo tranquilo (días, medianoche y próximo cambio)
    security/     PIN (hash + bloqueo) y palabra secreta (hash + sal)
    voice/        Interpretación de frases de PREGUNTAR (reglas, sin red)
    weather/      Agrupación diaria y nombres de símbolos MET Norway
```

Persistencia local:

- Room (`SeniorDatabase`, versión 3) para recordatorios, mensajes, cuidadores, auditoría y compra.
  La migración 2 → 3 añade `caregivers.relation` y `reminders.onDate` con `ALTER TABLE` (sin borrar
  los datos de la familia).
- DataStore (`PreferencesManager`) para configuración rápida, PIN, ciudad del tiempo, ventanas del
  modo tranquilo y filtro de llamadas (lista blanca, última llamada bloqueada).

## Stack técnico

- Android Gradle Plugin `8.7.3`
- Gradle Wrapper `8.9` (incluido en el repo)
- Kotlin `2.0.21`
- Jetpack Compose + Material3
- Room `2.6.1`
- DataStore Preferences `1.1.1`
- WorkManager `2.9.0`
- Min SDK `26`, Target/Compile SDK `35`

## Build y desarrollo

### Requisitos

- JDK 21 **completo** (con `javac` y `jlink`): los paquetes `openjdk-21` de Debian/Ubuntu son solo
  JRE y el build falla en `compileDebugJavaWithJavac`. El script busca `GUARDIANOS_JDK`, `~/jdk21`,
  `~/jdk` y el JDK del sistema, en ese orden.
- Android SDK Platform 35 y build-tools, apuntado desde `local.properties` (`sdk.dir=...`).

Detalle y problemas conocidos en [docs/BUILD.md](docs/BUILD.md).

### Comandos principales

```bash
# Compilar debug con el entorno fijo del repositorio
scripts/build.sh

# Limpiar
scripts/build.sh clean

# Tests JVM (app + core)
scripts/build.sh :app:testDebugUnitTest :core:test

# Compilar release (sin firma final)
scripts/build.sh :app:assembleRelease
```

## Permisos usados por la app

Declarados en [app/src/main/AndroidManifest.xml](app/src/main/AndroidManifest.xml):

- `CAMERA` (cámara con lupa; se pide en la propia pantalla)
- `CALL_PHONE`
- `SEND_SMS`
- `ACCESS_FINE_LOCATION`
- `ACCESS_COARSE_LOCATION`
- `INTERNET` / `ACCESS_NETWORK_STATE` (tiempo, noticias y radio)
- `RECORD_AUDIO` (PREGUNTAR; se pide en la propia pantalla)
- `FOREGROUND_SERVICE`
- `FOREGROUND_SERVICE_SPECIAL_USE` (detección de caídas)
- `FOREGROUND_SERVICE_MEDIA_PLAYBACK` (radio en segundo plano)
- `RECEIVE_BOOT_COMPLETED`
- `SCHEDULE_EXACT_ALARM`
- `WAKE_LOCK`
- `VIBRATE`
- `POST_NOTIFICATIONS`
- `READ_EXTERNAL_STORAGE` (maxSdk 32)
- `READ_MEDIA_IMAGES`
- `ACCESS_NOTIFICATION_POLICY` (modo tranquilo: cambiar el tono de llamada)
- El `CallGuardService` declara `android:permission="android.permission.BIND_SCREENING_SERVICE"`; no es
  un permiso que se pida al usuario: el acceso se concede con el rol de filtrado del sistema.

En el móvil de prueba, `pm grant` está restringido por el fabricante: los permisos de micrófono y
ubicación se probaron aceptando el diálogo del sistema (que es el flujo real del mayor).

## Notas importantes

- El repositorio incluye wrapper local para evitar afectar otros proyectos del sistema.
- `scripts/build.sh` fija el entorno (JDK 21 completo + SDK) y `docs/BUILD.md` explica el porqué y
  los problemas conocidos.
- El flujo WhatsApp seguro está orientado a bandeja local simplificada; no hay envío de mensajes desde esa pantalla.
- La radio usa los enlaces públicos de StreamTheWorld de Cadena SER, LOS40 y Cadena Dial; si una
  emisora cambia de URL, la app muestra "no se ha podido poner" y el resto sigue funcionando.
- El tiempo se pide a MET Norway (`api.met.no`) con la posición aproximada (o la ciudad fijada por la
  familia); las noticias, a los RSS de El Mundo, ABC y Europa Press y, si hay ciudad, a una búsqueda
  de Google News (`news.google.com/rss/search`) para los titulares de la zona. Solo se envían esos
  datos, no analítica.
- LLAMAR no marca nunca sola: abre el marcador del móvil con el número puesto (también el 112), para
  que el mayor confirme la llamada.
- Modo tranquilo: solo cambia el tono de llamada del móvil (no toca el modo No molestar ni las
  alarmas del sistema). Si falta `ACCESS_NOTIFICATION_POLICY`, no se silencia nada y el panel lo dice.
  Durante la ventana, los avisos se ven pero no suenan ni hablan; la voz sí responde si el mayor pulsa
  OÍR o REPETIR.
- Filtro de llamadas: la llamada bloqueada no se rechaza, se silencia (quien llama oye tono y cuelga),
  no se avisa al mayor y queda en el registro del teléfono. La agenda de Familia, los números extra y
  el 112 siempre pasan. En Android 9 o anterior este filtro no está disponible y el panel lo explica.
- La letra Atkinson Hyperlegible Next viene del proyecto AbueloOS con licencia SIL OFL 1.1; el texto
  completo está en `app/src/main/res/raw/ofl_atkinson_hyperlegible_next.txt`.
- La app no envía la ubicación a nadie por su cuenta: AQUÍ ESTOY rellena un SMS que el mayor revisa y
  envía desde su app de mensajes.

## Roadmap (realista)

- Estabilización técnica base: completada.
- Cierre de flujos internos del launcher (sin saltos externos innecesarios): completado en esta iteración.
- Experiencia del ayudante (pantalla propia, voz repetible y silenciable, confirmación en contexto):
  completada en esta iteración.
- PREGUNTAR por voz con respuestas habladas (hora, fecha, tiempo, noticias, avisos, ubicación,
  llamar, radio): completada en esta iteración.
- Paridad con AbueloOS en el móvil del mayor (tiempo, noticias, radio, ubicación, linterna): completada
  en esta iteración.
- Cámara con lupa y linterna dentro de la cámara: completada en esta iteración.
- Palabra secreta del cuidador como alternativa al PIN: completada en esta iteración.
- LLAMAR con contactos por papel (hija, hijo, cuidador, médico, vecino), 112 y marcador, y voz que
  entiende «llama a mi hija»: completado en esta iteración.
- Ciudad del tiempo configurable por la familia y noticias de la zona: completado en esta iteración.
- AQUÍ ESTOY con posición GPS de ahora (no solo la última guardada) y aviso honesto si el GPS está
  apagado: completado en esta iteración.
- Plan del día ordenado por horas en el AYUDANTE, con citas de un solo día y edición desde el propio
  AYUDANTE (con PIN): completado en esta iteración.
- EMERGENCIA explicada en la app y en la documentación, con PARAR en la notificación del 112:
  completado en esta iteración.
- Entorno de compilación estable (JDK 21 completo y SDK fuera de `/tmp`) con `scripts/build.sh`,
  documentado en [docs/BUILD.md](docs/BUILD.md): completado en esta iteración.
- Silencio automático programado (misa, médico): completado en esta iteración (Modo tranquilo, con
  ventanas por día y hora y vuelta al sonido anterior).
- Bloqueo de llamadas de desconocidos (`CallScreeningService` + rol del sistema): completado en esta
  iteración.
- Tests de instrumentación de PREGUNTAR, de la radio y de la cámara (arranque/parada): pendiente.

## Licencia

Apache 2.0. Ver [LICENSE](LICENSE).
