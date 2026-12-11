# GuardianOS Senior Architecture

## 1. Objetivo

GuardianOS Senior es un launcher Android asistencial para personas mayores, con enfoque local-first, accesibilidad y flujos simplificados.

## 2. Capas del sistema

### 2.1 UI Layer

Ubicación principal: app/src/main/java/es/guardianos/senior/ui

Responsabilidades:
- Renderizado Compose de launcher y pantallas asistenciales.
- Actividades de entrada y navegación local.
- Flujo senior principal y acceso oculto de mantenimiento.

Componentes relevantes:
- MainActivity: host principal del launcher.
- HomeScreen (ui/scenes): acciones PREGUNTAR, MÁS COSAS, LLAMAR, FOTOS, WHATSAPP, AYUDANTE,
  EMERGENCIA. Las reglas de "qué toca hoy" (día activo, confirmación, siguiente aviso) viven en
  HomeContext.kt y las comparten la Home y el ayudante.
- AskActivity + AskScreen: PREGUNTAR por voz. Usa el reconocedor del sistema (es-ES), interpreta la
  frase con `core/voice/VoiceCommands` y responde con TTS; si no entiende, lo dice. Para llamar
  enseña un botón verde en vez de marcar sola (evita llamadas por una frase mal oída).
- MoreActivity + MoreScreen: tiempo, noticias, radio, ubicación, linterna y cámara con lupa. La tarjeta
  CÁMARA solo aparece si `PackageManager.FEATURE_CAMERA_ANY` está disponible.
- CallActivity + CallScreen: LLAMAR. Ordena los contactos por papel (`core/contacts`), con el
  cuidador principal primero, 112 siempre visible y marcador libre. Solo abre el marcador: nunca
  marca sola.
- CameraActivity + CameraScreen (CameraX `Preview`): lupa de 1x a 5x con ACERCAR/ALEJAR, vuelta a 1x
  y LUZ si hay linterna. Pide `CAMERA` en la propia pantalla, no captura ni guarda nada y libera la
  cámara al salir (`DisposableEffect`).
- WeatherActivity/NewsActivity/RadioActivity/WhereAmIActivity con sus screens: una idea por pantalla,
  texto grande, OÍR y estados honestos de error/permiso. EL TIEMPO y NOTICIAS usan la ciudad que fija
  la familia (y si no hay, el GPS); AQUÍ ESTOY pide una posición de ahora.
- SeniorScreenScaffold (ui/components): cabecera común (VOLVER + título) con padding `safeDrawing`.
- HelperActivity + HelperScreen: ayudante conversacional local. Enseña el plan completo del día
  ordenado por horas (hecho y pendiente), permite confirmarlo, repetir la voz, consultar la hora,
  abrir LLAMAR o el panel de avisos (con PIN) y explica para qué sirve EMERGENCIA. La preferencia de
  voz (`voice_enabled`) se guarda en DataStore. Si la familia ha programado un rato de silencio y se
  está cumpliendo, aparece una tarjeta «Móvil en silencio hasta las HH:MM» con el nombre del rato.
- PhotoGalleryActivity + PhotoGalleryScreen: galería interna.
- SafeInboxActivity + SafeInboxScreen: bandeja simplificada de mensajes.
- ReminderPromptActivity: confirmación asistida de tareas, con cuenta atrás, repetición en voz alta
  y botones con el mismo "press guard" que la Home.
- CaregiverSettingsActivity: panel de mantenimiento/cuidado protegido por PIN o palabra secreta. En
  Ajustes se configuran los ratos del modo tranquilo y en Familia el filtro de llamadas (permiso de
  filtrado, lista blanca extra y última llamada bloqueada).

### 2.2 Domain/Service Layer

Ubicación principal: app/src/main/java/es/guardianos/senior/service

Responsabilidades:
- Orquestación de recordatorios y alertas.
- Detección de caídas y emergencia.
- TTS y notificaciones ruidosas.
- Radio en segundo plano, linterna y ubicación.
- Escalado a cuidador en eventos críticos.

Componentes relevantes:
- MemoryReminderWorker: ciclo periódico de recordatorios y digest de compra; programa alarmas exactas
  para avisos recurrentes y para citas de un solo día (`onDate`).
- ReminderCoordinator: coordinación de confirmación, snooze y escalado.
- QuietHoursManager: aplica las ventanas del modo tranquilo (tono en silencio y vuelta al modo
  anterior), consulta `isQuietNow` para que los avisos no hablen y programa la siguiente frontera con
  `AlarmScheduler`. Sin `ACCESS_NOTIFICATION_POLICY` no toca el sonido y lo dice en el panel.
- QuietTickReceiver: recibe la alarma de frontera, los cambios de hora y los cambios de zona horaria,
  y vuelve a sincronizar el modo tranquilo. `BootReceiver` y `MainActivity` hacen lo mismo al
  arrancar y al abrir la app.
- CallGuardService (`CallScreeningService`, rol `ROLE_CALL_SCREENING`): consulta `CallGuardCenter`,
  silencia la llamada desconocida (sin rechazarla, sin avisar al mayor y dejándola en el registro) y
  anota la última llamada bloqueada. `CallGuardCenter` compone la lista blanca (agenda de Familia,
  números extra y 112) y gestiona el permiso de filtrado.
- FallDetectionService: servicio foreground de detección de impacto; avisa en voz alta, ofrece PARAR
  en la notificación fija y, tras 10 segundos sin cancelar, abre el 112.
- LoudNotificationHelper: canal/alertas críticas.
- CompanionSpeaker: voz TTS local.
- CaregiverNotifier: envío SMS de aviso.
- ReminderBroadcastReceiver y BootReceiver: arranque y disparadores.
- RadioPlayer / RadioService: reproducción con foco de audio y servicio foreground `mediaPlayback`;
  el estado inicial es `Idle` para no cerrar el servicio antes de `startForeground`.
- Flashlight: linterna con CameraManager, sin abrir la cámara.
- PlaceLocator: posición de ahora (GPS/red con 12 s de espera) y, si no llega, última conocida;
  Geocoder para la dirección. Expone `fresh` y el margen para no mentir al mayor.

### 2.3 Data Layer

Ubicación principal: app/src/main/java/es/guardianos/senior/data

Responsabilidades:
- Persistencia local de recordatorios, mensajes, cuidadores, auditoría y compra.
- Configuración ligera mediante DataStore.

Componentes relevantes:
- SeniorDatabase (Room) + DAOs.
- Entidades: ReminderEntity (con `onDate` para citas de un solo día), MessageEntity,
  CaregiverEntity (con `relation` para LLAMAR), ShoppingItemEntity, AuditLogEntity.
- Migración 2 → 3 con `ALTER TABLE` (papel del contacto y fecha única); `fallbackToDestructiveMigration`
  queda solo como red de seguridad para bases antiguas o rotas.
- PreferencesManager (DataStore): preferencias, PIN y palabra secreta (ambos como hash con sal), la
  ciudad elegida para el tiempo (`WeatherPlace`), las ventanas del modo tranquilo (`QuietConfig`) y el
  filtro de llamadas (`CallGuardConfig`, última llamada bloqueada).
- ViewModels: MessageViewModel, CaregiverViewModel.
- WeatherClient: MET Norway (`api.met.no`) con User-Agent propio; agrupa días con `DailyForecast` y
  usa la ciudad configurada (o la última posición del móvil) sin tocar el GPS si hay ciudad.
- PlaceSearch: nombre de ciudad → coordenadas con el Geocoder del móvil (panel de la familia).
- NewsClient: RSS de El Mundo, ABC y Europa Press; si hay ciudad, añade delante los titulares de la
  zona (Google News por búsqueda) y tolera fallos parciales.
- RadioStations: lista corta de emisoras con enlaces comprobados.
- Reglas puras en `core`: `QuietSchedule` (ventanas del modo tranquilo, cruce de medianoche y próximo
  cambio) y `CallGuard` (normalización de números, llamadas ocultas y decisión de bloquear), con tests
  JVM.

### 2.4 Integration Layer

Ubicación principal: app/src/main/java/es/guardianos/senior/integration

Responsabilidades:
- Integración con notificaciones de WhatsApp.
- Exportación local de auditoría CSV.

Componentes relevantes:
- WhatsAppSafeMonitor: NotificationListenerService.
- AuditIntegration: exportActivityLog y shareAuditFile.

## 3. Flujo principal de usuario (Senior)

1. MainActivity inicia HomeScreen.
2. HomeScreen ofrece accesos rápidos grandes (con press guard de 90 ms; la emergencia pide 500 ms
   y muestra una barra de progreso mientras se mantiene el dedo).
3. LLAMAR abre CallActivity: contactos por papel (hija, hijo, cuidador, médico, vecino), 112 y
   marcador libre. Siempre se abre el marcador, nunca se marca sola.
4. AYUDANTE abre HelperActivity: enseña el plan del día ordenado por horas, lo resume en voz alta y
   deja confirmarlo con un toque largo. Si el mayor silencia la voz, la elección se recuerda.
5. Recordatorios programados se ejecutan por WorkManager y AlarmManager; ReminderPromptActivity
   permite confirmar, posponer o repetir el aviso en voz alta.
6. Si no hay confirmación, se incrementa missedCount y puede escalar por SMS.
7. EMERGENCIA (pulsación mantenida) activa la vigilancia de caídas; si hay golpe, avisa, espera 10 s
   con opción de PARAR y después abre el 112.
8. Modo tranquilo: en las ventanas que fija la familia, el móvil se pone en silencio; la alarma de
   frontera, los cambios de hora y el arranque recalculan el estado, y al terminar vuelve el tono que
   había antes. Los avisos de ese rato aparecen en pantalla sin sonido ni voz.
9. Filtro de llamadas: el sistema consulta `CallGuardService` antes de sonar. Los teléfonos de Familia,
   los números extra y el 112 pasan; un desconocido se silencia sin molestar al mayor y queda anotado
   en el panel de la familia.

## 4. Navegación y entradas

- Launcher principal: MainActivity con intent MAIN/HOME.
- Acceso de mantenimiento: pulsación larga en el título de Home.
- Navegación interna por Activities (sin dependencia de navegador ni cloud).

## 5. Persistencia y consistencia

- Room centraliza datos asistenciales críticos (versión 3 del esquema).
- DataStore guarda configuración operativa ligera (incluida la ciudad del tiempo).
- Migración 2 → 3 explícita: añade `caregivers.relation` y `reminders.onDate` con `ALTER TABLE`, sin
  destruir recordatorios ni contactos.
- `fallbackToDestructiveMigration` se mantiene solo como red de seguridad para bases antiguas o rotas;
  cualquier cambio de esquema nuevo debe traer su `Migration`.
- El plan de ejemplo de `SeniorCareManager` solo se siembra cuando la base está vacía (primera
  instalación), para no resucitar contactos borrados por la familia.

## 6. Seguridad y privacidad

- Modelo local-first: sin backend obligatorio para uso base.
- allowBackup desactivado en Manifest.
- Permisos sensibles se solicitan en runtime desde panel de mantenimiento.
- El PIN del panel y la palabra secreta se guardan como PBKDF2-HmacSHA256 (20.000 iteraciones, sal de
  16 bytes) en `core/security`: nunca en claro. La palabra secreta se normaliza (minúsculas, sin
  acentos ni espacios) y comparte contador de fallos y bloqueo con el PIN.
- La cámara no captura imágenes: solo vista previa, sin archivos ni envíos.
- El modo tranquilo necesita `ACCESS_NOTIFICATION_POLICY` y el filtro de llamadas el rol
  `ROLE_CALL_SCREENING`: los dos los concede el usuario desde el panel y la app no hace nada si
  faltan (se dice en pantalla). Ninguno de los dos sale del móvil.

## 7. Build y toolchain

- Android Gradle Plugin: 8.7.3
- Gradle Wrapper: 8.9
- Kotlin: 2.0.21
- Compile/Target SDK: 35
- Min SDK: 26
- JDK: 21 completo (`javac` + `jlink`); lo resuelve `scripts/build.sh` (ver `docs/BUILD.md`).
- Cámara: CameraX 1.4.0 (`camera-core`, `camera-camera2`, `camera-lifecycle`, `camera-view`).

## 8. Decisiones arquitectónicas actuales

- Prioridad a robustez de flujos senior sobre complejidad funcional.
- Cierre de flujos internos (fotos e inbox seguros dentro de la app).
- Separación clara por capas ui/service/data/integration.

## 9. Deuda técnica identificada

- Nuevos cambios de esquema Room deben traer `Migration` explícita (la 2 → 3 ya está resuelta).
- Reducir APIs deprecadas en notificaciones, SMS, Geocoder síncrono y audio routing.
- Consolidar aún más la navegación hacia un único patrón (si aplica).
- Tests de instrumentación para LLAMAR, PREGUNTAR, radio y cámara (arranque/parada).
