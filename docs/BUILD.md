# Compilar GuardianOS Senior

Entorno con el que se ha compilado y probado esta versión (11 de diciembre de 2026):

| Pieza | Versión / ruta usada |
| --- | --- |
| JDK | Temurin 21.0.13.1 (`~/jdk21`, **completo**: con `javac` y `jlink`) |
| Android SDK | Platform 35 + build-tools 35 (`~/Android/Sdk`) |
| Gradle | Wrapper 8.9 del repositorio (`./gradlew`) |
| AGP / Kotlin | 8.7.3 / 2.0.21 |
| Emulador/móvil de pruebas | OPPO CPH2135, Android 12 (SDK 31), 720×1600 |

## Por qué hace falta un JDK completo

Gradle transforma `core-for-system-modules.jar` con `jlink` para compilar código Java con
`compileSdk 35`. Los paquetes `openjdk-21-jdk` de Debian/Ubuntu instalan un JRE sin `javac` ni
`jlink`, y el build falla con:

```text
> Failed to transform core-for-system-modules.jar ...
  > jlink executable /usr/lib/jvm/java-21-openjdk-amd64/bin/jlink does not exist.
```

Solución: tener un JDK 21 completo (Temurin, Oracle, Zulu…) en `~/jdk21`, `~/jdk` o donde diga
`GUARDIANOS_JDK`.

## Script de build

`scripts/build.sh` fija el entorno para no depender de variables del terminal ni de rutas en `/tmp`:

```bash
# Compilar el APK de depuración (por defecto)
scripts/build.sh

# Pruebas JVM de la app y del módulo core
scripts/build.sh :app:testDebugUnitTest :core:test

# Limpiar y recompilar
scripts/build.sh clean :app:assembleDebug
```

Qué hace:

1. Entra en la raíz del repositorio.
2. Busca un JDK 21 con `javac` y `jlink` en `GUARDIANOS_JDK`, `~/jdk21`, `~/jdk` y el JDK del
   sistema, en ese orden, y lo exporta como `JAVA_HOME`.
3. Lee `sdk.dir` de `local.properties` y lo exporta como `ANDROID_HOME` / `ANDROID_SDK_ROOT`
   (si no hay `local.properties`, usa `~/Android/Sdk`).
4. Lanza `./gradlew` con los argumentos recibidos.

Se puede sobreescribir cualquier ruta desde fuera:

```bash
JAVA_HOME=/opt/jdk-21 ANDROID_HOME=/opt/android-sdk scripts/build.sh :app:assembleDebug
```

## Salida esperada

```text
BUILD SUCCESSFUL
app/build/outputs/apk/debug/app-debug.apk   (~13 MB, 13.619.837 bytes)
```

Resultados de la última ejecución completa:

- `:app:assembleDebug` → APK generado.
- `:app:testDebugUnitTest` → 8 tests, 0 fallos.
- `:core:test` → 60 tests en 7 clases, 0 fallos.

Los informes quedan en `app/build/reports/tests/` y `core/build/reports/tests/`.

## Problemas conocidos

- **`SDK location not found`**: falta `local.properties` o `ANDROID_HOME`. El archivo no se sube al
  repositorio; crea uno con `sdk.dir=/home/<usuario>/Android/Sdk`.
- **Permisos en el móvil de pruebas**: `adb shell pm grant` está restringido en algunos fabricantes
  (OPPO/ColorOS). Los permisos de micrófono y ubicación se prueban aceptando el diálogo del sistema,
  que es el flujo real del mayor.
- **Cámara en emulador**: el emulador solo trae cámara virtual; para probar la lupa y la linterna
  hace falta un móvil real.
