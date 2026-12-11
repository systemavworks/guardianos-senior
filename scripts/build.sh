#!/usr/bin/env bash
#
# Compila GuardianOS Senior con un entorno fijo, sin depender de rutas en /tmp.
#
#   scripts/build.sh                       # assembleDebug
#   scripts/build.sh :app:testDebugUnitTest :core:test
#   scripts/build.sh clean :app:assembleDebug
#
# JAVA_HOME y ANDROID_HOME se pueden sobreescribir desde fuera; si no, se usan el JDK 21 del
# sistema y el SDK apuntado por local.properties (o ~/Android/Sdk).
set -euo pipefail
cd "$(dirname "$0")/.."

DEFAULT_JAVA="/usr/lib/jvm/java-21-openjdk-amd64"

# Los paquetes openjdk-21 de Debian/Ubuntu son solo JRE (sin javac ni jlink), y Gradle necesita
# jlink para Android. Se busca un JDK completo en este orden.
pick_jdk() {
    local candidate
    for candidate in "${GUARDIANOS_JDK:-}" "$HOME/jdk21" "$HOME/jdk" "$DEFAULT_JAVA"; do
        if [[ -n "$candidate" && -x "$candidate/bin/javac" && -x "$candidate/bin/jlink" ]]; then
            echo "$candidate"
            return 0
        fi
    done
    return 1
}

if [[ -z "${JAVA_HOME:-}" ]]; then
    if ! JAVA_HOME="$(pick_jdk)"; then
        echo "No encuentro un JDK 21 completo (con javac y jlink). Define JAVA_HOME o GUARDIANOS_JDK." >&2
        exit 1
    fi
fi
export JAVA_HOME

SDK_DIR="$(sed -n 's/^sdk\.dir=//p' local.properties 2>/dev/null | tail -1)"
export ANDROID_HOME="${ANDROID_HOME:-${SDK_DIR:-$HOME/Android/Sdk}}"
export ANDROID_SDK_ROOT="$ANDROID_HOME"

if [[ ! -d "$ANDROID_HOME/platform-tools" ]]; then
    echo "No encuentro el SDK de Android en $ANDROID_HOME." >&2
    exit 1
fi

if [[ $# -eq 0 ]]; then
    set -- :app:assembleDebug
fi

echo "JAVA_HOME=$JAVA_HOME"
echo "ANDROID_HOME=$ANDROID_HOME"
exec ./gradlew "$@"
