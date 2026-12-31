#!/usr/bin/env bash
# 在仓库根目录运行。按目标串行采样，保留原始日志以便复核。
set -euo pipefail
mkdir -p logs
case "${1:-}" in
  desktop)
    MME_PIPELINE=1 ./gradlew :editor-compose:jvmTest --tests '*PipelineBenchmarkTest' --rerun \
      :sample:desktopApp:test --tests '*SceneBenchmarkTest' --rerun --no-parallel --console=plain > logs/benchmark-desktop.log 2>&1
    grep -hE 'PERF |ALLOC ' editor-compose/build/test-results/jvmTest/*PipelineBenchmarkTest.xml \
      sample/desktopApp/build/test-results/test/*SceneBenchmarkTest.xml | sed 's/.*PERF /PERF /'
    ;;
  web)
    ./gradlew -PeditorBench=true :sample:webApp:jsBrowserDevelopmentWebpack \
      :sample:webApp:wasmJsBrowserDevelopmentWebpack > logs/benchmark-web.log 2>&1
    MME_PIPELINE=1 node sample/webApp/check-editor.mjs
    ;;
  soak)
    ./gradlew :sample:desktopApp:editorSoak --console=plain | tee logs/benchmark-soak.log
    ;;
  *) echo 'Usage: bash benchmarks/run.sh desktop|web|soak' >&2; exit 2 ;;
esac
