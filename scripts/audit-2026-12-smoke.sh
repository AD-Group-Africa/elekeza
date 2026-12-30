#!/usr/bin/env bash
# Read-only + one in-memory H2 import. Run against the dev backend on :8085.
# Every account here is a dev-seed demo account or the synthetic CSV in demo-data/.
set -u
API="http://127.0.0.1:8085/api"
TMP="$(mktemp -d)"
pass=0; fail=0
check() { # name expected actual
  if [ "$2" = "$3" ]; then echo "PASS  $1 ($3)"; pass=$((pass+1));
  else echo "FAIL  $1 (expected $2, got $3)"; fail=$((fail+1)); fi
}

login() { # email password jar
  curl -s -o /dev/null -w "%{http_code}" -c "$TMP/$3.jar" -b "$TMP/$3.jar" \
    -X POST "$API/auth/login" -H 'Content-Type: application/json' \
    -d "{\"email\":\"$1\",\"password\":\"$2\"}"
}

csrf() { # jar -> token (the endpoint is GET, not POST)
  curl -s -c "$TMP/$1.jar" -b "$TMP/$1.jar" "$API/auth/csrf" >/dev/null
  awk '$6=="XSRF-TOKEN"{print $7}' "$TMP/$1.jar" | tail -1
}

code() { curl -s -o /dev/null -w "%{http_code}" -b "$TMP/$1.jar" "$API$2"; }

echo "== Demo logins =="
check "student login"  200 "$(login student@elekeza.app student123 student)"
check "teacher login"  200 "$(login teacher@elekeza.app teacher123 teacher)"
check "guardian login" 200 "$(login parent@elekeza.app parent123 guardian)"
check "school admin login" 200 "$(login schooladmin@elekeza.app schooladmin123 schooladmin)"
check "README admin@elekeza.app login" 200 "$(login admin@elekeza.app admin123 readmeadmin)"
check "README superadmin@elekeza.app login" 200 "$(login superadmin@elekeza.app superadmin123 superadmin)"

echo "== Role-scoped reads =="
check "student progress dashboard" 200 "$(code student /progress/dashboard)"
check "student tutor status" 200 "$(code student /tutor/status)"
check "teacher students" 200 "$(code teacher /teacher/students)"
check "guardian wards" 200 "$(code guardian /guardian/wards)"
check "school admin roster" 200 "$(code schooladmin /institutions/1/students)"
check "school admin staff" 200 "$(code schooladmin /institutions/1/staff)"

echo "== Authorization =="
check "student denied institution roster" 403 "$(code student /institutions/1/students)"
check "student denied guardian wards" 403 "$(code student /guardian/wards)"
check "guardian denied institution roster" 403 "$(code guardian /institutions/1/students)"
check "teacher denied platform institutions" 403 "$(code teacher /institutions)"
check "anonymous denied student progress" 401 "$(curl -s -o /dev/null -w '%{http_code}' "$API/progress/dashboard")"

echo "== Synthetic CSV import (H2 dev database only) =="
TOKEN="$(csrf schooladmin)"
IMPORT=$(curl -s -w '\n%{http_code}' -b "$TMP/schooladmin.jar" \
  -H "X-XSRF-TOKEN: $TOKEN" \
  -F "file=@demo-data/synthetic-learners.csv" \
  "$API/institutions/1/students/import")
IMP_CODE=$(echo "$IMPORT" | tail -1)
IMP_BODY=$(echo "$IMPORT" | sed '$d')
check "CSV import accepted" 200 "$IMP_CODE"
echo "import result: $(echo "$IMP_BODY" | python -c 'import sys,json; d=json.load(sys.stdin); print("total",d["totalRows"],"ok",d["succeededRows"],"failed",d["failedRows"])' 2>/dev/null)"

echo "== Privacy =="
check "privacy policy" 200 "$(code student /privacy/policy)"
check "own consents" 200 "$(code student /privacy/consent)"

rm -rf "$TMP"
echo "---- pass=$pass fail=$fail ----"
[ "$fail" -eq 0 ]
