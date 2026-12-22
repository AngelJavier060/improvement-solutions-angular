#!/bin/bash
# Uso: improvement-backup-status.sh <serverDatabase|serverFiles> <ok|skip|fail> "mensaje" [archivo]
set -euo pipefail
KEY="$1"
STATE="$2"
MSG="$3"
FILE="${4:-}"
STATUS_FILE="${BACKUP_STATUS_FILE:-/var/backups/improvement-solutions/backup-status.json}"

python3 - "$KEY" "$STATE" "$MSG" "$FILE" "$STATUS_FILE" <<'PY'
import json, os, sys, datetime
key, state, msg, file, path = sys.argv[1:6]
ok = state == "ok"
skip = state == "skip"
data = {}
if os.path.isfile(path):
    try:
        with open(path, encoding="utf-8") as f:
            data = json.load(f)
    except Exception:
        data = {}
block = {
    "ok": ok if not skip else data.get(key, {}).get("ok", True),
    "at": datetime.datetime.now(datetime.timezone.utc).isoformat().replace("+00:00", "Z"),
    "message": msg,
}
if file:
    block["file"] = file
if skip:
    block["ok"] = data.get(key, {}).get("ok", True)
    prev = data.get(key, {})
    if prev.get("at"):
        block["at"] = prev["at"]
data[key] = block
data["updatedAt"] = datetime.datetime.now(datetime.timezone.utc).isoformat().replace("+00:00", "Z")
os.makedirs(os.path.dirname(path) or ".", exist_ok=True)
with open(path, "w", encoding="utf-8") as f:
    json.dump(data, f, indent=2)
    f.write("\n")
PY