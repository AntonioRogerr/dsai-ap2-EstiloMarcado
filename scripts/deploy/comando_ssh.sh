#!/usr/bin/env bash
# Comando forcado da chave do GitHub Actions no servidor de producao.
# Em ~/.ssh/authorized_keys do usuario de deploy:
#   command="/opt/estilo-marcado-ap2/scripts/deploy/comando_ssh.sh",restrict ssh-ed25519 AAAA... github-actions
# A chave so consegue pedir "deploy <sha>"; qualquer outro comando, inclusive
# uma sessao interativa, e recusado antes de tocar no clone.
set -Eeuo pipefail

pedido=${SSH_ORIGINAL_COMMAND:-}
if [[ ! "$pedido" =~ ^deploy\ ([a-f0-9]{40})$ ]]; then
  echo 'Comando recusado: esta chave so aceita "deploy <sha de 40 caracteres>".' >&2
  exit 1
fi
sha=${BASH_REMATCH[1]}

# O clone e a pasta que contem este script, sem depender de secret no GitHub.
clone=$(cd -- "$(dirname -- "${BASH_SOURCE[0]}")/../.." && pwd -P)

# Carrega o script inteiro antes de executa-lo: o checkout do novo commit
# reescreve scripts/deploy/producao.sh enquanto o deploy esta em andamento, e
# o bash leria o restante do arquivo ja alterado.
script=$(<"$clone/scripts/deploy/producao.sh")
exec bash -c "$script" producao.sh "$clone" "$sha"
