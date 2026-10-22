#!/usr/bin/env python3
"""Creates the test accounts the debug "Demo data" screen links as friends, in the local Firebase emulators.

The emulators keep data in memory, so run this after every `firebase emulators:start`, then sign in to the app as
demo@test.dev and open the "Demo data" launcher icon. All passwords are demo1234; every email is pre-verified.
Ali Khan can also be found by phone: +923001112233. Existing accounts and profiles are left as they are.
"""
import hashlib
import json
import time
import urllib.error
import urllib.request

PROJECT = "splitwise-9d8c08"
AUTH = "http://localhost:9099/identitytoolkit.googleapis.com/v1"
FS = f"http://localhost:8080/v1/projects/{PROJECT}/databases/(default)/documents"
ADMIN = {"Authorization": "Bearer owner", "Content-Type": "application/json"}
ACCOUNTS = [  # name, email, avatar colour, phone
    ("Hamza Alvi", "demo@test.dev", 0xFFC8480F, None),
    ("Sara Malik", "sara@test.dev", 0xFF00843D, None),
    ("Ali Khan", "ali@test.dev", 0xFF1F5FBF, "+923001112233"),
    ("Zara Ahmed", "zara@test.dev", 0xFFC2185B, None),
]


def call(url, data=None, method=None, headers=None):
    body = json.dumps(data).encode() if data is not None else None
    req = urllib.request.Request(url, data=body, method=method, headers=headers or {"Content-Type": "application/json"})
    try:
        with urllib.request.urlopen(req) as r:
            return r.status, json.loads(r.read() or b"{}")
    except urllib.error.HTTPError as e:
        return e.code, {}


_, existing = call(f"{AUTH}/projects/{PROJECT}/accounts:batchGet?maxResults=1000", headers=ADMIN)
uids = {u.get("email"): u["localId"] for u in existing.get("users", []) if u.get("email")}
for name, email, color, phone in ACCOUNTS:
    uid = uids.get(email)
    if uid is None:
        _, r = call(f"{AUTH}/accounts:signUp?key=fake-api-key", {"email": email, "password": "demo1234", "returnSecureToken": True})
        uid = r["localId"]
    call(f"{AUTH}/projects/{PROJECT}/accounts:update", {"localId": uid, "emailVerified": True, "displayName": name}, headers=ADMIN)
    profile = {"fields": {
        "id": {"stringValue": uid}, "name": {"stringValue": name}, "email": {"stringValue": email},
        "avatarColorHex": {"integerValue": str(color)}, "friendIds": {"arrayValue": {}},
        "createdAt": {"integerValue": str(int(time.time() * 1000))},
    }}
    call(f"{FS}/users/{uid}?currentDocument.exists=false", profile, method="PATCH", headers=ADMIN)  # 409 when it exists
    if phone:  # the private number and its lookup key, as Profile saves them (lowercase hex SHA-256)
        call(f"{FS}/users/{uid}/private/profile", {"fields": {"phone": {"stringValue": phone}}}, method="PATCH", headers=ADMIN)
        key = "p_" + hashlib.sha256(phone.encode()).hexdigest()
        call(f"{FS}/userLookup/{key}", {"fields": {"uid": {"stringValue": uid}}}, method="PATCH", headers=ADMIN)
    print(f"{email:16} {uid}" + (f"  phone {phone}" if phone else ""))
