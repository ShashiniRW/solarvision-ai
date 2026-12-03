#!/bin/sh
# Nightly PostgreSQL backup for SolarVision AI (runs in the db-backup container).
# One compressed dump per night in ./backups on the server; dumps older than
# BACKUP_KEEP_DAYS are deleted. Restore steps: see "Backups" in the README.
set -u

BACKUP_DIR=/backups
KEEP_DAYS=${BACKUP_KEEP_DAYS:-14}
# 21:00 UTC = 02:30 in Sri Lanka: a quiet time, before the 03:00 demo reset
RUN_AT_UTC=${BACKUP_TIME_UTC:-21:00}

# stop at once when Docker stops the container
trap 'exit 0' TERM INT

log() {
    echo "$(date -u '+%Y-%m-%d %H:%M:%S UTC') $*"
}

backup() {
    file="$BACKUP_DIR/solarvision-$(date -u '+%Y-%m-%dT%H%MZ').dump"
    # write to a temporary name first: a half-written dump is never mistaken for a good one
    if pg_dump --format=custom --file="$file.tmp"; then
        mv "$file.tmp" "$file"
        log "backup written: $file ($(du -h "$file" | cut -f1))"
    else
        rm -f "$file.tmp"
        log "BACKUP FAILED" >&2
    fi
    # keep only the last KEEP_DAYS days
    find "$BACKUP_DIR" -name 'solarvision-*.dump' -mtime +"$((KEEP_DAYS - 1))" -exec rm -f {} \;
}

mkdir -p "$BACKUP_DIR"
log "backup service started: every day at $RUN_AT_UTC UTC, keeping $KEEP_DAYS days"

# first start: make one backup at once, so there is always at least one
if ! ls "$BACKUP_DIR"/solarvision-*.dump >/dev/null 2>&1; then
    backup
fi

while true; do
    if [ "$(date -u '+%H:%M')" = "$RUN_AT_UTC" ]; then
        backup
        sleep 61 & wait $!   # leave this minute, so the backup runs only once
    fi
    sleep 30 & wait $!
done
