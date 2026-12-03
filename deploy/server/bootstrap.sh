#!/usr/bin/env bash
# Usage: sudo deploy/server/bootstrap.sh "<ssh public key for the deploy user>"
# Prepares a fresh Ubuntu 24.04 host (arm64 or amd64) for Bouleplan. Idempotent: rerun it to repair
# or to update the edge proxy and the units. Steps that need systemd, the kernel or a running Docker
# daemon are skipped with a notice when those are missing (for example in a container).
set -euo pipefail

die() { echo "error: $*" >&2; exit 1; }
log() { echo "==> $*"; }
have_systemd() { [[ -d /run/systemd/system ]]; }
docker_up() { docker info > /dev/null 2>&1; }

# Installs stdin as $1 (mode $2) when it differs; returns 0 if the file changed.
install_if_changed() {
  local dest=$1 mode=$2 tmp
  tmp=$(mktemp)
  cat > "$tmp"
  if cmp -s "$tmp" "$dest" 2> /dev/null; then rm -f "$tmp"; return 1; fi
  install -m "$mode" "$tmp" "$dest"
  rm -f "$tmp"
}

[[ $EUID -eq 0 ]] || die "run as root (sudo)"
pubkey=${1:-}
[[ $pubkey =~ ^(ssh-ed25519|ssh-rsa|ecdsa-sha2-nistp[0-9]+|sk-ssh-ed25519@openssh.com)\ [A-Za-z0-9+/=]+ ]] \
  || die "pass the deploy user's SSH public key as the only argument"
repo=$(cd "$(dirname "${BASH_SOURCE[0]}")/../.." && pwd)
export DEBIAN_FRONTEND=noninteractive

log "Packages"
apt-get update -qq
apt-get install -y -qq ca-certificates curl gnupg iptables iproute2 unattended-upgrades age rclone openssh-server > /dev/null

log "Docker Engine and the compose plugin"
if [[ ! -f /etc/apt/sources.list.d/docker.list ]]; then
  install -m 0755 -d /etc/apt/keyrings
  curl -fsSL https://download.docker.com/linux/ubuntu/gpg -o /etc/apt/keyrings/docker.asc
  chmod a+r /etc/apt/keyrings/docker.asc
  # shellcheck source=/dev/null
  codename=$(. /etc/os-release && echo "$VERSION_CODENAME")
  echo "deb [arch=$(dpkg --print-architecture) signed-by=/etc/apt/keyrings/docker.asc] https://download.docker.com/linux/ubuntu $codename stable" \
    > /etc/apt/sources.list.d/docker.list
  apt-get update -qq
fi
apt-get install -y -qq docker-ce docker-ce-cli containerd.io docker-buildx-plugin docker-compose-plugin > /dev/null

log "Docker log rotation"
install -d /etc/docker
if install_if_changed /etc/docker/daemon.json 644 <<'JSON'
{
  "log-driver": "json-file",
  "log-opts": { "max-size": "10m", "max-file": "5" }
}
JSON
then
  if have_systemd; then systemctl restart docker; else log "daemon.json changed; restart Docker yourself"; fi
fi
have_systemd && systemctl enable --now docker > /dev/null

log "Unattended security upgrades"
install_if_changed /etc/apt/apt.conf.d/20auto-upgrades 644 <<'CONF' || true
APT::Periodic::Update-Package-Lists "1";
APT::Periodic::Unattended-Upgrade "1";
CONF

log "Deploy user"
id deploy > /dev/null 2>&1 || useradd --create-home --shell /bin/bash deploy
usermod -aG docker deploy
install -d -m 700 -o deploy -g deploy /home/deploy/.ssh
touch /home/deploy/.ssh/authorized_keys
grep -qxF "$pubkey" /home/deploy/.ssh/authorized_keys || echo "$pubkey" >> /home/deploy/.ssh/authorized_keys
chown deploy:deploy /home/deploy/.ssh/authorized_keys
chmod 600 /home/deploy/.ssh/authorized_keys

log "SSH hardening"
# Ubuntu reads sshd_config.d in order and the first value wins, hence the 00- prefix.
install -d /etc/ssh/sshd_config.d
if install_if_changed /etc/ssh/sshd_config.d/00-bouleplan.conf 644 <<'CONF'
PasswordAuthentication no
KbdInteractiveAuthentication no
PubkeyAuthentication yes
PermitRootLogin no
CONF
then
  install -d -m 755 /run/sshd # sshd -t needs it, and it is gone before sshd first starts
  if sshd -t; then
    have_systemd && systemctl reload ssh
  else
    rm -f /etc/ssh/sshd_config.d/00-bouleplan.conf
    die "sshd rejected the hardening file; removed it"
  fi
fi

log "Swap file (2 GB)"
if have_systemd && ! swapon --show=NAME --noheadings | grep -q .; then
  [[ -f /swapfile ]] || { fallocate -l 2G /swapfile; chmod 600 /swapfile; mkswap /swapfile > /dev/null; }
  swapon /swapfile
  grep -q '^/swapfile ' /etc/fstab || echo '/swapfile none swap sw 0 0' >> /etc/fstab
else
  log "skipped (swap already active or no systemd)"
fi

log "Layout under /srv/bouleplan"
install -d -m 755 -o deploy -g deploy /srv/bouleplan
install -d -m 750 -o deploy -g deploy /srv/bouleplan/edge /srv/bouleplan/edge/config \
  /srv/bouleplan/prod /srv/bouleplan/prod/predeploy /srv/bouleplan/staging
install -d -m 755 -o deploy -g deploy /srv/bouleplan/edge/config/sites
install -d -m 700 -o deploy -g deploy /srv/bouleplan/backup
if [[ ! -f /srv/bouleplan/backup/config.env ]]; then
  install -m 600 -o deploy -g deploy /dev/stdin /srv/bouleplan/backup/config.env <<'CONF'
# Public age key of the backup encryption, and the bucket names on each remote.
AGE_RECIPIENT=
OCI_BUCKET=
R2_BUCKET=
CONF
fi

log "Host firewall (22, 80, 443, and the published container ports)"
install -m 755 "$repo/deploy/server/firewall.sh" /usr/local/sbin/bouleplan-firewall
if have_systemd; then
  install -m 644 "$repo/deploy/server/systemd/bouleplan-firewall.service" /etc/systemd/system/
  install -m 644 "$repo/deploy/server/systemd/bouleplan-firewall-docker.service" /etc/systemd/system/
  systemctl daemon-reload
  systemctl enable bouleplan-firewall.service bouleplan-firewall-docker.service > /dev/null
  systemctl restart bouleplan-firewall.service bouleplan-firewall-docker.service
elif iptables -L INPUT -n > /dev/null 2>&1; then
  /usr/local/sbin/bouleplan-firewall
  /usr/local/sbin/bouleplan-firewall docker
else
  log "skipped (no systemd and no netfilter access)"
fi

log "Edge proxy"
if docker_up; then
  docker network inspect edge > /dev/null 2>&1 || docker network create edge > /dev/null
  install -m 644 -o deploy -g deploy "$repo/deploy/edge/compose.yaml" /srv/bouleplan/edge/compose.yaml
  install -m 644 -o deploy -g deploy "$repo/deploy/edge/Caddyfile" /srv/bouleplan/edge/config/Caddyfile
  docker compose -f /srv/bouleplan/edge/compose.yaml up -d
  # `up -d` does not restart a running Caddy for a changed Caddyfile; a reload does. It may need a moment
  # right after the container started.
  for attempt in 1 2 3 4 5; do
    docker compose -f /srv/bouleplan/edge/compose.yaml exec -T caddy caddy reload --config /etc/caddy/Caddyfile && break
    [[ $attempt -lt 5 ]] || die "Caddy did not accept the reload"
    sleep 2
  done
else
  log "skipped (Docker daemon is not running)"
fi

log "Backup timer"
install -m 644 "$repo/deploy/server/systemd/bouleplan-backup.service" /etc/systemd/system/
install -m 644 "$repo/deploy/server/systemd/bouleplan-backup.timer" /etc/systemd/system/
if have_systemd; then
  systemctl daemon-reload
  systemctl enable --now bouleplan-backup.timer > /dev/null
else
  log "units installed; not enabled (no systemd)"
fi

log "Done. Next: add the backup settings in /srv/bouleplan/backup, then deploy from GitHub."
