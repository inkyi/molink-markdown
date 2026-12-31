#!/usr/bin/env bash
set -euo pipefail

# 详细日志和截图只写入本地。一个目标失败时仍继续验证另一个目标。
mkdir -p logs
status=0
for target in js wasmJs; do
  if node sample/webApp/check-editor.mjs "$target" > "logs/browser-$target.log" 2>&1; then
    echo "$target passed"
  else
    echo "$target failed (logs/browser-$target.log)"
    status=1
  fi
done
exit "$status"
