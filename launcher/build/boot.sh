#!/bin/bash
# Builds hollow-boot.jar: boot.sh <javac> <fabric-loader.jar> <output folder>
set -e
cd "$(dirname "$0")/../boot"; T=$(mktemp -d)
"$1" --release 8 -nowarn -Xlint:-options -cp "$2" -d "$T" dev/hollow/boot/*.java
mkdir -p "$3"
"$(dirname "$1")/jar" --create --file "$3/hollow-boot.jar" --date=2026-01-01T00:00:00Z -C "$T" .
rm -rf "$T"; ls -la "$3/hollow-boot.jar"
