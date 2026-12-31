#!/usr/bin/env bash
set -euo pipefail

./gradlew -Dmaven.repo.local="$PWD/build/maven-local" publishToMavenLocal
python3 scripts/check-publications.py
./gradlew -p scripts/publication-test test --tests '*FileStoreTest'
