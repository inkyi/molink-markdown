#!/usr/bin/env bash
set -euo pipefail

python3 scripts/test-check-central.py
./gradlew \
  checkKotlinAbi \
  :editor-core:testAndroidHostTest \
  :editor-markdown:testAndroidHostTest \
  :editor-compose:testAndroidHostTest \
  :editor-core:jvmTest \
  :editor-markdown:jvmTest \
  :editor-compose:jvmTest \
  :sample:shared:jvmTest \
  :sample:desktopApp:test \
  :sample:androidApp:assembleDebugAndroidTest \
  :sample:androidApp:assembleDebug \
  :sample:webApp:compileKotlinJs \
  :sample:webApp:compileKotlinWasmJs \
  :sample:webApp:jsBrowserDevelopmentWebpack \
  :sample:webApp:wasmJsBrowserDevelopmentWebpack
