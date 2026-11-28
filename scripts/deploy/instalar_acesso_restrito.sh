#!/usr/bin/env bash
# Uso: sudo bash scripts/deploy/instalar_acesso_restrito.sh CLONE OWNER CHAVE_PUBLICA
set -Eeuo pipefail
[[ $EUID == 0 && $# == 3 ]] || { echo 'Execute como root, com CLONE OWNER CHAVE_PUBLICA.' >&2; exit 1; }
deploy_path=$(realpath -- "$1")
deploy_owner=$2
public_key=$(realpath -- "$3")
source_dir=$(cd -- "$(dirname -- "${BASH_SOURCE[0]}")" && pwd)
deploy_user=deploy-estilo-ap2
deploy_home=/var/lib/deploy-estilo-ap2
libexec=/usr/local/libexec/estilo-marcado-ap2
[[ "$deploy_path" =~ ^/[a-zA-Z0-9_./-]+$ && -d "$deploy_path/.git" ]]
[[ "$deploy_owner" =~ ^[a-z_][a-z0-9_-]*$ && "$deploy_owner" != root ]]
getent passwd "$deploy_owner" >/dev/null
ssh-keygen -lf "$public_key" >/dev/null
[[ $(wc -l < "$public_key") == 1 && $(cut -d ' ' -f 1 "$public_key") == ssh-ed25519 ]]
command -v flock >/dev/null
command -v visudo >/dev/null

if id "$deploy_user" >/dev/null 2>&1; then
  [[ $(getent passwd "$deploy_user" | cut -d: -f6) == "$deploy_home" ]]
  [[ $(id -Gn "$deploy_user") == "$deploy_user" ]]
else
  useradd --system --user-group --create-home --home-dir "$deploy_home" --shell /bin/sh "$deploy_user"
fi
passwd -l "$deploy_user" >/dev/null

install -d -o root -g root -m 0755 "$libexec"
install -o root -g root -m 0755 "$source_dir/acesso_ssh.py" "$libexec/ssh.py"
install -o root -g root -m 0755 "$source_dir/executar_restrito.py" "$libexec/deploy.py"
install -o root -g root -m 0644 "$source_dir/producao.sh" "$libexec/producao.sh"
config_tmp=$(mktemp)
sudoers_tmp=$(mktemp)
trap 'rm -f -- "$config_tmp" "$sudoers_tmp"' EXIT
python3 - "$deploy_owner" "$deploy_path" > "$config_tmp" <<'PY'
import json, sys
print(json.dumps({"owner": sys.argv[1], "path": sys.argv[2]}))
PY
install -o root -g root -m 0644 "$config_tmp" /etc/estilo-marcado-ap2-deploy.json
printf '%s ALL=(%s) NOPASSWD: NOSETENV: %s/deploy.py\n' "$deploy_user" "$deploy_owner" "$libexec" > "$sudoers_tmp"
visudo -cf "$sudoers_tmp"
install -o root -g root -m 0440 "$sudoers_tmp" /etc/sudoers.d/estilo-marcado-ap2-deploy

# O usuario nao consegue trocar a chave nem remover o comando forcado.
chown root:root "$deploy_home"
chmod 0755 "$deploy_home"
install -d -o root -g root -m 0755 "$deploy_home/.ssh"
{ printf 'restrict,command="%s/ssh.py" ' "$libexec"; cat "$public_key"; } > "$deploy_home/.ssh/authorized_keys"
chown root:root "$deploy_home/.ssh/authorized_keys"
chmod 0644 "$deploy_home/.ssh/authorized_keys"
echo "Acesso instalado: $deploy_user; comandos permitidos: check e deploy <SHA>."
