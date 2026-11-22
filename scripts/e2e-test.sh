#!/usr/bin/env bash
set -euo pipefail

nacos_console="${NACOS_CONSOLE_URL:-http://localhost:18080}"
user_url="${USER_URL:-http://localhost:8081}"
pet_a_url="${PET_A_URL:-http://localhost:8082}"
pet_b_url="${PET_B_URL:-http://localhost:8084}"
appointment_url="${APPOINTMENT_URL:-http://localhost:8083}"

fail() {
  echo "FAIL: $*" >&2
  exit 1
}

check_health() {
  local name="$1"
  local url="$2"
  local body
  echo "Checking ${name} at ${url}/actuator/health ..."
  if ! body="$(curl --fail --silent --show-error --max-time 10 "${url}/actuator/health")"; then
    fail "${name} health endpoint is unreachable"
  fi
  printf '%s' "${body}" | grep -q '"status":"UP"' || fail "${name} is not UP: ${body}"
  echo "OK: ${name} is UP"
}

echo "Checking Nacos console ${nacos_console} ..."
curl --fail --location --silent --show-error --max-time 10 \
  --output /dev/null "${nacos_console}/" || fail "Nacos console is unreachable"

check_health "user-service" "${user_url}"
check_health "pet-service instance A" "${pet_a_url}"
check_health "pet-service instance B" "${pet_b_url}"
check_health "appointment-service" "${appointment_url}"

suffix="$(date +%s)"
pet_payload="{\"ownerId\":1,\"name\":\"LB-${suffix}\",\"species\":\"猫\"}"
echo
echo "Creating a pet through pet-service instance A ..."
pet_json="$(curl --fail --silent --show-error --max-time 10 \
  -X POST "${pet_a_url}/api/pets" \
  -H 'Content-Type: application/json' \
  --data-binary "${pet_payload}")" || fail "pet creation failed"

pet_id="$(printf '%s' "${pet_json}" | sed -n 's/.*"id":\([0-9][0-9]*\).*/\1/p' | head -n 1)"
[[ "${pet_id}" =~ ^[0-9]+$ ]] || fail "cannot parse pet id from: ${pet_json}"
echo "pet_id=${pet_id}"

instances="$(mktemp)"
trap 'rm -f "${instances}"' EXIT

echo
echo "Creating six appointments through Feign; each response reports the pet instance ..."
for i in 1 2 3 4 5 6; do
  appointment_payload="{\"petId\":${pet_id},\"appointmentTime\":\"2027-05-0${i}T10:00:00\",\"reason\":\"feign-lb-${suffix}-${i}\"}"
  if ! response="$(curl --fail --silent --show-error --max-time 15 \
      -X POST "${appointment_url}/api/appointments" \
      -H 'Content-Type: application/json' \
      --data-binary "${appointment_payload}")"; then
    fail "appointment ${i} returned an error: ${response:-no response}"
  fi
  instance="$(printf '%s' "${response}" | sed -n 's/.*"petInstanceId":"\([^"]*\)".*/\1/p' | head -n 1)"
  [[ -n "${instance}" ]] || fail "appointment ${i} did not return petInstanceId: ${response}"
  printf 'appointment_%s petInstanceId=%s\n' "${i}" "${instance}"
  printf '%s\n' "${instance}" >> "${instances}"
done

echo
echo "Observed pet-service instances:"
sort "${instances}" | uniq -c

grep -qx 'pet-a' "${instances}" || fail "instance pet-a was never called"
grep -qx 'pet-b' "${instances}" || fail "instance pet-b was never called"

if [[ "${E2E_DEPENDENCY_DOWN:-0}" == "1" ]]; then
  command -v docker >/dev/null 2>&1 || fail "docker is required for E2E_DEPENDENCY_DOWN=1"
  echo
  echo "Stopping both pet-service instances to verify failure handling ..."
  docker compose stop pet-service pet-service-b >/dev/null
  trap 'docker compose start pet-service pet-service-b >/dev/null 2>&1 || true; rm -f "${instances}"' EXIT

  failure_payload="{\"petId\":${pet_id},\"appointmentTime\":\"2027-06-01T10:00:00\",\"reason\":\"dependency-down\"}"
  status="$(curl --silent --show-error --max-time 15 \
    --output /tmp/e2e-down-body.json \
    --write-out '%{http_code}' \
    -X POST "${appointment_url}/api/appointments" \
    -H 'Content-Type: application/json' \
    --data-binary "${failure_payload}")"
  echo "dependency_down_http=${status}"
  cat /tmp/e2e-down-body.json
  echo
  [[ "${status}" == "503" ]] || fail "expected HTTP 503 when pet-service is down, got ${status}"
  echo "OK: dependency failure returned 503"

  docker compose start pet-service pet-service-b >/dev/null
  echo "OK: pet-service instances restarted"
fi

echo
echo "All e2e checks passed: Feign calls succeeded and both pet instances were observed."
