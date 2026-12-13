# Changelog

Todas las mejoras relevantes del proyecto se documentan aquí.

## [Unreleased]

### Added
- Emergencia de verdad (`EmergencyActivity` + `EmergencyDispatcher`): el botón rojo ya no se queda en
  encender la vigilancia. Pide ayuda con 15 segundos para arrepentirse, avisa a la familia por SMS
  (con enlace a la ubicación) y marca el 112. El 112 no llegaba a marcarse nunca porque `startActivity`
  desde un servicio se descarta desde Android 10; ahora lo abre una actividad a pantalla completa,
  también con el móvil bloqueado.
- `CaregiverEntity.notifyFallDetection` se usa por fin: casilla «Avisar en emergencias (SMS)» por
  contacto en la pestaña Familia, y el panel dice a quién se avisaría o que no hay nadie marcado.
- La vigilancia de caídas no se apaga al avisar (enfriamiento de 60 s para no repetir con cada
  bache), vuelve sola tras reiniciar el móvil, y el botón de inicio deja de mentir: su estado sale de
  las preferencias. El aviso permanente ofrece ESTOY BIEN (parar el aviso) y DEJAR DE VIGILAR.
- Cada emergencia queda en `audit_logs` (a quién se avisó, si el SMS salió y si el 112 se abrió), que
  la familia puede exportar desde el panel.
- Reglas puras nuevas en `core`: `EmergencyEscalation` (a quién se avisa, ruta al 112 según permisos y
  textos honestos con o sin ubicación) con 14 tests JVM (112 en `core` en total).
- 4 tests de UI de la pantalla de emergencia (Compose) y 3 de instrumentación del plan de aviso.
- Modo tranquilo («silencio automático»): ventanas con nombre, días y horas —también de un día para
  otro, como de 23:00 a 08:00— que ponen el móvil en silencio y devuelven el tono que había al
  terminar. Se configuran en el panel (Ajustes), se aplican con una alarma exacta más los cambios de
  hora y zona horaria, y se ven en el AYUDANTE («Móvil en silencio hasta las 12:30»). Sin
  `ACCESS_NOTIFICATION_POLICY` no se toca el sonido y el panel lo explica.
- Filtro de llamadas de desconocidos (`CallGuardService` + `CallGuardCenter`, rol
  `ROLE_CALL_SCREENING`): la agenda de Familia, los números extra y el 112 pasan; un número que nadie
  conoce se silencia sin rechazarse y la familia ve la última llamada bloqueada en el panel. Opción de
  bloquear también los números ocultos. En Android 9 o anterior el panel dice que no está disponible.
- Reglas puras nuevas en `core`: `QuietSchedule` (ventanas, cruce de medianoche, próximo cambio y
  descripciones en castellano) y `CallGuard` (prefijos +34/0034, ocultos y decisión), con 19 tests JVM
  (86 en `core` en total).
- LLAMAR (`CallActivity` + `CallScreen`): agenda de casa con el papel delante (hija, hijo, cuidador,
  médico, vecino, otro), cuidador principal primero, 112 y marcador libre. El orden y las etiquetas
  viven en `core/contacts/ContactDirectory` con tests JVM.
- PREGUNTAR entiende «llama a mi hija» / «llama al médico»: resuelve el papel del contacto
  (`VoiceCommands.parse(..., contactRoles)`) y sigue prefiriendo el nombre si se dice.
- Ciudad del tiempo configurable (`PreferencesManager.WeatherPlace` + `PlaceSearch` con Geocoder):
  la familia la fija en el panel y vale para el tiempo y las noticias; si no hay, se usa el GPS.
- Noticias de la zona: titulares de la ciudad configurada delante de los nacionales (Google News
  RSS por búsqueda), con pestaña MI ZONA / SOLO ESPAÑA.
- AQUÍ ESTOY pide la posición de ahora (`PlaceLocator.current(fresh = true)`, GPS con 12 s), marca si
  es reciente o la última conocida, informa del margen en metros y ofrece activar el GPS si está
  apagado. PREGUNTAR usa la misma posición.
- Citas de un solo día (`ReminderEntity.onDate`): se guardan con la fecha (AAAA-MM-DD), se programan
  para ese día y no se repiten. El panel permite fecha libre o los botones Hoy / Mañana / Quitar.
- El AYUDANTE enseña el plan completo del día ordenado por horas (hecho y pendiente), con botón para
  añadir o cambiar avisos y una tarjeta que explica para qué sirve EMERGENCIA.
- Migración Room 2 → 3 (`ALTER TABLE`) para `caregivers.relation` y `reminders.onDate`, sin perder
  recordatorios ni contactos.
- 12 tests JVM nuevos (7 en `core`: papeles de LLAMAR y voz por papel; 5 en `app`: citas de un día y
  voz de la pantalla LLAMAR).
- PREGUNTAR (`AskActivity` + `AskScreen`): diálogo por voz con el reconocedor del sistema (es-ES) y
  respuestas habladas para hora, fecha, tiempo, noticias, avisos de hoy, ubicación, «llama a
  \<nombre\>» y radio. Si no entiende la frase, lo dice en vez de inventar.
- MÁS COSAS (`MoreActivity`) con EL TIEMPO, NOTICIAS, RADIO, AQUÍ ESTOY, LINTERNA y CÁMARA.
- EL TIEMPO con MET Norway (sin clave) y tres días, con OÍR y reintento.
- NOTICIAS con los RSS de El Mundo, ABC y Europa Press (fuentes mezcladas) y OÍR.
- RADIO en segundo plano (`RadioService`, tipo mediaPlayback) con notificación para PARAR y foco de
  audio; emisoras Cadena SER, LOS40 y Cadena Dial.
- AQUÍ ESTOY con dirección grande y envío por SMS de la posición al familiar.
- Linterna sin abrir la cámara (`Flashlight`).
- Fuente Atkinson Hyperlegible Next (SIL OFL 1.1) en toda la app.
- Lógica pura nueva en `core`: `VoiceCommands` (frases de PREGUNTAR) y `DailyForecast` /
  `WeatherSymbols` (previsión), con 16 tests JVM.
- Pantalla propia del ayudante (`HelperActivity` + `HelperScreen`): saluda, dice cuántos avisos
  quedan hoy, permite confirmarlos con un botón grande, repetir la voz, consultar la hora y llamar
  a la familia.
- Preferencia de voz (`voice_enabled`) en DataStore: el mayor puede silenciar o recuperar la voz y
  se recuerda la próxima vez que abre el ayudante.
- Botón de emergencia con barra de progreso durante la pulsación larga (500 ms) para que se vea
  cuándo va a contar el toque.
- Botón "REPETIR EN VOZ ALTA" en la pantalla de confirmación de recordatorios.
- Cámara con lupa propia (`CameraActivity` + `CameraScreen`, CameraX 1.4.0): ACERCAR y ALEJAR por
  pasos hasta 5 aumentos, LUZ (linterna) cuando el móvil la tiene y vuelta a 1x, con la cámara
  liberada al salir. Se abre desde MÁS COSAS solo si el móvil tiene cámara.
- Palabra secreta de la familia (`SecretWordPolicy`): alternativa al PIN para entrar en el panel.
  Se guarda con PBKDF2 y sal (nunca en claro), ignora mayúsculas, acentos y espacios de más, y
  comparte intentos y bloqueo con el PIN. Se crea, cambia o borra en Ajustes → Palabra secreta.
- `scripts/build.sh` para compilar con un JDK 21 completo y el SDK de `local.properties`, sin
  depender de rutas en `/tmp`.
- `docs/BUILD.md` con el entorno comprobado (JDK 21 Temurin y SDK 35) y los comandos de build y test.
- 7 tests JVM nuevos de `SecretWordPolicy` (60 tests en `core` en total).

### Changed
- Los recordatorios respetan el modo tranquilo: durante una ventana de silencio el aviso aparece en
  pantalla pero no suena (canal `quiet_alerts`) ni se habla; la voz sigue disponible si el mayor pulsa
  OÍR o REPETIR. La notificación de emergencia y la detección de caídas no se silencian nunca.
- El panel de la familia separa las dos funciones nuevas: Modo tranquilo en Ajustes y Llamadas de
  desconocidos en Familia, con el estado real del permiso y de la última llamada bloqueada.
- La Home añade las pastillas PREGUNTAR y MÁS COSAS y reduce el alto de las tarjetas para que
  EMERGENCIA siga viéndose sin desplazar.
- Las pantallas nuevas dibujan bajo el recorte de pantalla (`shortEdges` + `safeDrawing`): se acabó
  la banda negra superior que dejaba Android 11+ con la cámara frontal.
- El botón AYUDANTE ya no abre un recordatorio inventado: trabaja con los avisos reales de la base
  de datos y respeta la confirmación del día.
- Las reglas de "qué toca hoy" (día activo, confirmación, siguiente aviso) se comparten entre la
  Home y el ayudante desde `ui/scenes/HomeContext.kt`.
- La pantalla de confirmación usa los componentes senior (botones grandes con press guard), la
  cuenta atrás se tiñe de rojo en los últimos 30 segundos y el contenido se puede desplazar.
- Se retira de la Home el texto técnico "Mantén pulsado el título para ajustes de mantenimiento";
  el acceso de mantenimiento sigue disponible con la pulsación larga en el título.
- Los textos de la emergencia describen lo que hace el servicio ("vigilancia activa"), sin prometer
  avisos que no se envían.
- Los paquetes `openjdk-21` de Debian/Ubuntu son solo JRE (sin `javac` ni `jlink`): el build usa
  `~/jdk21` (o `GUARDIANOS_JDK`) y avisa con un mensaje claro si no encuentra un JDK completo.
- La tarjeta LLAMAR de la Home abre la lista de contactos (con el papel delante) en vez de marcar
  solo al principal, y el botón LLAMAR del AYUDANTE lleva a la misma pantalla.
- EMERGENCIA se explica en castellano: «Caídas: avisa al 112», aviso hablado al detectar el golpe y
  botón PARAR en la notificación antes de llamar.
- El panel añade los seis tipos de aviso (medicación, comida, cita, higiene, orientación, seguridad)
  con marca del tipo elegido y el papel del contacto en la pestaña Familia.

### Fixed
- El plan de ejemplo se volvía a sembrar en cada arranque: el "Cuidador principal" reaparecía aunque
  la familia lo hubiera borrado y podía quitar el `isPrimary` de otro contacto. Ahora solo se siembra
  en la primera instalación.
- La radio mataba la app con `ForegroundServiceDidNotStartInTimeException`: el servicio se apagaba
  al arrancar (estado inicial "parado") antes de llamar a `startForeground`. Ahora hay estado `Idle`
  explícito y el servicio solo se apaga cuando había radio puesta.
- La voz del ayudante se pierde al abrir la pantalla por primera vez: ahora la frase queda en cola
  hasta que el motor TTS termina de cargar.
- `CompanionSpeaker.speak` admite silencio, corte de locución y repetición (`flush`).
- Textos cortados en botones ("ACTUALIZAR" → "OTRA VEZ", "MÁS COSAS", "DÓNDE ESTOY") y pies de
  tarjeta recortados en radio y linterna.
- Lint sin deuda congelada: desaparece `app/lint-baseline.xml`. Los 9 errores que tenía dentro están
  arreglados de verdad, no silenciados: el permiso de ubicación se maneja en el código
  (`SecurityException` explícita en `PlaceLocator`), los 4 atributos de tema que llegaron después de
  Android 8.0 viven en `values-v27` y `values-v29`, `setSilenceCall` va protegido por versión en
  `CallGuardService` y `android.hardware.telephony` se declara como opcional en el manifiesto.
- La app ya no se esconde en tablets ni Chromebooks sin teléfono: tener permiso de llamada y de SMS
  no exige el hardware de telefonía, y la emergencia cae al marcador del sistema.
- `CallGuardService` habría reventado con `NoSuchMethodError` si el sistema le hubiera consultado una
  llamada en Android 8 u 9: `setSilenceCall` no existe hasta Android 10.
- AQUÍ ESTOY ya no se cae si la familia retira el permiso de ubicación con la app abierta: la llamada
  al GPS captura el `SecurityException` y se usa la última posición conocida, marcada como tal.

### Planned
- Endurecimiento de migraciones Room sin pérdida de datos.
- Revisión de APIs deprecadas (SMS y audio routing).
- Mejora de resiliencia en flujos de permisos denegados.
- FSM cerrada para el diálogo por voz del ayudante (reconocimiento, no solo síntesis).
- Prueba en móvil real del rol de filtrado de llamadas y del modo tranquilo en Android 10, 12 y 14
  (incluido el comportamiento del fabricante con el rol de filtrado).

## [1.0.0] - 2026-05-01

### Added
- Launcher senior con acciones principales: LLAMAR, FOTOS, WHATSAPP, AYUDANTE, EMERGENCIA.
- Acceso oculto de mantenimiento por pulsación larga en título.
- Panel de mantenimiento/cuidado con PIN.
- Gestión de recordatorios con alta, edición y eliminación.
- Gestión de cuidadores con cuidador principal.
- Gestión de lista de compra (pendiente/comprado).
- Integración de voz TTS para el ayudante virtual.
- Pantalla de confirmación de recordatorio con timeout y snooze.
- Escalado por SMS a cuidador ante no confirmación repetida.
- Bandeja segura de mensajes y actividad dedicada.
- Galería interna con actividad dedicada y permisos runtime.
- Worker periódico para recordatorios y digest de compra.
- Receiver de boot y receiver de recordatorios exactos.
- Exportación de actividad local en CSV.
- Wrapper de Gradle propio del repositorio (8.9).

### Changed
- Estabilización de dependencias AndroidX con versiones explícitas.
- Corrección de imports y paquetes para coherencia de arquitectura.
- Cierre de flujos internos del launcher para evitar saltos externos innecesarios.
- Actualización de README al estado real del proyecto.

### Fixed
- Errores de compilación por KSP/dependencias sin versión.
- Errores de recursos de icono en Manifest.
- Errores de compilación Kotlin en PreferencesManager e imports de tema.
- Incoherencias de navegación entre Home y actividades internas.

### Build
- Build verificada con:
  - ./gradlew clean
  - ./gradlew :app:assembleDebug

[Unreleased]: https://github.com/systemavworks/guardianos-senior/compare/v1.0.0...HEAD
[1.0.0]: https://github.com/systemavworks/guardianos-senior/releases/tag/v1.0.0
