#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
for test_file in scripts/test_*.py; do
  echo "Running $test_file"
  python3 -B "$test_file"
done
