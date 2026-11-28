# CI/CD de produção no GitHub

O merge de uma feature na `main` dispara o workflow **CI**. Quando todos os
checks passam, **Deploy producao** conecta ao servidor por SSH, compila o
commit aprovado, salva um backup do banco, atualiza os containers e confirma
esse mesmo commit em `GET /api/versao`. Pull requests, forks, branches de
feature e CI com falha não publicam em produção.

## 1. Preparar o servidor uma vez

Siga [o guia de produção](README.md) para preparar Docker, nginx, TLS,
Firebase e MCP. O deploy automatiza a atualização dos containers; DNS,
certificados, nginx do host e fail2ban continuam sendo configurados pelo guia.

O usuário que já opera a aplicação no servidor (por exemplo, `ubuntu`)
precisa ter:

- Bash, Git, `flock` (pacote `util-linux`), `gzip`, Docker e Docker Compose
  com suporte a `up --wait` e múltiplos serviços saudáveis;
- acesso ao daemon Docker e permissão de escrita no clone;
- acesso de leitura ao repositório no GitHub, inclusive quando privado;
- os arquivos `deploy/.env.production`, `deploy/mcp/private.pem` e, quando
  Firebase estiver habilitado, `deploy/firebase/service-account.json`.

Exemplo de clone inicial, executado como esse usuário:

```bash
git clone git@github.com:AntonioRogerr/dsai-ap2-estiloMarcado.git /opt/estilo-marcado-ap2
cd /opt/estilo-marcado-ap2
cp deploy/env.production.example deploy/.env.production
chmod 600 deploy/.env.production
```

Preencha o `.env.production` com os valores reais, incluindo
`FRONTEND_URL`, `AUTH_ALLOWED_ORIGINS`, `FRONTEND_BIND`, as chaves MCP e as
credenciais do banco e e-mail. Os segredos permanecem no servidor.

Em uma instalação existente, mantenha o mesmo `COMPOSE_PROJECT_NAME`, nome
do volume PostgreSQL e portas usados na implantação atual. Trocar o nome do
projeto pode selecionar outro volume e iniciar um banco vazio. Para uma
instalação AP2 nova e independente, use um nome próprio e portas livres.

O clone de produção deve estar sem alterações em arquivos rastreados; o
script recusa sobrescrevê-las. Arquivos de ambiente, credenciais e backups
ignorados pelo Git podem permanecer no clone. Após cada deploy, o clone fica
em `HEAD` destacado no commit publicado.

## 2. Configurar a conexão SSH

O Actions usa o usuário exclusivo `deploy-estilo-ap2`, sem grupo `docker` e
sem sudo genérico. Sua chave permite somente `check` e `deploy <SHA>`; shell,
SFTP, PTY, encaminhamento de portas, agent forwarding e X11 são bloqueados.
O diretório e o `authorized_keys` pertencem a root, impedindo que essa conta
remova as restrições da própria chave.

Crie uma chave exclusiva em uma máquina confiável:

```bash
ssh-keygen -t ed25519 -C github-actions-estilo-marcado-ap2 -f ./estilo-marcado-actions -N ''
```

No servidor, um administrador instala o acesso restrito com a chave pública:

```bash
sudo bash scripts/deploy/instalar_acesso_restrito.sh \
  /opt/estilo-marcado-ap2 ubuntu ./estilo-marcado-actions.pub
```

Substitua o caminho pelo clone real e `ubuntu` pelo usuário que já opera a
aplicação. O instalador cria a conta e uma única regra sudo: chamar a rotina
fixa de deploy como esse usuário. Ele instala cópias de `acesso_ssh.py`,
`executar_restrito.py` e `producao.sh` em
`/usr/local/libexec/estilo-marcado-ap2/`, protegidas por root. O caminho do
clone e o usuário executor ficam em `/etc/estilo-marcado-ap2-deploy.json`,
também controlado por root. O cliente SSH não pode escolher outro caminho,
outro script ou outro usuário executor.

A chave privada será o secret `DEPLOY_SSH_KEY`; não a adicione ao
repositório. O workflow solicita `deploy <SHA>` e não envia scripts por SSH.
Se a rotina de deploy mudar, o administrador deve executar novamente o
instalador para atualizar as cópias protegidas no servidor.

No servidor atual, esse acesso foi instalado para o clone
`/mnt/projetos/dsai-ap2-estiloMarcado`, executando a rotina como `ubuntu`.
A chave privada está em `/home/ubuntu/.ssh/estilo-marcado-ap2-actions`;
a identificação verificada do host está em
`/home/ubuntu/.ssh/estilo-marcado-ap2-actions.known_hosts`.

Para verificar a identidade do host, consulte no console confiável do servidor:

```bash
ssh-keygen -lf /etc/ssh/ssh_host_ed25519_key.pub
```

Na máquina confiável, capture a chave e confira se a impressão digital é a
mesma do console:

```bash
ssh-keyscan -p 22 -t ed25519 SEU_HOST > known_hosts.production
ssh-keygen -lf known_hosts.production
```

Só depois dessa comparação copie o conteúdo de `known_hosts.production` para
`DEPLOY_KNOWN_HOSTS`. Ajuste `22` se o SSH usar outra porta. O workflow exige
`StrictHostKeyChecking=yes`; não cadastra automaticamente uma chave recebida
na primeira conexão.

A autenticação do servidor para fazer `git fetch` no GitHub é separada da
chave do Actions para entrar no servidor. Em repositório privado, configure
no usuário executor uma deploy key com acesso somente de leitura ao
repositório.

O alcance permitido é publicar a `main` deste projeto. A rotina ainda usa o
Docker do host; mudanças aprovadas em Dockerfile e Compose podem exercer
esses privilégios e precisam de revisão. O acesso restrito não representa
isolamento do daemon Docker. [Privilégios do Docker](https://docs.docker.com/engine/install/linux-postinstall/).

## 3. Cadastrar configuração no GitHub

No repositório, abra **Settings → Environments → New environment** e crie
`production`. Em **Deployment branches and tags**, permita somente `main`.
Para publicar automaticamente após cada merge, deixe o environment sem
revisores obrigatórios.

Cadastre os **Environment secrets**:

| Secret | Valor |
| --- | --- |
| `DEPLOY_HOST` | Hostname ou IPv4 do servidor, sem protocolo. |
| `DEPLOY_USER` | `deploy-estilo-ap2`. |
| `DEPLOY_SSH_KEY` | Conteúdo completo da chave privada, sem senha. |
| `DEPLOY_KNOWN_HOSTS` | Linha da chave do host, verificada na etapa anterior. |

`DEPLOY_PATH` não é mais usado pelo workflow: o caminho fica fixado no
servidor pelo administrador.

Cadastre as **Environment variables**:

| Variável | Valor |
| --- | --- |
| `AP2_URL` | `https://estilomarcado-ap2.samuelsantos.qzz.io` ou a URL HTTPS real de produção. |
| `DEPLOY_PORT` | Opcional; porta SSH, com padrão `22`. |

Se faltar um valor obrigatório, o workflow termina com um aviso e registra
**Deploy não executado** no resumo. Uma execução verde nesse caso indica
somente que não houve tentativa de deploy.

## 4. Proteger a main e lançar uma feature

Em **Settings → Rules → Rulesets**, proteja `main` exigindo pull request e os
checks `backend`, `frontend`, `mcp`, `duplicacao`, `seguranca` e
`cobertura-diff` do CI antes do merge.

1. Abra uma branch de feature e crie um pull request para `main`.
2. Aguarde a aprovação dos checks e faça o merge.
3. Acompanhe **Actions → CI** e depois **Actions → Deploy producao**.
4. O resumo confirma a URL e o SHA publicado. A mesma versão aparece na API:

```bash
curl -fsS https://estilomarcado-ap2.samuelsantos.qzz.io/api/versao
```

O workflow de deploy precisa estar na branch padrão do repositório para
receber `workflow_run`. Para repetir a publicação, execute **Actions → CI →
Run workflow**, selecionando `main`; todos os checks rodam novamente antes
de liberar o deploy.

## Comportamento em falhas e operação

- Um lock no GitHub e outro no servidor impedem deploys simultâneos. Um
  deploy em andamento termina antes do próximo; commits que já não são o
  topo da `main` são ignorados antes de alterar o servidor.
- O build ocorre antes de atualizar containers. Em seguida, o PostgreSQL é
  verificado e um `pg_dump` comprimido é salvo em `deploy/backups/`. Falha de
  backup impede a aplicação de migrations pela nova versão.
- O Compose espera até cinco minutos pelos healthchecks. Depois, o smoke
  test consulta a URL pública a cada 15 segundos, por até dez minutos,
  exigindo que `commit` seja exatamente o SHA aprovado pelo CI.
- Falhas de SSH, build, backup, saúde ou smoke test deixam o job vermelho.
  Consulte o log do Actions e `docker compose ... logs` no servidor.
- Há uma janela de indisponibilidade durante a recriação dos serviços. O
  deploy não faz rollback automático de imagens nem de migrations. Para
  corrigir a versão, envie um novo commit ou um revert revisado para `main`.
- Os backups são locais, ignorados pelo Git e criados com permissões
  restritas. Defina retenção e cópia externa conforme a operação do servidor;
  o workflow não os remove automaticamente.
- Alterações em nginx ou fail2ban exigem aplicação no host conforme
  [o guia de produção](README.md#8-atualizacao-novas-versoes).

Referências: [evento workflow_run](https://docs.github.com/en/actions/reference/workflows-and-actions/events-that-trigger-workflows#workflow_run),
[concorrência no Actions](https://docs.github.com/en/actions/how-tos/write-workflows/choose-when-workflows-run/control-workflow-concurrency)
e [docker compose up --wait](https://docs.docker.com/reference/cli/docker/compose/up/).
