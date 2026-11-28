# Deploy próprio em produção com endpoint de versão (2026-11-28)

## O que é e por que existe

A URL de produção publicada no README (`estilomarcado.samuelsantos.qzz.io`)
serve a versão da AP1, e nada no sistema diz qual commit está no ar. Na
entrevista, os autores da AP1 pediram para preservar "a simplicidade de marcar
um horário e a confiabilidade da agenda" (resposta 5,
`docs/entrevista-autores-ap1-2026-11.md`). Uma agenda confiável em produção
depende de saber o que está publicado: se uma correção chegou ao servidor, qual
migration o banco já recebeu e se o último deploy realmente terminou.

Esta especificação cobre três partes:

1. `GET /api/versao`, que informa o commit, a data do build e a versão do schema;
2. o SHA curto no rodapé do frontend, visível para quem usa o sistema;
3. um workflow de deploy que publica cada commit da `main` aprovado pela CI e
   confere, pela própria API, que o SHA publicado é o mesmo da `main`.

A nova URL pública é <https://estilomarcado-ap2.samuelsantos.qzz.io>.

## Situação encontrada no repositório

- `docker-compose.prod.yml` sobe PostgreSQL, backend, frontend e MCP numa VM
  Linux, atrás do nginx do host (TLS, rate limit e fail2ban, descritos em
  `deploy/README.md`). A atualização é manual: `git pull` e
  `docker compose ... up -d --build`.
- O backend expõe apenas `/actuator/health` e `/actuator/info`, sem conteúdo
  de versão. O JAR não guarda o SHA do commit nem a data do build.
- O Flyway aplica V1–V18 e roda sem `out-of-order`. As próximas migrations são
  criadas em paralelo por duas pessoas em faixas separadas (V100–V199 e
  V200–V299); sem `out-of-order`, uma migration de número menor que chegue
  depois de uma maior seria rejeitada no banco de produção.
- O rodapé público (`app.component.ts`) e o rodapé da barra lateral da área
  logada não mostram versão.
- A CI (`.github/workflows/ci.yml`, workflow `CI`) roda em todo push para a
  `main`. Não existe job de deploy.

## Regras de negócio

### Versão publicada

- **Commit:** vem da variável de ambiente `GIT_SHA`, gravada na imagem do
  backend no build. Sem ela, como no ambiente local, o valor é `desconhecido`.
- **Data do build:** instante em que o Maven empacotou o JAR (`build-info` do
  Spring Boot), em ISO-8601 UTC. Sem o arquivo de build, o valor é `null`.
- **Versão do schema:** a maior versão de migration aplicada com sucesso pelo
  Flyway. Com `out-of-order`, é a maior versão, não a última aplicada. Sem
  nenhuma migration aplicada, o valor é `null`.
- O endpoint é público, porque o smoke test do deploy roda sem sessão, e não
  expõe nada além desses três campos. A resposta não pode ficar em cache
  (`Cache-Control: no-store`), pois precisa refletir o deploy recém-concluído.

### Rodapé

- O frontend consulta `/api/versao` uma vez ao carregar e mostra
  `versão <SHA curto>`, com os 7 primeiros caracteres do SHA.
- O `title` do texto traz o SHA completo, a data do build e a versão do schema.
- Se o commit for `desconhecido`, não for um SHA hexadecimal ou a consulta
  falhar, o rodapé mostra `versão desconhecida`. A falha não afeta o resto da
  página.
- O texto aparece no rodapé público e no rodapé da barra lateral.

### Deploy contínuo

- Workflow separado, `.github/workflows/deploy.yml`, disparado por
  `workflow_run` quando o workflow `CI` termina.
- Roda somente quando a CI terminou com sucesso num `push` (ou execução manual)
  da `main` deste repositório. Uma pull request vinda de um fork com um branch
  chamado `main` não dispara deploy.
- `concurrency` com `cancel-in-progress`: se outro commit for aprovado durante
  um deploy, o deploy antigo é cancelado e o novo segue.
- Configuração no GitHub:

  | Nome | Tipo | Conteúdo |
  |---|---|---|
  | `DEPLOY_HOST` | secret | endereço da VM |
  | `DEPLOY_USER` | secret | usuário SSH com acesso ao Docker |
  | `DEPLOY_SSH_KEY` | secret | chave privada SSH desse usuário |
  | `DEPLOY_KNOWN_HOSTS` | secret | linha do `known_hosts` da VM (sem confiar no primeiro acesso) |
  | `DEPLOY_PATH` | secret | pasta do clone na VM |
  | `AP2_URL` | variável | URL pública, sem barra no fim |

- Se algum desses valores não existir, o job termina com um aviso
  (`::warning::`) e sucesso, sem tentar o deploy. Isso mantém os builds verdes
  enquanto o servidor não está configurado.
- Passos na VM, por SSH: `git fetch` da `main`, `git checkout --detach` no SHA
  exato aprovado pela CI e
  `GIT_SHA=<sha> docker compose --env-file deploy/.env.production -f docker-compose.prod.yml up -d --build`.
- **Smoke test:** depois do `up`, o job consulta `$AP2_URL/api/versao` em
  intervalos de 15 segundos, por até 10 minutos, até o campo `commit` ser
  igual ao SHA aprovado. Se o tempo acabar, o job falha e mostra o último SHA
  publicado.

## API

`GET /api/versao` (público)

```json
{
  "commit": "efa50b9c2b1d...",
  "dataBuild": "2026-11-28T15:04:05Z",
  "versaoSchema": "18"
}
```

## Build

- `src/backend/Dockerfile`: `ARG GIT_SHA=desconhecido` no estágio de execução,
  exportado como `ENV GIT_SHA`.
- `docker-compose.prod.yml`: `build.args.GIT_SHA: ${GIT_SHA:-desconhecido}` no
  serviço `backend`.
- `pom.xml`: execução `build-info` do `spring-boot-maven-plugin`.
- `application.yml`: `spring.flyway.out-of-order: true`.

## O que não pode quebrar

- Nenhuma regra de agendamento, disponibilidade ou permissão muda. A única
  rota liberada sem sessão é `GET /api/versao`.
- As migrations V1–V18 continuam aplicadas na mesma ordem num banco novo.
- `docker compose up --build` (desenvolvimento) continua funcionando sem
  `GIT_SHA`.
- Todos os testes existentes do backend, do frontend e do MCP continuam
  passando, e a CI continua verde sem os secrets de deploy.

## Critérios de aceite

- URL pública no README.
- Smoke test verde na CI: o workflow de deploy compara o SHA publicado em
  `/api/versao` com o da `main`.

## Fora do escopo

- Criar a VM, o DNS, o certificado e o projeto Firebase próprio, e cadastrar
  os secrets no GitHub. São tarefas de infraestrutura feitas fora do
  repositório.
- Rollback automático para o commit anterior quando o smoke test falha.
