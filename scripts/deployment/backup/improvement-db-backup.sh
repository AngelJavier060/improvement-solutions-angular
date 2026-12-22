#!/bin/bash
set -euo pipefail
DIR=/var/backups/improvement-solutions
DB=db_improvement_solutions
KEEP=5
LOG=/var/log/improvement-db-backup.log
MIN_AGE_SECONDS=$((47 * 3600))
STATUS_HOOK=/usr/local/sbin/improvement-backup-status.sh

install -d -o postgres -g postgres -m 700 "$DIR"
touch "$LOG"
chmod 600 "$LOG"

newest=""
if compgen -G "$DIR/improvement-*.dump" > /dev/null; then
  newest=$(ls -1t "$DIR"/improvement-*.dump | head -n 1)
fi
if [ -n "${newest}" ]; then
  now=$(date +%s)
  mtime=$(stat -c %Y "$newest")
  age=$((now - mtime))
  if [ "$age" -lt "$MIN_AGE_SECONDS" ]; then
    echo "$(date -Is) SKIP ya hay copia reciente: $newest" >> "$LOG"
    if [ -x "$STATUS_HOOK" ]; then
      "$STATUS_HOOK" serverDatabase skip "Copia reciente, sin cambios" "$newest"
    fi
    exit 0
  fi
fi

stamp=$(date +%Y%m%d-%H%M)
out="$DIR/improvement-${stamp}.dump"
tmp="$DIR/.improvement-${stamp}.dump.partial"
rm -f "$tmp"

cleanup() { rm -f "$tmp"; }
trap cleanup ERR

sudo -u postgres pg_dump -Fc --no-owner --no-acl -d "$DB" -f "$tmp"
sudo -u postgres pg_restore -l "$tmp" >/dev/null
mv "$tmp" "$out"
chmod 600 "$out"
chown postgres:postgres "$out"
trap - ERR

mapfile -t olds < <(ls -1t "$DIR"/improvement-*.dump)
if [ "${#olds[@]}" -gt "$KEEP" ]; then
  for f in "${olds[@]:$KEEP}"; do
    rm -f "$f"
  done
fi

bytes=$(stat -c %s "$out")
echo "$(date -Is) OK ${bytes} bytes $out" >> "$LOG"
if [ -x "$STATUS_HOOK" ]; then
  "$STATUS_HOOK" serverDatabase ok "Copia satisfactoria (${bytes} bytes)" "$out"
fi