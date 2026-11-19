#!/bin/sh
# Called by GitHub Actions over SSH. The deploy key in ~/.ssh/authorized_keys is locked to this
# script (command="...",restrict), so the only thing it can do is redeploy one of the three apps.
# The target comes from the SSH command line: backend | ai | web.
set -eu

case "${SSH_ORIGINAL_COMMAND:-}" in
  backend) repo=luqmah-backend ;;
  ai)      repo=luqmah-ai ;;
  web)     repo=luqmah-web ;;
  *) echo "Unknown deploy target: '${SSH_ORIGINAL_COMMAND:-}'" >&2; exit 1 ;;
esac
service=$SSH_ORIGINAL_COMMAND

git -C "/opt/luqmah/$repo" pull --ff-only
cd /opt/luqmah/luqmah-backend/deploy
docker compose up -d --build "$service"
# Also apply changes to docker-compose.yml itself (no rebuild; unchanged services are left alone).
docker compose up -d
docker image prune -f
