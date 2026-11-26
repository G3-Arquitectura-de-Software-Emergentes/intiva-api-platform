"""Exercise the real Gateway, Gemini, PostgreSQL, RabbitMQ and legacy bridge using disposable demo users."""
import argparse
import datetime as dt
import json
import secrets
import subprocess
import time
import urllib.error
import urllib.request
import uuid


parser = argparse.ArgumentParser()
parser.add_argument("--gateway", default="http://127.0.0.1:8080")
parser.add_argument("--compose-project", default="intiva-poc")
parser.add_argument("--restart-broker", action="store_true",
                    help="Stop and restart only this project's RabbitMQ during approval.")
args = parser.parse_args()
base = args.gateway.rstrip("/") + "/api/v1/"
project = args.compose_project
if not all(character.isalnum() or character in "-_" for character in project):
    raise ValueError("Invalid Compose project name")
today = dt.datetime.now(dt.timezone(dt.timedelta(hours=-5))).date()
month = today.strftime("%Y-%m")
prior = today.replace(day=1) - dt.timedelta(days=3)


def request(method, path, data=None, token=None, expected=200, form=False):
    headers = {}
    if token:
        headers["Authorization"] = "Bearer " + token
    body = None
    if form:
        boundary = "Intiva" + uuid.uuid4().hex
        body = "".join(f'--{boundary}\r\nContent-Disposition: form-data; name="{key}"\r\n\r\n{value}\r\n'
                       for key, value in data.items()) + f"--{boundary}--\r\n"
        body = body.encode()
        headers["Content-Type"] = "multipart/form-data; boundary=" + boundary
    elif data is not None:
        body = json.dumps(data).encode()
        headers["Content-Type"] = "application/json"
    query = urllib.request.Request(base + path, body, headers, method=method)
    try:
        with urllib.request.urlopen(query, timeout=100) as response:
            status, content = response.status, response.read()
    except urllib.error.HTTPError as error:
        status, content = error.code, error.read()
    if status != expected:
        raise AssertionError(f"{method} {path}: expected {expected}, got {status}: {content.decode()[:700]}")
    print(f"{method} {path} -> {status}", flush=True)
    return json.loads(content) if content else None


def new_session():
    email = f"intiva-{uuid.uuid4().hex[:12]}@example.com"
    password = secrets.token_urlsafe(24) + "!4a"
    request("POST", "authentication/sign-up", {
        "email": email, "password": password, "name": "Prueba Didier",
        "age": "25", "phoneNumber": "+51999999999", "bio": "Prueba de integración",
    }, expected=201, form=True)
    return request("POST", "authentication/sign-in", {"email": email, "password": password})


def docker(*command):
    result = subprocess.run(["docker", *command], capture_output=True, text=True, encoding="utf-8")
    if result.returncode:
        raise RuntimeError("Docker command failed: " + result.stderr[:500])
    return result.stdout.strip()


def sql(database, query):
    return docker("exec", project + "-postgres-1", "psql", "-U", "intiva_admin", "-d", database, "-Atc", query)


def wait_for(check, seconds=85):
    end = time.monotonic() + seconds
    while time.monotonic() < end:
        if check():
            return
        time.sleep(3)
    raise AssertionError("Timed out waiting for the expected integration result")


session = new_session()
other = new_session()
token, owner = session["token"], session["userId"]
account = request("POST", f"users/{owner}/financial-accounts", {
    "name": "Billetera de prueba", "accountType": "WALLET", "currencyCode": "PEN", "initialAmount": 500,
}, token, 201)
category = request("POST", "categories", {
    "name": "Alimentación de prueba", "ownerType": "INDIVIDUAL", "ownerId": owner,
    "description": "Pruebas del plan", "color": "#534AB7", "icon": "restaurant", "type": "EXPENSE",
}, token, 201)


def expense(amount, date, ai=False):
    return request("POST", "transactions", {
        "amount": amount, "currencyCode": "PEN", "description": "Compra de prueba",
        "financialAccountId": account["id"], "userId": owner, "performedByUserId": owner,
        "transactionType": "EXPENSE", "categoryId": category["id"], "ownerType": "INDIVIDUAL",
        "clientOperationId": str(uuid.uuid4()), "occurredAt": date.isoformat() + "T17:00:00Z",
        "aiCategorized": ai,
    }, token, 201)


first = expense(8.5, prior, True)
assert first["aiCategorized"] is True
assert request("GET", f"transactions/{first['id']}", token=token)["aiCategorized"] is True
assert expense(4, prior)["aiCategorized"] is False
expense(50, prior)
insights = request("GET", "financial-insights?month=" + prior.strftime("%Y-%m"), token=token)
assert insights["smallExpenseCount"] == 2
assert float(insights["smallExpenseTotal"]) == 12.5
assert float(insights["categories"][0]["total"]) == 12.5
assert insights["categories"][0]["label"] == category["name"]
request("POST", "monthly-plans", {"month": month, "expectedIncome": -1}, token, 400)

discarded = request("POST", "monthly-plans", {"month": month, "expectedIncome": 1000}, token, 201)
assert float(discarded["expectedIncome"]) == 1000
discard_path = f"monthly-plans/{discarded['id']}/discard"
request("POST", discard_path, {"version": discarded["version"]}, other["token"], 404)
request("POST", discard_path, {"version": discarded["version"] + 1}, token, 409)
for _ in range(2):
    assert request("POST", discard_path, {"version": discarded["version"]}, token)["status"] == "DISCARDED"
request("POST", f"monthly-plans/{discarded['id']}/approve", {"version": discarded["version"]}, token, 409)

goal = request("POST", "saving-goals", {
    "ownerType": "INDIVIDUAL", "actorUserId": owner, "ownerId": str(owner), "title": "Reserva de prueba",
    "targetAmount": 500, "currencyCode": "PEN", "description": "Meta personal de prueba",
    "startsAt": today.isoformat() + "T15:00:00Z",
    "deadline": (today + dt.timedelta(days=45)).isoformat() + "T15:00:00Z",
    "categoryId": category["id"],
}, token, 201)
draft = request("POST", "monthly-plans", {"month": month, "expectedIncome": 1000}, token, 201)
plan_id = str(uuid.UUID(draft["id"]))
path = f"monthly-plans/{plan_id}"
edited = request("PATCH", path, {
    "version": draft["version"], "proposedLimit": 60.25, "goalId": goal["id"], "contribution": 12.5,
    "reminderDate": today.isoformat(), "reminderLabel": "Recordatorio de prueba",
}, token)
request("POST", path + "/approve", {"version": draft["version"]}, token, 409)

broker = project + "-rabbitmq-1"
stopped = False
try:
    if args.restart_broker:
        docker("stop", "--timeout", "10", broker)
        stopped = True
    for _ in range(2):
        assert request("POST", path + "/approve", {"version": edited["version"]}, token)["status"] == "ACTIVE"
    assert sql("finances_db", f"select count(*) from monthly_limits where plan_id='{plan_id}'") == "1"
    assert sql("savings_db", f"select count(*) from planned_contributions where plan_id='{plan_id}'") == "1"
    assert sql("communications_db", f"select count(*) from plan_reminders where plan_id='{plan_id}'") == "1"
    if stopped:
        assert sql("finances_db", f"select count(*) from limit_outbox where plan_id='{plan_id}' and sent_at is null") == "1"
        docker("start", broker)
        stopped = False
    wait_for(lambda: sql("finances_db", f"select count(*) from limit_outbox where plan_id='{plan_id}' and sent_at is not null") == "1")
    wait_for(lambda: sql("communications_db",
        f"select count(*) from plan_notices where plan_id='{plan_id}' and message like 'Límite%'") == "1")
    budgets = request("GET", "plan-limits?month=" + month, token=token)
    assert len(budgets) == 1 and float(budgets[0]["amount"]) == 60.25
    assert request("GET", "plan-limits?month=" + month, token=other["token"]) == []
    expense(62, today)
    wait_for(lambda: sql("communications_db",
        f"select count(*) from plan_notices where plan_id='{plan_id}' and message like 'Llegaste%'") == "1")
    wait_for(lambda: sql("communications_db",
        f"select count(*) from plan_notices where plan_id='{plan_id}' and message like 'Recordatorio:%'") == "1")
    budgets = request("GET", "plan-limits?month=" + month, token=token)
    assert float(budgets[0]["spent"]) == 62
    assert float(budgets[0]["remaining"]) == -1.75
    time.sleep(5)
    notices = request("GET", "plan-notifications", token=token)
    assert len([notice for notice in notices if notice["planId"] == plan_id]) == 3
    assert sql("communications_db", f"select delivered from plan_reminders where plan_id='{plan_id}'") == "t"
    print(json.dumps({
        "result": "PASS", "planId": plan_id, "discard": True, "expectedIncome": True, "categoryBars": True,
        "aiCategorized": True, "planLimits": True, "approvalIdempotency": True,
        "dueReminder": True, "budgetAlert": True, "rabbitRecovery": args.restart_broker,
        "firebaseDeviceDelivery": "Requires Firebase service account and registered device",
    }), flush=True)
finally:
    if stopped:
        docker("start", broker)
