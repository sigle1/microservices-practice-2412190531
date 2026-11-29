#!/usr/bin/env bash
set -euo pipefail
: "${NACOS_PASSWORD:?Set NACOS_PASSWORD}"
: "${DEMO_USER_PASSWORD:?Set DEMO_USER_PASSWORD}"
env_name="${CONFIG_ENV:-dev}"
case "$env_name" in dev|test) ;; *) echo 'FAIL: CONFIG_ENV must be dev or test' >&2; exit 1;; esac
base="${GATEWAY_URL:-http://localhost:8080}"
nacos="${NACOS_URL:-http://localhost:8848}"
for candidate in python python3; do
  if command -v "$candidate" >/dev/null && [ "$("$candidate" -c 'import sys; print(sys.version_info.major)' 2>/dev/null || true)" = 3 ]; then py="$candidate"; break; fi
done
: "${py:?Python 3 is required}"
tmp="$(mktemp -d)"
changed=0
appointment_changed=0
restore() {
  result=$?
  if [ "$changed" = 1 ]; then
    if ! curl -fsS -X POST "$nacos/nacos/v3/admin/cs/config" --data-urlencode "accessToken=$nacos_token" --data-urlencode "dataId=pet-service-$env_name.properties" --data-urlencode 'groupName=PETCARE_CONFIG' --data-urlencode 'content@-' --data-urlencode 'type=properties' < "$tmp/original" | "$py" -c 'import json,sys; d=json.load(sys.stdin); assert d["code"] == 0 and d["data"] is True'; then
      echo 'FAIL: restore original Nacos configuration manually' >&2
      result=1
    fi
  fi
  if [ "$appointment_changed" = 1 ]; then
    if ! curl -fsS -X POST "$nacos/nacos/v3/admin/cs/config" --data-urlencode "accessToken=$nacos_token" --data-urlencode "dataId=appointment-service-$env_name.properties" --data-urlencode 'groupName=PETCARE_CONFIG' --data-urlencode 'content@-' --data-urlencode 'type=properties' < "$tmp/appointment-original" | "$py" -c 'import json,sys; d=json.load(sys.stdin); assert d["code"] == 0 and d["data"] is True'; then
      echo 'FAIL: restore original appointment configuration manually' >&2; result=1
    fi
  fi
  rm -rf -- "$tmp"
  exit "$result"
}
trap restore EXIT
nacos_token="$(curl -fsS -X POST "$nacos/nacos/v3/auth/user/login" --data-urlencode "username=${NACOS_USERNAME:-nacos}" --data-urlencode "password=$NACOS_PASSWORD" | "$py" -c 'import json,sys; print(json.load(sys.stdin)["accessToken"])')"
"$py" -c 'import json,sys; print(json.dumps({"username":"student","password":sys.argv[1]}))' "$DEMO_USER_PASSWORD" > "$tmp/login"
token="$(curl -fsS -H 'Content-Type: application/json' --data-binary "@$tmp/login" "$base/api/auth/login" | "$py" -c 'import json,sys; print(json.load(sys.stdin)["access_token"])')"
for service in pet-service appointment-service; do
  curl -fsSG "$nacos/nacos/v3/admin/cs/config" --data-urlencode "accessToken=$nacos_token" --data-urlencode "dataId=$service-$env_name.properties" --data-urlencode 'groupName=PETCARE_CONFIG' > "$tmp/$service.json"
done
"$py" -c 'import json,sys; print(json.load(sys.stdin)["data"]["content"],end="")' < "$tmp/pet-service.json" > "$tmp/original"
"$py" -c 'import json,sys; print(json.load(sys.stdin)["data"]["content"],end="")' < "$tmp/appointment-service.json" > "$tmp/appointment-original"
original_notice="$("$py" -c 'import sys; print(next(x.split("=",1)[1].strip() for x in sys.stdin if x.strip().startswith("petcare.pet.notice=")))' < "$tmp/original")"
appointment_notice="$("$py" -c 'import json,sys; s=json.load(sys.stdin)["data"]["content"]; print(next(x.split("=",1)[1].strip() for x in s.splitlines() if x.strip().startswith("petcare.appointment.notice=")))' < "$tmp/appointment-service.json")"
read_notice() { curl -fsS -H "Authorization: Bearer $token" "$base$1" | "$py" -c 'import json,sys; d=json.load(sys.stdin); assert d["environment"] == sys.argv[1]; print(d["notice"])' "$env_name"; }
[ "$(read_notice /api/pets/config)" = "$original_notice" ] || { echo 'FAIL: pet configuration not loaded' >&2; exit 1; }
[ "$(read_notice /api/appointments/config)" = "$appointment_notice" ] || { echo 'FAIL: appointment configuration not loaded' >&2; exit 1; }
echo "PASS: $env_name pet and appointment configuration loaded"
marker="refresh-$(date +%s)"
printf 'petcare.pet.notice=%s\n' "$marker" > "$tmp/new"
changed=1
curl -fsS -X POST "$nacos/nacos/v3/admin/cs/config" --data-urlencode "accessToken=$nacos_token" --data-urlencode "dataId=pet-service-$env_name.properties" --data-urlencode 'groupName=PETCARE_CONFIG' --data-urlencode 'content@-' --data-urlencode 'type=properties' < "$tmp/new" | "$py" -c 'import json,sys; d=json.load(sys.stdin); assert d["code"] == 0 and d["data"] is True'
refreshed=0
for i in $(seq 1 30); do
  if [ "$(read_notice /api/pets/config)" = "$marker" ]; then echo "PASS: dynamic refresh observed ($marker)"; refreshed=1; break; fi
  sleep 1
done
[ "$refreshed" = 1 ] || { echo 'FAIL: refreshed value was not observed within 30 seconds' >&2; exit 1; }
"$py" -c 'import sys; s=sys.stdin.read(); a="petcare.appointment.enabled=true"; b="petcare.appointment.enabled=false"; assert s.count(a)+s.count(b)==1; print(s.replace(b,a),end="")' < "$tmp/appointment-original" > "$tmp/appointment-enabled"
"$py" -c 'import sys; s=sys.stdin.read(); print(s.replace("petcare.appointment.enabled=true","petcare.appointment.enabled=false"),end="")' < "$tmp/appointment-enabled" > "$tmp/appointment-new"
appointment_changed=1
curl -fsS -X POST "$nacos/nacos/v3/admin/cs/config" --data-urlencode "accessToken=$nacos_token" --data-urlencode "dataId=appointment-service-$env_name.properties" --data-urlencode 'groupName=PETCARE_CONFIG' --data-urlencode 'content@-' --data-urlencode 'type=properties' < "$tmp/appointment-enabled" | "$py" -c 'import json,sys; d=json.load(sys.stdin); assert d["code"] == 0 and d["data"] is True'
enabled=0
for i in $(seq 1 30); do
  if curl -fsS -H "Authorization: Bearer $token" "$base/api/appointments/config" | "$py" -c 'import json,sys; sys.exit(0 if json.load(sys.stdin)["appointmentEnabled"] is True else 1)'; then enabled=1; break; fi
  sleep 1
done
[ "$enabled" = 1 ] || { echo 'FAIL: appointment did not refresh to enabled' >&2; exit 1; }
curl -fsS -X POST "$nacos/nacos/v3/admin/cs/config" --data-urlencode "accessToken=$nacos_token" --data-urlencode "dataId=appointment-service-$env_name.properties" --data-urlencode 'groupName=PETCARE_CONFIG' --data-urlencode 'content@-' --data-urlencode 'type=properties' < "$tmp/appointment-new" | "$py" -c 'import json,sys; d=json.load(sys.stdin); assert d["code"] == 0 and d["data"] is True'
disabled=0
for i in $(seq 1 30); do
  status="$(curl -sS -o "$tmp/response.json" -w '%{http_code}' -H "Authorization: Bearer $token" -H 'Content-Type: application/json' -d '{"petId":9223372036854775807,"appointmentTime":"2030-01-01T10:00:00","reason":"config test"}' "$base/api/appointments")"
  if [ "$status" = 503 ] && "$py" -c 'import json,sys; sys.exit(0 if json.load(sys.stdin.buffer).get("detail") == "\u9884\u7ea6\u670d\u52a1\u6682\u65f6\u5173\u95ed" else 1)' < "$tmp/response.json"; then disabled=1; break; fi
  sleep 1
done
[ "$disabled" = 1 ] || { echo 'FAIL: appointment switch did not take effect' >&2; exit 1; }
echo 'PASS: disabled appointment rejected with 503 without restart'
