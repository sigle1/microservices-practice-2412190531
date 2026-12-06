#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
: "${DEMO_USER_PASSWORD:?Set DEMO_USER_PASSWORD from your local .env}"
base="${GATEWAY_URL:-http://localhost:8080}"
login=$(python -c 'import json,sys;print(json.dumps({"username":"student","password":sys.argv[1]}))' "$DEMO_USER_PASSWORD")
token=$(curl -fsS -H 'Content-Type: application/json' -d "$login" "$base/api/auth/login" | python -c 'import json,sys;print(json.load(sys.stdin)["access_token"])')
auth="Authorization: Bearer $token"
pet=$(curl -fsS -H "$auth" -H 'Content-Type: application/json' -d '{"ownerId":1,"name":"Message Test","species":"cat"}' "$base/api/pets")
pet_id=$(printf '%s' "$pet" | python -c 'import json,sys;print(json.load(sys.stdin)["id"])')
body=$(python -c 'import json,sys,datetime;print(json.dumps({"petId":int(sys.argv[1]),"appointmentTime":(datetime.datetime.now()+datetime.timedelta(days=3)).replace(microsecond=0).isoformat(),"reason":"message test"}))' "$pet_id")
response=$(curl -fsS -H "$auth" -H 'Content-Type: application/json' -d "$body" "$base/api/appointments")
id=$(printf '%s' "$response" | python -c 'import json,sys;print(json.load(sys.stdin)["id"])')
for i in {1..20}; do
  sent=$(docker compose logs --no-color appointment-service | grep 'APPOINTMENT_EVENT_SENT' | grep -F "\"appointmentId\":$id," || true)
  received=$(docker compose logs --no-color pet-service pet-service-b | grep 'APPOINTMENT_EVENT_CONSUMED' | grep -F "\"appointmentId\":$id," || true)
  if [[ -n "$sent" && -n "$received" ]]; then echo "PASS: appointment $id created"; echo "$sent"; echo "$received"; exit 0; fi
  sleep 2
done
echo "FAIL: event for appointment $id not both sent and consumed" >&2
exit 1
