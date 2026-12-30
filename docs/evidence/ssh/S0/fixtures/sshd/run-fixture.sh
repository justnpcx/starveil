#!/usr/bin/env bash
# S0 gate 1 fixture: OpenSSH 10.x on 127.0.0.1:2222 with password, publickey
# (ed25519/ecdsa/rsa + encrypted ed25519) and keyboard-interactive (UsePAM).
# Requires root (sshd), an OpenSSH install, and a local test user `svtest`.
set -euo pipefail
DIR="${STARVEIL_SSHD_FIXTURE:-/tmp/starveil-sshd}"
HERE="$(cd "$(dirname "$0")" && pwd)"
mkdir -p "$DIR" /run/sshd
cd "$DIR"

# Local test user only: fixed throwaway password, never used outside loopback.
if ! id svtest >/dev/null 2>&1; then
  useradd -m -s /bin/bash svtest
fi
echo 'svtest:SvTestPass123!' | chpasswd

gen() { local key_file="${@: -1}"; [ -f "$key_file" ] || ssh-keygen -q "$@" >/dev/null; }
gen -t ed25519 -N '' -f host_ed25519
gen -t ecdsa -b 256 -N '' -f host_ecdsa
gen -t rsa -b 3072 -N '' -f host_rsa
gen -t ed25519 -N '' -f client_ed25519
gen -t ecdsa -b 256 -N '' -f client_ecdsa
gen -t rsa -b 3072 -N '' -f client_rsa
gen -t ed25519 -N 'testpass' -f client_ed25519_enc

cat client_ed25519.pub client_ecdsa.pub client_rsa.pub client_ed25519_enc.pub > authorized_keys
chmod 644 authorized_keys
sed "s#/tmp/starveil-sshd#$DIR#g" "$HERE/sshd_config.template" > sshd_config
chmod 600 host_* client_*

if [ -f sshd.pid ] && kill -0 "$(cat sshd.pid)" 2>/dev/null; then
  echo "already running pid $(cat sshd.pid)"
else
  /usr/sbin/sshd -f "$DIR/sshd_config" -E "$DIR/sshd.log"
  echo "started sshd pid $(cat sshd.pid)"
fi
