#!/usr/bin/env bash
set -euo pipefail

base="${GATEWAY_URL:-http://localhost:8080}"
: "${DEMO_USER_PASSWORD:?Set DEMO_USER_PASSWORD to the configured student password}"
: "${DEMO_ADMIN_PASSWORD:?Set DEMO_ADMIN_PASSWORD to the configured admin password}"
command -v curl >/dev/null || { echo 'FAIL: curl is required' >&2; exit 1; }
python=""
for candidate in python python3; do
    if command -v "$candidate" >/dev/null && [ "$("$candidate" -c 'import sys; print(sys.version_info.major)' 2>/dev/null || true)" = 3 ]; then
        python="$candidate"
        break
    fi
done
[ -n "$python" ] || { echo 'FAIL: a working Python 3 executable is required' >&2; exit 1; }
tmp="$(mktemp -d)"
trap 'rm -rf -- "$tmp"' EXIT

check() {
    local expected="$1" actual="$2" message="$3"
    if [ "$expected" != "$actual" ]; then echo "FAIL: $message (expected $expected, got $actual)" >&2; exit 1; fi
    echo "PASS: $message ($actual)"
}
login() {
    local user="$1" password="$2" body="$tmp/login.json" code
    "$python" -c 'import json,sys; print(json.dumps({"username":sys.argv[1],"password":sys.argv[2]}))' "$user" "$password" > "$tmp/request.json"
    [ -s "$tmp/request.json" ] || { echo 'FAIL: could not prepare login request' >&2; exit 1; }
    code="$(curl -sS -o "$body" -w '%{http_code}' -H 'Content-Type: application/json' --data-binary "@$tmp/request.json" "$base/api/auth/login")"
    [ "$code" = 200 ] || { echo "FAIL: $user login returned $code" >&2; exit 1; }
    "$python" -c 'import json,sys; print(json.load(sys.stdin)["access_token"])' < "$body"
}
code="$(curl -sS -o /dev/null -w '%{http_code}' "$base/api/auth/me")"
check 401 "$code" 'protected route without token'
user_token="$(login student "$DEMO_USER_PASSWORD")"
echo 'PASS: student login'
code="$(curl -sS -o "$tmp/me.json" -w '%{http_code}' -H "Authorization: Bearer $user_token" -H 'X-User-Name: forged' -H 'X-User-Role: ADMIN' "$base/api/auth/me")"
check 200 "$code" 'authenticated route'
"$python" -c 'import json,sys; d=json.load(sys.stdin); assert d == {"username":"student","role":"USER"}' < "$tmp/me.json" || { echo 'FAIL: forged identity headers were accepted' >&2; exit 1; }
echo 'PASS: forged identity headers replaced'
code="$(curl -sS -o /dev/null -w '%{http_code}' -H "Authorization: Bearer $user_token" -H 'X-User-Role: ADMIN' "$base/api/users/admin-check")"
check 403 "$code" 'user cannot access admin route'
admin_token="$(login admin "$DEMO_ADMIN_PASSWORD")"
echo 'PASS: admin login'
code="$(curl -sS -o /dev/null -w '%{http_code}' -H "Authorization: Bearer $admin_token" "$base/api/users/admin-check")"
check 200 "$code" 'admin route'
code="$(curl -sS -o /dev/null -w '%{http_code}' -H "Authorization: Bearer $admin_token" "$base/api/users/9223372036854775807")"
check 404 "$code" 'user route reached user service'
code="$(curl -sS -o /dev/null -w '%{http_code}' -H "Authorization: Bearer $user_token" "$base/api/pets/9223372036854775807")"
check 404 "$code" 'pet route reached pet service'
code="$(curl -sS -o /dev/null -w '%{http_code}' -H "Authorization: Bearer $user_token" -H 'Content-Type: application/json' -d '{}' "$base/api/appointments")"
check 400 "$code" 'appointment route reached appointment service'
code="$(curl -sS -o /dev/null -w '%{http_code}' "$base/actuator/health")"
check 200 "$code" 'gateway health'
code="$(curl -sS -o /dev/null -w '%{http_code}' -H 'Authorization: Bearer invalid' "$base/api/auth/me")"
check 401 "$code" 'invalid token'
echo 'PASS: all authentication checks completed'
