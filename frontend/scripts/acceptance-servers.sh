#!/usr/bin/env bash
# Starts (or restarts) one server for the acceptance checks and waits for it.
# Usage: scripts/acceptance-servers.sh backend|website   (from frontend/)
set -euo pipefail

wait_for() {
  for _ in $(seq 1 120); do
    curl -sf -o /dev/null "$1" && return 0
    sleep 2
  done
  tail -60 "$2"
  return 1
}

case "$1" in
  backend)
    if [ -f /tmp/backend.pid ]; then
      old=$(cat /tmp/backend.pid)
      kill "$old"
      while kill -0 "$old" 2>/dev/null; do sleep 1; done
    fi
    nohup java -jar ../backend/build/libs/elekeza-backend-0.0.1-SNAPSHOT.jar \
      --spring.profiles.active=dev --server.port=8090 >>/tmp/backend.log 2>&1 &
    echo $! >/tmp/backend.pid
    wait_for http://localhost:8090/actuator/health /tmp/backend.log
    ;;
  website)
    NEXT_PUBLIC_API_URL=http://localhost:8090 nohup npm start -- -p 3100 >/tmp/website.log 2>&1 &
    wait_for http://localhost:3100/login /tmp/website.log
    ;;
esac
