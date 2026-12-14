#!/usr/bin/env python3
"""Measures the numbers for the README / resume of the food ordering platform. Needs only Python 3 (no installs).

  python scripts/measure.py                    # 300 orders + failed-payment check + 10 payment retries
  python scripts/measure.py --orders 100       # smaller run

Start the platform first (docker compose up -d --build) and wait until all services are healthy.
Write down the numbers you actually get. Do not round them up.
"""
import argparse, json, sys, time, urllib.request, urllib.error
from concurrent.futures import ThreadPoolExecutor

ap = argparse.ArgumentParser()
ap.add_argument("--base", default="http://localhost:8080")
ap.add_argument("--orders", type=int, default=300)
ap.add_argument("--failed", type=int, default=100, help="how many of the orders get a declined payment")
ap.add_argument("--workers", type=int, default=20)
args = ap.parse_args()
BASE = args.base + "/api/v1"
run = int(time.time())


def call(method, path, token=None, body=None):
    data = json.dumps(body).encode() if body is not None else None
    req = urllib.request.Request(BASE + path, data=data, method=method)
    req.add_header("Content-Type", "application/json")
    if token:
        req.add_header("Authorization", "Bearer " + token)
    try:
        with urllib.request.urlopen(req, timeout=30) as r:
            raw = r.read()
            return r.status, (json.loads(raw) if raw else None)
    except urllib.error.HTTPError as e:
        raw = e.read()
        try:
            return e.code, json.loads(raw)
        except Exception:
            return e.code, None


def register_login(name, email, role=None):
    body = {"name": name, "email": email, "password": "Password@123"}
    if role:
        body["role"] = role
    call("POST", "/auth/register", body=body)
    status, res = call("POST", "/auth/login", body={"email": email, "password": "Password@123"})
    if status != 200:
        sys.exit(f"login failed ({status}) - is the platform running and healthy?")
    return res["accessToken"]


print("Setting up an owner, a restaurant and a customer ...")
owner = register_login("Load Owner", f"owner-{run}@test.com", "RESTAURANT_OWNER")
cust = register_login("Load Customer", f"cust-{run}@test.com")
status, rest = call("POST", "/owner/restaurants", owner,
                    {"name": f"Load Kitchen {run}", "description": "load test", "city": "Pune", "address": "1 Test Street"})
if status != 201:
    sys.exit(f"could not create restaurant ({status})")
status, item = call("POST", f"/owner/restaurants/{rest['id']}/menu", owner, {"name": "Test Burger", "price": 150.00})
if status != 201:
    sys.exit(f"could not create menu item ({status})")


def place(_):
    for _try in range(3):
        status, o = call("POST", "/orders", cust, {"restaurantId": rest["id"],
                         "items": [{"menuItemId": item["id"], "quantity": 1}], "deliveryAddress": "22 Customer Lane"})
        if status == 201:
            return o["id"]
        time.sleep(1)
    return None


def pay(args_):
    order_id, key, fail = args_
    for _try in range(8):  # the payment service may not have received ORDER_CREATED yet
        status, res = call("POST", "/payments", cust, {"orderId": order_id, "method": "UPI", "idempotencyKey": key,
                                                        "simulateFailure": fail})
        if status == 200:
            return res
        time.sleep(1)
    return None


# ---------- 1. load test ----------
print(f"\n[Load test] placing {args.orders} orders, {args.workers} at a time ...")
t0 = time.time()
with ThreadPoolExecutor(max_workers=args.workers) as ex:
    order_ids = [o for o in ex.map(place, range(args.orders)) if o]
placed_s = time.time() - t0
print(f"  {len(order_ids)}/{args.orders} orders placed in {placed_s:.1f}s ({len(order_ids) / placed_s:.1f} orders/sec)")
time.sleep(5)

failed_ids = set(order_ids[: args.failed])
jobs = [(oid, f"load-{run}-{oid}", oid in failed_ids) for oid in order_ids]
with ThreadPoolExecutor(max_workers=args.workers) as ex:
    results = list(ex.map(pay, jobs))
print(f"  payments sent: {sum(1 for r in results if r)}/{len(jobs)}")

print("  waiting for the Kafka Saga to finish (up to 90 s) ...")
final = {}
deadline = time.time() + 90
while time.time() < deadline and len(final) < len(order_ids):
    for oid in order_ids:
        if oid in final:
            continue
        status, o = call("GET", f"/orders/{oid}", cust)
        if status == 200 and o["status"] in ("CONFIRMED", "CANCELLED"):
            final[oid] = o["status"]
    time.sleep(2)
total_s = time.time() - t0
confirmed = sum(1 for o in order_ids if o not in failed_ids and final.get(o) == "CONFIRMED")
ok_total = len(order_ids) - len(failed_ids & set(order_ids))
cancelled = sum(1 for o in failed_ids if final.get(o) == "CANCELLED")
print(f"\n  all {len(final)}/{len(order_ids)} orders reached a final state in {total_s:.1f}s total")
print(f"  successful payments -> CONFIRMED: {confirmed}/{ok_total}")
print(f"  FAILED PAYMENTS -> CANCELLED: {cancelled}/{len(failed_ids)} "
      f"= {100 * cancelled / max(1, len(failed_ids)):.0f}%   (target: 100%)")

# ---------- 2. idempotency ----------
print("\n[Idempotency] paying ONE order 10 times with the same key ...")
oid = place(0)
time.sleep(4)
key = f"retry-{run}"
with ThreadPoolExecutor(max_workers=10) as ex:
    res = list(ex.map(pay, [(oid, key, False)] * 10))
ids = {r["paymentId"] for r in res if r}
status, payments = call("GET", f"/payments/order/{oid}", cust)
n = len(payments) if isinstance(payments, list) else -1
print(f"  10 retries answered, distinct payment ids returned: {len(ids)}, payments stored for the order: {n}")
print(f"  DUPLICATE CHARGES: {max(0, n - 1)}   (target: 0)")
