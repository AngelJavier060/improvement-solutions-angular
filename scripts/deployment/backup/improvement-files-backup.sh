#!/bin/bash
set -euo pipefail
DIR=/var/backups/improvement-solutions
SRC=/var/lib/docker/volumes/improvement-solutions-angular_backend-uploads/_data
KEEP=5
LOG=/var/log/improvement-files-backup.log
MIN_AGE_SECONDS=$((47 * 3600))
STATUS_HOOK=/usr/local/sbin/improvement-backup-status.sh

install -d -o root -g root -m 700 "$DIR"
touch "$LOG"
chmod 600 "$LOG"

if [ ! -d "$SRC" ]; then
  echo "$(date -Is) FAIL no existe carpeta de archivos: $SRC" >>"$LOG"
  exit 1
fi

newest=""
if compgen -G "$DIR/improvement-*-uploads.tar.gz" > /dev/null; then
  newest=$(ls -1t "$DIR"/improvement-*-uploads.tar.gz | head -n 1)
fi
if [ -n "${newest}" ]; then
  now=$(date +%s)
  mtime=$(stat -c %Y "$newest")
  age=$((now - mtime))
  if [ "$age" -lt "$MIN_AGE_SECONDS" ]; then
    echo "$(date -Is) SKIP ya hay copia reciente: $newest" >>"$LOG"
    if [ -x "$STATUS_HOOK" ]; then
      "$STATUS_HOOK" serverFiles skip "Copia reciente, sin cambios" "$newest"
    fi
    exit 0
  fi
fi

stamp=$(date +%Y%m%d-%H%M)
out="$DIR/improvement-${stamp}-uploads.tar.gz"
tmp="$DIR/.improvement-${stamp}-uploads.tar.gz.partial"
rm -f "$tmp"

cleanup() { rm -f "$tmp"; }
trap cleanup ERR

tar -czf "$tmp" -C "$SRC" .
chmod 600 "$tmp"
mv "$tmp" "$out"
trap - ERR

mapfile -t olds < <(ls -1t "$DIR"/improvement-*-uploads.tar.gz)
if [ "${#olds[@]}" -gt "$KEEP" ]; then
  for f in "${olds[@]:$KEEP}"; do
    rm -f "$f"
  done
fi

bytes=$(stat -c %s "$out")
echo "$(date -Is) OK ${bytes} bytes $out" >>"$LOG"
if [ -x "$STATUS_HOOK" ]; then
  "$STATUS_HOOK" serverFiles ok "Copia satisfactoria (${bytes} bytes)" "$out"
fi