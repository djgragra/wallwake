#!/usr/bin/env bash
# Prova la logica di rilevamento del movimento su fotogrammi sintetici (serve solo Java).
set -euo pipefail
cd "$(dirname "$0")/.."
OUT="$(mktemp -d)"
javac -d "$OUT" app/src/main/java/io/github/djgragra/wallwake/MotionDetector.java tools/MotionDetectorCheck.java
java -cp "$OUT" io.github.djgragra.wallwake.MotionDetectorCheck
