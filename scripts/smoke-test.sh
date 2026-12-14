#!/usr/bin/env bash
# End-to-end check of the whole platform through the gateway: auth, restaurants, order, payment, Kafka Saga,
# compensation, refund, notifications and security. Usage: scripts/smoke-test.sh [gateway-url]
# Needs: curl and python3. Works against `docker compose up` or the local setup.
set -uo pipefail
BASE="${1:-http://localhost:8080}/api/v1"
RUN=$(date +%s)
FAILED=0
pass() { echo "  PASS  $1"; }
fail() { echo "  FAIL  $1"; FAILED=1; }
check() { if [ "$2" = "$3" ]; then pass "$1"; else fail "$1 (expected '$3', got '$2')"; fi; }

# json <path>: read JSON from stdin and print one value, for example: echo "$X" | json "['id']"
json() { python3 -c "import sys,json; d=json.load(sys.stdin); print(d$1)" 2>/dev/null; }
call() { # method path token [body] -> prints body, sets STATUS
  local method=$1 path=$2 token=${3:-} body=${4:-}
  local args=(-s -o /tmp/smoke.body -w '%{http_code}' -X "$method" "$BASE$path" -H 'Content-Type: application/json')
  [ -n "$token" ] && args+=(-H "Authorization: Bearer $token")
  [ -n "$body" ] && args+=(-d "$body")
  curl "${args[@]}" > /tmp/smoke.code; cat /tmp/smoke.body
}
wait_status() { # orderId expectedStatus token
  for _ in $(seq 1 30); do
    s=$(call GET "/orders/$1" "$3" | json "['status']")
    [ "$s" = "$2" ] && return 0
    sleep 1
  done
  return 1
}

echo "== Accounts =="
OWNER_EMAIL="owner-$RUN@test.com"; CUST_EMAIL="cust-$RUN@test.com"
call POST /auth/register "" "{\"name\":\"Olive Owner\",\"email\":\"$OWNER_EMAIL\",\"password\":\"Password@123\",\"role\":\"RESTAURANT_OWNER\"}" > /dev/null
check "owner registers" "$(cat /tmp/smoke.code)" 201
OWNER=$(call POST /auth/login "" "{\"email\":\"$OWNER_EMAIL\",\"password\":\"Password@123\"}" | json "['accessToken']")
call POST /auth/register "" "{\"name\":\"Cathy Customer\",\"email\":\"$CUST_EMAIL\",\"password\":\"Password@123\"}" > /dev/null
CUST=$(call POST /auth/login "" "{\"email\":\"$CUST_EMAIL\",\"password\":\"Password@123\"}" | json "['accessToken']")
[ -n "$OWNER" ] && [ -n "$CUST" ] && pass "both users logged in" || { fail "login"; exit 1; }

echo "== Security =="
call GET /orders "" > /dev/null;                                  check "orders without a token -> 401" "$(cat /tmp/smoke.code)" 401
call GET /owner/orders "$CUST" > /dev/null;                       check "customer on owner endpoint -> 403" "$(cat /tmp/smoke.code)" 403
curl -s -o /dev/null -w '%{http_code}' "$BASE/owner/orders" -H "Authorization: Bearer $CUST" -H 'X-User-Role: ADMIN' -H 'X-User-Id: 1' > /tmp/smoke.status
check "spoofed X-User-Role header is ignored -> 403" "$(cat /tmp/smoke.status)" 403
call GET /restaurants "" > /dev/null;                             check "browsing restaurants is public -> 200" "$(cat /tmp/smoke.code)" 200

echo "== Restaurant and menu =="
REST=$(call POST /owner/restaurants "$OWNER" '{"name":"Smoke Kitchen","description":"test","city":"Pune","address":"1 Test Street"}' | json "['id']")
check "owner creates a restaurant" "$(cat /tmp/smoke.code)" 201
ITEM1=$(call POST "/owner/restaurants/$REST/menu" "$OWNER" '{"name":"Test Burger","price":150.00}' | json "['id']")
ITEM2=$(call POST "/owner/restaurants/$REST/menu" "$OWNER" '{"name":"Test Fries","price":60.50}' | json "['id']")
call POST "/owner/restaurants/$REST/menu" "$CUST" '{"name":"Hack","price":1}' > /dev/null
check "customer cannot add menu items -> 403" "$(cat /tmp/smoke.code)" 403

order() { call POST /orders "$CUST" "{\"restaurantId\":$REST,\"items\":[{\"menuItemId\":$ITEM1,\"quantity\":2},{\"menuItemId\":$ITEM2,\"quantity\":1}],\"deliveryAddress\":\"22 Customer Lane\"}" | json "['id']"; }

echo "== Happy path (order -> Kafka -> payment -> Kafka -> confirmed) =="
O1=$(order); check "order placed" "$(cat /tmp/smoke.code)" 201
TOTAL=$(call GET "/orders/$O1" "$CUST" | json "['totalAmount']")
check "total uses server-side prices (2 x 150 + 60.50)" "$TOTAL" "360.5"
sleep 3   # let payment-service receive ORDER_CREATED
KEY="key-$RUN-1"
P1=$(call POST /payments "$CUST" "{\"orderId\":$O1,\"method\":\"UPI\",\"idempotencyKey\":\"$KEY\"}" | json "['paymentId']")
check "payment succeeds" "$(cat /tmp/smoke.code)" 200
P1B=$(call POST /payments "$CUST" "{\"orderId\":$O1,\"method\":\"UPI\",\"idempotencyKey\":\"$KEY\"}" | json "['paymentId']")
check "retry with the same idempotency key returns the same payment" "$P1B" "$P1"
wait_status "$O1" CONFIRMED "$CUST" && pass "order became CONFIRMED through the Saga" || fail "order did not become CONFIRMED"

echo "== Restaurant moves the order forward =="
call PATCH "/owner/orders/$O1/status?status=PREPARING" "$OWNER" > /dev/null; check "owner sets PREPARING" "$(cat /tmp/smoke.code)" 200
call PATCH "/owner/orders/$O1/status?status=DELIVERED" "$OWNER" > /dev/null; check "cannot skip to DELIVERED -> 400" "$(cat /tmp/smoke.code)" 400

echo "== Compensation: declined payment cancels the order =="
O2=$(order); sleep 3
call POST /payments "$CUST" "{\"orderId\":$O2,\"method\":\"CARD\",\"idempotencyKey\":\"key-$RUN-2\",\"simulateFailure\":true}" > /dev/null
wait_status "$O2" CANCELLED "$CUST" && pass "order CANCELLED after failed payment" || fail "order was not cancelled"

echo "== Compensation: cancelling a paid order refunds it =="
O3=$(order); sleep 3
call POST /payments "$CUST" "{\"orderId\":$O3,\"method\":\"UPI\",\"idempotencyKey\":\"key-$RUN-3\"}" > /dev/null
wait_status "$O3" CONFIRMED "$CUST" || fail "O3 not confirmed"
call POST "/orders/$O3/cancel" "$CUST" > /dev/null; check "customer cancels the paid order" "$(cat /tmp/smoke.code)" 200
REFUNDED=""
for _ in $(seq 1 30); do
  REFUNDED=$(call GET "/payments/order/$O3" "$CUST" | json "[0]['status']")
  [ "$REFUNDED" = "REFUNDED" ] && break; sleep 1
done
check "payment was REFUNDED by the compensation event" "$REFUNDED" REFUNDED

echo "== Notifications (built from Kafka events) =="
sleep 2
N=$(call GET /notifications "$CUST" | python3 -c "import sys,json; print(len(json.load(sys.stdin)))")
[ "${N:-0}" -ge 6 ] && pass "customer has $N notifications" || fail "expected at least 6 notifications, got ${N:-0}"

echo
[ $FAILED -eq 0 ] && echo "ALL CHECKS PASSED" || { echo "SOME CHECKS FAILED"; exit 1; }
