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
- CameraActivity + CameraScreen (CameraX `Preview`): lupa de 1x a 5x con ACERCAR/ALEJAR, vuelta a 1x
  y LUZ si hay linterna. Pide `CAMERA` en la propia pantalla, no captura ni guarda nada y libera la
  cámara al salir (`DisposableEffect`).
- WeatherActivity/NewsActivity/RadioActivity/WhereAmIActivity con sus screens: una idea por pantalla,
  texto grande, OÍR y estados honestos de error/permiso.
- SeniorScreenScaffold (ui/components): cabecera común (VOLVER + título) con padding `safeDrawing`.
- HelperActivity + HelperScreen: ayudante conversacional local. Resume los avisos reales del día,
  permite confirmarlos, repetir la voz, consultar la hora y llamar a la familia. La preferencia de
  voz (`voice_enabled`) se guarda en DataStore.
- PhotoGalleryActivity + PhotoGalleryScreen: galería interna.
- SafeInboxActivity + SafeInboxScreen: bandeja simplificada de mensajes.
- ReminderPromptActivity: confirmación asistida de tareas, con cuenta atrás, repetición en voz alta
  y botones con el mismo "press guard" que la Home.
- CaregiverSettingsActivity: panel de mantenimiento/cuidado protegido por PIN o palabra secreta.

### 2.2 Domain/Service Layer

Ubicación principal: app/src/main/java/es/guardianos/senior/service

Responsabilidades:
- Orquestación de recordatorios y alertas.
- Detección de caídas y emergencia.
- TTS y notificaciones ruidosas.
- Radio en segundo plano, linterna y ubicación.
- Escalado a cuidador en eventos críticos.

Componentes relevantes:
- MemoryReminderWorker: ciclo periódico de recordatorios y digest de compra.
- ReminderCoordinator: coordinación de confirmación, snooze y escalado.
- FallDetectionService: servicio foreground de detección de impacto.
- LoudNotificationHelper: canal/alertas críticas.
- CompanionSpeaker: voz TTS local.
- CaregiverNotifier: envío SMS de aviso.
- ReminderBroadcastReceiver y BootReceiver: arranque y disparadores.
- RadioPlayer / RadioService: reproducción con foco de audio y servicio foreground `mediaPlayback`;
  el estado inicial es `Idle` para no cerrar el servicio antes de `startForeground`.
- Flashlight: linterna con CameraManager, sin abrir la cámara.
- PlaceLocator: última posición conocida + Geocoder para "¿dónde estoy?".

### 2.3 Data Layer

Ubicación principal: app/src/main/java/es/guardianos/senior/data

Responsabilidades:
- Persistencia local de recordatorios, mensajes, cuidadores, auditoría y compra.
- Configuración ligera mediante DataStore.

Componentes relevantes:
- SeniorDatabase (Room) + DAOs.
- Entidades: ReminderEntity, MessageEntity, CaregiverEntity, ShoppingItemEntity, AuditLogEntity.
- PreferencesManager (DataStore): preferencias, PIN y palabra secreta (ambos como hash con sal).
- ViewModels: MessageViewModel, CaregiverViewModel.
- WeatherClient: MET Norway (`api.met.no`) con User-Agent propio; agrupa días con `DailyForecast`.
- NewsClient: RSS de El Mundo, ABC y Europa Press; mezcla fuentes y tolera fallos parciales.
- RadioStations: lista corta de emisoras con enlaces comprobados.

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
3. AYUDANTE abre HelperActivity: saluda, dice el siguiente aviso y deja confirmarlo con un toque
   largo. Si el mayor silencia la voz, la elección se recuerda para la próxima vez.
4. Recordatorios programados se ejecutan por WorkManager y AlarmManager; ReminderPromptActivity
   permite confirmar, posponer o repetir el aviso en voz alta.
5. Si no hay confirmación, se incrementa missedCount y puede escalar por SMS.

## 4. Navegación y entradas

- Launcher principal: MainActivity con intent MAIN/HOME.
- Acceso de mantenimiento: pulsación larga en el título de Home.
- Navegación interna por Activities (sin dependencia de navegador ni cloud).

## 5. Persistencia y consistencia

- Room centraliza datos asistenciales críticos.
- DataStore guarda configuración operativa ligera.
- Estrategia actual de migración: fallbackToDestructiveMigration.

Nota: fallbackToDestructiveMigration simplifica desarrollo, pero implica pérdida de datos ante cambios de esquema.

## 6. Seguridad y privacidad

- Modelo local-first: sin backend obligatorio para uso base.
- allowBackup desactivado en Manifest.
- Permisos sensibles se solicitan en runtime desde panel de mantenimiento.
- El PIN del panel y la palabra secreta se guardan como PBKDF2-HmacSHA256 (20.000 iteraciones, sal de
  16 bytes) en `core/security`: nunca en claro. La palabra secreta se normaliza (minúsculas, sin
  acentos ni espacios) y comparte contador de fallos y bloqueo con el PIN.
- La cámara no captura imágenes: solo vista previa, sin archivos ni envíos.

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

- Revisar migraciones Room para evitar borrado en upgrades.
- Reducir APIs deprecadas en notificaciones y SMS.
- Consolidar aún más la navegación hacia un único patrón (si aplica).
