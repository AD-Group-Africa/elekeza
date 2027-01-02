#!/usr/bin/env bash
# Live end-to-end AI round trip against a dev backend on :8085 backed by a
# running AI service with a real provider key (AI_CLIENT_TYPE=real).
# Synthetic data only; the H2 dev database is discarded when the backend stops.
set -u
API="${API:-http://127.0.0.1:8085/api}"
TMP="$(mktemp -d)"
trap 'rm -rf "$TMP"' EXIT
pass=0; fail=0
check() { if [ "$2" = "$3" ]; then echo "PASS  $1 ($3)"; pass=$((pass+1)); else echo "FAIL  $1 (expected $2, got $3)"; fail=$((fail+1)); fi; }

login() {
  curl -s -o /dev/null -w "%{http_code}" -c "$TMP/$3.jar" -b "$TMP/$3.jar" \
    -X POST "$API/auth/login" -H 'Content-Type: application/json' \
    -d "{\"email\":\"$1\",\"password\":\"$2\"}"
}
csrf() {
  curl -s -c "$TMP/$1.jar" -b "$TMP/$1.jar" "$API/auth/csrf" >/dev/null
  awk '$6=="XSRF-TOKEN"{print $7}' "$TMP/$1.jar" | tail -1
}
code() { curl -s -o /dev/null -w "%{http_code}" -b "$TMP/$1.jar" "$API$2"; }

check "teacher login" 200 "$(login teacher@elekeza.app teacher123 teacher)"
check "student login" 200 "$(login student@elekeza.app student123 student)"
check "guardian login" 200 "$(login parent@elekeza.app parent123 guardian)"
check "platform admin login" 200 "$(login admin@elekeza.app admin123 admin)"

TTOKEN="$(csrf teacher)"
UPLOAD_CODE=$(curl -s -o "$TMP/upload.json" -w "%{http_code}" -b "$TMP/teacher.jar" \
  -H "X-XSRF-TOKEN: $TTOKEN" -H 'Content-Type: application/json' \
  -X POST "$API/content/upload/text" \
  -d '{"title":"Final Live AI Water Cycle","text":"The water cycle describes how water moves through the Earth. Water evaporates from oceans, lakes and rivers when heated by the sun. It rises as water vapour, cools and condenses into clouds. When clouds become heavy, precipitation falls as rain."}')
check "teacher real-AI content upload" 200 "$UPLOAD_CODE"
if python - "$TMP/upload.json" <<'PY'
import json, sys
d = json.load(open(sys.argv[1]))
print("upload:", "lessonId=" + str(d.get("lessonId")), "adapted=" + str(d.get("adapted")), "message=" + str(d.get("message")))
assert d.get("adapted") is True, "real AI did not adapt content"
assert d.get("lessonId"), "no lessonId returned"
PY
then echo "PASS  real AI produced adapted lesson + quiz"; pass=$((pass+1)); else echo "FAIL  real AI did not produce adapted lesson + quiz"; fail=$((fail+1)); fi
LESSON_ID=$(python -c 'import json,sys; print(json.load(open(sys.argv[1])).get("lessonId") or 0)' "$TMP/upload.json")

SID=$(curl -s -b "$TMP/teacher.jar" "$API/teacher/students" | python -c 'import json,sys; d=json.load(sys.stdin); m=[s for s in d if s.get("email")=="student@elekeza.app"]; print((m or d)[0]["id"])')
REVIEW_CODE=$(curl -s -o /dev/null -w "%{http_code}" -b "$TMP/teacher.jar" \
  -H "X-XSRF-TOKEN: $TTOKEN" -H 'Content-Type: application/json' -X POST "$API/content/$LESSON_ID/review" -d '{}')
check "teacher marks the lesson as checked" 200 "$REVIEW_CODE"
ASSIGN_CODE=$(curl -s -o "$TMP/assign.json" -w "%{http_code}" -b "$TMP/teacher.jar" \
  -H "X-XSRF-TOKEN: $TTOKEN" -H 'Content-Type: application/json' \
  -X POST "$API/teacher/content/assign" \
  -d "{\"contentId\":$LESSON_ID,\"studentIds\":[$SID]}")
check "teacher assigns real-AI lesson to learner" 200 "$ASSIGN_CODE"

check "learner opens real-AI lesson" 200 "$(code student "/content/lessons/$LESSON_ID")"
curl -s -b "$TMP/student.jar" "$API/tutor/status" > "$TMP/tutor-status.json"
STATUS=$(python -c 'import json,sys; print(str(json.load(open(sys.argv[1])).get("providerConfigured")).lower())' "$TMP/tutor-status.json")
check "tutor reports live provider configured" true "$STATUS"

STOKEN="$(csrf student)"
TUTOR_CODE=$(curl -s -o "$TMP/tutor.json" -w "%{http_code}" -b "$TMP/student.jar" \
  -H "X-XSRF-TOKEN: $STOKEN" -H 'Content-Type: application/json' -X POST "$API/tutor" \
  -d "{\"action\":\"EXPLAIN\",\"lessonId\":$LESSON_ID}")
check "learner tutor call via live provider" 200 "$TUTOR_CODE"
if python - "$TMP/tutor.json" <<'PY'
import json, sys
d = json.load(open(sys.argv[1]))
src = d.get("source")
content = (d.get("content") or "")
print("tutor:", "source=" + str(src), "chars=" + str(len(content)))
assert src == "provider", f"expected provider source, got {src}"
assert content.strip(), "empty tutor reply"
assert "mock" not in content.lower(), "mock reply leaked as provider"
PY
then echo "PASS  tutor reply came from the live provider"; pass=$((pass+1)); else echo "FAIL  tutor reply was not from the live provider"; fail=$((fail+1)); fi

sleep 1
check "teacher reads learner progress" 200 "$(code teacher "/teacher/student/$SID/progress")"
check "teacher progress dashboard" 200 "$(code teacher "/teacher/student/progress")"
check "learner progress dashboard" 200 "$(code student "/progress/dashboard")"
check "guardian analytics" 200 "$(code guardian "/analytics/guardian")"
AUDIT_CODE=$(curl -s -o "$TMP/audit.json" -w "%{http_code}" -b "$TMP/admin.jar" "$API/admin/audit?category=TUTOR&size=50")
check "platform admin audit read" 200 "$AUDIT_CODE"
if python - "$TMP/audit.json" <<'PY'
import json, sys
rows = json.load(open(sys.argv[1]))
actions = [r.get("action") for r in rows]
print("audit actions:", sorted(set(a for a in actions if a)))
assert "TUTOR_EXPLAIN" in actions, "tutor action not recorded in audit log"
PY
then echo "PASS  tutor action recorded in platform audit log"; pass=$((pass+1)); else echo "FAIL  tutor action missing from platform audit log"; fail=$((fail+1)); fi

echo "---- pass=$pass fail=$fail ----"
[ "$fail" -eq 0 ]
