#!/usr/bin/env bash
# Executado por scripts/deploy/comando_ssh.sh, o comando forcado da chave de
# deploy, com a pasta do clone e o SHA aprovado pela CI.
set -Eeuo pipefail
umask 077

deploy_path=${1:?Informe a pasta do clone}
deploy_sha=${2:?Informe o SHA aprovado pela CI}
[[ "$deploy_sha" =~ ^[a-f0-9]{40}$ ]] || { echo 'SHA invalido.' >&2; exit 1; }
cd -- "$deploy_path"
[[ -f deploy/.env.production ]] || { echo 'Falta deploy/.env.production.' >&2; exit 1; }

# Protege tambem contra execucoes manuais e um SSH que sobreviva ao runner.
exec 9> .git/deploy-production.lock
flock -w 900 9

if [[ -n "$(git status --porcelain --untracked-files=no)" ]]; then
  echo 'O clone de producao tem alteracoes locais. Resolva-as antes do deploy.' >&2
  exit 1
fi

GIT_TERMINAL_PROMPT=0 git fetch --no-tags origin refs/heads/main </dev/null
main_sha=$(git rev-parse FETCH_HEAD)
if [[ "$deploy_sha" != "$main_sha" ]]; then
  echo 'Commit substituido na main; nenhuma alteracao aplicada.'
  echo 'DEPLOY_RESULT=skipped'
  exit 0
fi

git checkout --detach "$deploy_sha"
export GIT_SHA="$deploy_sha"
compose=(docker compose --env-file deploy/.env.production -f docker-compose.prod.yml)
"${compose[@]}" config --quiet </dev/null

# Compila antes de alterar containers em execucao. Se o build falhar, a
# aplicacao existente continua no ar.
"${compose[@]}" build backend frontend mcp </dev/null

# Guarda um dump antes de o Flyway executar migrations, inclusive quando o
# PostgreSQL estava parado mas ja tinha um volume de dados.
"${compose[@]}" up -d --no-build --wait --wait-timeout 180 postgres </dev/null
mkdir -p deploy/backups
backup="deploy/backups/pre-deploy-$(date -u +%Y%m%dT%H%M%SZ)-${deploy_sha:0:12}.sql.gz"
# A expansao ocorre dentro do container, com as credenciais do PostgreSQL.
# shellcheck disable=SC2016
if ! "${compose[@]}" exec -T postgres sh -c 'pg_dump -U "$POSTGRES_USER" "$POSTGRES_DB"' </dev/null | gzip > "$backup"; then
  rm -f -- "$backup"
  echo 'Backup falhou; deploy interrompido antes das migrations.' >&2
  exit 1
fi
echo 'Backup do banco concluido em deploy/backups.'

"${compose[@]}" up -d --no-build --wait --wait-timeout 300 </dev/null
"${compose[@]}" ps </dev/null
echo 'DEPLOY_RESULT=published'
