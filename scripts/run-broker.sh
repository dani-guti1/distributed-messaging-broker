#!/bin/sh
# Starts the broker and registers it as "MessageBroker" in the RMI registry running on
# this machine at the given port.
#
# Usage: scripts/run-broker.sh <registryPort>
set -e

ROOT_DIR="$(cd "$(dirname "$0")/.." && pwd)"
LIB_DIR="$ROOT_DIR/broker/build/install/broker/lib"

if [ ! -d "$LIB_DIR" ]; then
  echo "error: $LIB_DIR not found. Build first with: ./gradlew installDist" >&2
  exit 1
fi

exec java -cp "$LIB_DIR/*" messaging.broker.Broker "$@"
