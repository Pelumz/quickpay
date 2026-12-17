#!/usr/bin/env bash
cd "$(dirname "$0")/../data/logs" 2>/dev/null || exit 0
for f in *.pid; do kill "$(cat "$f")" 2>/dev/null || true; rm -f "$f"; done
echo stopped
