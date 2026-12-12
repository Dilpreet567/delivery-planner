"""Exercise transaction boundaries using a disposable DEMO=true instance on port 3101."""
from concurrent.futures import ThreadPoolExecutor
from datetime import datetime, timezone
from urllib.error import HTTPError
from urllib.request import Request, urlopen
import json
import uuid


def api(path, data=None):
    req = Request("http://localhost:3101/api/" + path,
                  None if data is None else json.dumps(data).encode(),
                  {"Content-Type": "application/json"})
    try:
        with urlopen(req, timeout=15) as response:
            return response.status, json.load(response)
    except HTTPError as error:
        return error.code, json.load(error)


assert api("session")[1]["demo"]
today = datetime.now(timezone.utc).date().isoformat()
project = dict(name="Concurrency test " + str(uuid.uuid4()), start=today, target=today,
               pm="QA", zone="UTC", email="qa@example.invalid")
status, created = api("projects", project)
assert status == 200 and created["revision"] == 1
base = "projects/" + created["id"]
with ThreadPoolExecutor(max_workers=2) as pool:
    writes = list(pool.map(lambda name: api(base + "/edit", dict(revision=1, name=name)),
                           ["First edit", "Second edit"]))
assert sorted(code for code, _ in writes) == [200, 400], writes
winner = next(item for code, item in writes if code == 200)
assert "updated elsewhere" in next(item for code, item in writes if code == 400)["message"]
assert api(base + "/history/1")[1]["name"] == project["name"]
assert api(base + "/history/2")[1]["name"] == winner["name"]
assert api(base + "/edit", dict(revision=2, email="bad"))[0] == 400
assert [e["revision"] for e in api(base + "/log")[1]["history"]] == [2, 1]
stored = next(p for p in api("projects")[1] if p["id"] == created["id"])
assert stored["revision"] == 2 and stored["email"] == project["email"]
print("PASS: concurrent edits, rejected revision, snapshot integrity and failed validation")
