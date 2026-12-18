#!/usr/bin/env bash
# Run ONCE on the new VM (over SSH): adds a little swap memory, installs Docker and git.
set -euo pipefail

# 2 GB of swap: a safety net, so a short memory peak does not kill a container.
if ! swapon --show | grep -q /swapfile; then
  sudo fallocate -l 2G /swapfile
  sudo chmod 600 /swapfile
  sudo mkswap /swapfile
  sudo swapon /swapfile
  echo '/swapfile none swap sw 0 0' | sudo tee -a /etc/fstab > /dev/null
fi

# Docker's own install script (installs Docker Engine and the compose plugin).
curl -fsSL https://get.docker.com | sudo sh
sudo usermod -aG docker "$USER"
sudo apt-get install -y git

echo
echo "Docker is installed. Log out and log in again (exit, then ssh again) so the docker command works without sudo."
