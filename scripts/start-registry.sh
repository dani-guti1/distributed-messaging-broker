#!/bin/sh
# Starts the RMI registry on the given port (default 1099).
#
# The registry must be able to load the remote interfaces (common.jar):
# when the broker binds itself, the registry deserializes its stub, and that
# stub implements messaging.protocol.MessageServer.
set -e

PORT="${1:-1099}"
ROOT_DIR="$(cd "$(dirname "$0")/.." && pwd)"
COMMON_JAR="$ROOT_DIR/common/build/libs/common.jar"

if [ ! -f "$COMMON_JAR" ]; then
  echo "error: $COMMON_JAR not found. Build first with: ./gradlew installDist" >&2
  exit 1
fi
if ss -tnl | grep -q ":$PORT "; then
  echo "error: port $PORT is already in use" >&2
  exit 1
fi

CLASSPATH="$COMMON_JAR" exec rmiregistry "$PORT"
