#!/bin/sh
# Runs one of the client applications (InteractiveConsole, Sender or Receiver).
#
# Usage: scripts/run-client.sh <Program> <clientName> <registryHost> <registryPort>
set -e

ROOT_DIR="$(cd "$(dirname "$0")/.." && pwd)"
LIB_DIR="$ROOT_DIR/client/build/install/client/lib"

if [ $# -eq 0 ]; then
  echo "usage: $0 <InteractiveConsole|Sender|Receiver> <clientName> <registryHost> <registryPort>" >&2
  exit 1
fi
if [ ! -d "$LIB_DIR" ]; then
  echo "error: $LIB_DIR not found. Build first with: ./gradlew installDist" >&2
  exit 1
fi

PROGRAM="$1"
shift
exec java -cp "$LIB_DIR/*" "messaging.apps.$PROGRAM" "$@"
