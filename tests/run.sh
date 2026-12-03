#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
out=$(mktemp -d)
trap 'rm -rf "$out"' EXIT
javac -d "$out" app/src/main/java/com/gptkisayol/launcher/LinkPolicy.java tests/LinkPolicyTest.java
java -cp "$out" com.gptkisayol.launcher.LinkPolicyTest
