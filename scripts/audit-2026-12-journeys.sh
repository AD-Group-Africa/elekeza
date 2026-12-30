#!/usr/bin/env bash
# Journey probes against the dev backend on :8085. All writes land in the
# in-memory H2 database and disappear when the process stops.
set -u
API="http://127.0.0.1:8085/api"
TMP="$(mktemp -d)"; pass=0; fail=0
check() { if [ "$2" = "$3" ]; then echo "PASS  $1 ($3)"; pass=$((pass+1)); else echo "FAIL  $1 (expected $2, got $3)"; fail=$((fail+1)); fi; }
login() { curl -s -o /dev/null -w "%{http_code}" -c "$TMP/$3.jar" -b "$TMP/$3.jar" -X POST "$API/auth/login" -H 'Content-Type: application/json' -d "{\"email\":\"$1\",\"password\":\"$2\"}"; }
csrf()  { curl -s -c "$TMP/$1.jar" -b "$TMP/$1.jar" "$API/auth/csrf" >/dev/null; awk '$6=="XSRF-TOKEN"{print $7}' "$TMP/$1.jar" | tail -1; }
code()  { curl -s -o /dev/null -w "%{http_code}" -b "$TMP/$1.jar" "$API$2"; }

for u in student:student@elekeza.app:student123 teacher:teacher@elekeza.app:teacher123 guardian:parent@elekeza.app:parent123 schooladmin:schooladmin@elekeza.app:schooladmin123 admin:admin@elekeza.app:admin123; do
  IFS=: read -r n e p <<< "$u"; login "$e" "$p" "$n" >/dev/null
done

echo "== Learner journey =="
check "open lesson 1"            200 "$(code student /content/lessons/1)"
check "start quiz for lesson 1"  200 "$(code student /quiz/1/start)"
check "available exams"          200 "$(code student /exams/available)"
check "student analytics"        200 "$(code student /analytics/student)"
check "learner preferences"      200 "$(code student /learner/preferences)"
check "my assignments"           200 "$(code student /assignments/learner/mine)"

echo "== Teacher journey =="
check "assignment list"          200 "$(code teacher /teacher/assignments)"
check "teacher analytics"        200 "$(code teacher /analytics/teacher)"
check "attendance classes"       200 "$(code teacher /attendance/classes)"
check "teacher progress"         200 "$(code teacher /teacher/student/progress)"
check "exams list"               200 "$(code teacher /exams)"

echo "== Guardian journey =="
# The dev seed creates teacher (1), school admin (2), then the learner (3).
WARD=$(curl -s -b "$TMP/guardian.jar" "$API/guardian/wards" | sed -E 's/^\[\{"id":([0-9]+).*/\1/')
check "ward detail"              200 "$(code guardian /guardian/wards/$WARD)"
check "ward digest"              200 "$(code guardian /guardian/wards/$WARD/digest)"
check "guardian reports"         200 "$(code guardian /guardian/reports)"
check "guardian schedule"        200 "$(code guardian /guardian/schedule)"
check "guardian analytics"       200 "$(code guardian /analytics/guardian)"

echo "== School admin journey =="
check "admin analytics"          200 "$(code schooladmin /analytics/admin)"
check "admin overview (platform ADMIN only)" 403 "$(code schooladmin /analytics/admin/overview)"
check "attendance summary"       200 "$(code schooladmin /attendance/summary)"
check "class list"               200 "$(code schooladmin /attendance/classes)"

echo "== Platform admin =="
check "institution list"         200 "$(code admin /institutions)"
check "audit log"                200 "$(code admin /admin/audit)"

echo "== Writes (in-memory H2) =="
SUFFIX="$(date +%s)"
TOKEN=$(csrf schooladmin)
STAFF=$(curl -s -w '\n%{http_code}' -b "$TMP/schooladmin.jar" -H "X-XSRF-TOKEN: $TOKEN" -H 'Content-Type: application/json' \
  -X POST "$API/institutions/1/staff" -d "{\"email\":\"teacher.demo.$SUFFIX@example.com\",\"name\":\"Demo Teacher\",\"role\":\"TEACHER\"}")
check "create teacher" 201 "$(echo "$STAFF" | tail -1)"
echo "tempPassword returned: $(echo "$STAFF" | sed '$d' | grep -o '"tempPassword":"[^"]*"' | head -1 | cut -c1-18)..."

TOKEN=$(csrf admin)
REG=$(curl -s -w '\n%{http_code}' -b "$TMP/admin.jar" -H "X-XSRF-TOKEN: $TOKEN" -H 'Content-Type: application/json' \
  -X POST "$API/institutions/register" -d "{\"name\":\"Synthetic Demo School $SUFFIX\",\"adminEmail\":\"principal.demo.$SUFFIX@example.com\",\"adminFirstName\":\"Demo\",\"adminLastName\":\"Principal\",\"adminPassword\":\"DemoPass123\"}")
check "school registration" 201 "$(echo "$REG" | tail -1)"

check "new school admin login" 200 "$(login "principal.demo.$SUFFIX@example.com" DemoPass123 newschool)"

rm -rf "$TMP"; echo "---- pass=$pass fail=$fail ----"; [ "$fail" -eq 0 ]
