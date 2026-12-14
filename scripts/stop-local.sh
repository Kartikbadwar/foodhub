#!/usr/bin/env bash
cd "$(dirname "$0")/.."
for f in .pids/*.pid; do
  [ -e "$f" ] || continue
  kill "$(cat "$f")" 2>/dev/null || true
  rm -f "$f"
done
pkill -f 'spring-boot:run' 2>/dev/null || true
echo "Stopped."
