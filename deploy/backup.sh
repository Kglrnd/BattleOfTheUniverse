#!/usr/bin/env sh
# Nightly database backup for a docker compose deployment (see deploy/ORACLE.md, step 10).
#
# Dumps the Postgres database from the running `postgres` service into a gzip file under
# $BACKUP_DIR and deletes dumps older than $KEEP_DAYS days. Run from cron, e.g.:
#   15 3 * * * /home/ubuntu/BattleOfTheUniverse/deploy/backup.sh >> /home/ubuntu/backups/backup.log 2>&1
#
# Restore (stops the game briefly, replaces ALL current data with the dump):
#   docker compose stop backend
#   gunzip -c ~/backups/botu-YYYY-MM-DD_HHMM.sql.gz | docker compose exec -T postgres \
#     psql -U battleoftheuniverse -d battleoftheuniverse --single-transaction -v ON_ERROR_STOP=1
#   docker compose start backend
# (The dump is taken with --clean --if-exists, so it drops and recreates the tables itself.)
set -eu

REPO_DIR="${REPO_DIR:-$(cd "$(dirname "$0")/.." && pwd)}"
BACKUP_DIR="${BACKUP_DIR:-$HOME/backups}"
KEEP_DAYS="${KEEP_DAYS:-14}"

mkdir -p "$BACKUP_DIR"
target="$BACKUP_DIR/botu-$(date +%Y-%m-%d_%H%M).sql.gz"

cd "$REPO_DIR"
docker compose exec -T postgres \
    pg_dump -U battleoftheuniverse -d battleoftheuniverse --clean --if-exists \
    | gzip > "$target.tmp"
mv "$target.tmp" "$target"

find "$BACKUP_DIR" -name 'botu-*.sql.gz' -mtime +"$KEEP_DAYS" -delete
echo "$(date -Is) backup written: $target ($(du -h "$target" | cut -f1))"
