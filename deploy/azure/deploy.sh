#!/usr/bin/env bash
# Run on the VM, from the backend folder:   bash deploy/azure/deploy.sh [your-address.centralindia.cloudapp.azure.com]
# First time: pass your address, it creates the ".env" file with fresh random secrets (only on this VM).
# Next times: no argument. It pulls the latest code of both repositories, rebuilds what changed and restarts.
set -euo pipefail
cd "$(dirname "$0")/../.."

if [ ! -f .env ]; then
  SITE="${1:?First run: pass your address, for example refill-chirag-demo.centralindia.cloudapp.azure.com}"
  umask 077
  {
    echo "JWT_SECRET=$(openssl rand -hex 32)"
    echo "DB_PASSWORD=$(openssl rand -hex 16)"
    echo "SITE_ADDRESS=$SITE"
  } > .env
  echo ".env created (secrets are random and stay on this VM)."
fi

git pull --ff-only
if [ -d ../prescription-refill-UI/.git ]; then
  (cd ../prescription-refill-UI && git pull --ff-only)
fi

FILES="-f docker-compose.yml -f docker-compose.full.yml -f deploy/azure/docker-compose.azure.yml"
docker compose $FILES up -d --build
docker compose $FILES ps
echo
echo "Open https://$(grep '^SITE_ADDRESS=' .env | cut -d= -f2)  (the first HTTPS certificate takes up to a minute)"
