# Relatório final da AP2: Estilo Marcado

Data de fechamento: 30/11/2026 (horário de Brasília). Último commit medido na
`main`: `a5a8f8d`. Base da AP1: `6d92a36` (20/10/2026).

Dupla: Antonio Roger (`AntonioRogerr`) e Polyana Moraes (`polysamo`).
Especificação deste documento: `SPEC/2026-11-30-relatorio-final.md`.

## 1. Resumo

**O que herdamos.** Pelo `cloc`, a AP1 tinha cerca de 23 mil linhas: um
sistema de agendamento para salões com backend Java 21/Spring Boot,
PostgreSQL com Flyway, frontend Angular 20 e um servidor MCP em Python. Esse
código já tinha a sequência serviço → profissional → horário, o motor de
disponibilidade, a proteção contra reservas simultâneas (restrição `EXCLUDE`
no banco), as permissões por perfil e filial e o snapshot de preço e duração
na reserva. Não havia CI, deploy automático nem forma de registrar se o
cliente compareceu.

**O que entregamos.** Entre 27 e 30/11/2026 foram 296 commits na `main` e 12
PRs mergeados. Treze issues foram fechadas, cobrindo seis frentes:

- **Processo e infraestrutura:** CI com seis checks (backend, frontend, MCP,
  duplicação, segredos e cobertura do diff); deploy automático da `main`
  para a produção da AP2, com backup do banco antes das migrations; o
  endpoint `/api/versao`.
- **Comparecimento:** status `REALIZADO` e `NAO_COMPARECEU`, registro na
  agenda da equipe, correção do painel e relatório de comparecimento com CSV.
- **Catálogo:** categorias e variações de serviço (opções de corte), fotos
  com miniaturas, e preço e duração por profissional.
- **Fidelidade:** regras versionadas por estabelecimento, com simulação e
  impacto; carteira de pontos com extrato, validade, expiração, painel e CSV.
- **Regressão:** testes do núcleo de agenda feitos antes das mudanças nela.

Ficaram abertas 16 issues (seção 2.3). Pelo `cloc --diff`, entraram 29.535
linhas de código novas. A meta da disciplina era 100 mil e não foi atingida.

## 2. O que foi feito

### 2.1 PRs mergeados, por funcionalidade

Comando: `gh pr list --state merged --limit 100 --json number,title,author,mergedAt,closingIssuesReferences`

| Funcionalidade | PR | Autor | Merge | Fecha |
|---|---|---|---|---|
| Deploy e versão | #30 Deploy próprio em produção com endpoint de versão | polysamo | 28/11 | #5 |
| Deploy e versão | #31 README aponta a produção para a URL da AP2 | polysamo | 28/11 | — |
| Registro de sessão | #32 Registra a sessão do Claude Code de 2026-11-28 | polysamo | 29/11 | — |
| Agenda (regressão) | #34 Testes de regressão do núcleo de agenda | AntonioRogerr | 29/11 | #28 |
| Comparecimento | #35 Status de comparecimento: REALIZADO e NAO_COMPARECEU | AntonioRogerr | 29/11 | #8 |
| Comparecimento | #38 Marcação de comparecimento na agenda e correção do painel | AntonioRogerr | 30/11 | #9 |
| Comparecimento | #39 Relatório de comparecimento | AntonioRogerr | 30/11 | #10 |
| Catálogo | #33 Categorias e variações de serviço (opções de corte) | polysamo | 29/11 | #11 |
| Catálogo | #36 Fotos e descrição rica das opções de corte | polysamo | 30/11 | #12 |
| Catálogo | #37 Preço e duração por profissional habilitado | polysamo | 30/11 | #13 |
| Fidelidade | #40 Programa de fidelidade: regras por estabelecimento | AntonioRogerr | 01/12 UTC | #16 |
| Fidelidade | #41 Carteira e extrato de pontos | AntonioRogerr | 01/12 UTC | #17 |

Os merges marcados como 01/12 UTC aconteceram na noite de 30/11 no horário de
Brasília.

### 2.2 Issues fechadas

Comando: `gh issue list --state all --limit 100 --json number,title,state,assignees`

| Issue | Título | Responsável | Como entrou na `main` |
|---|---|---|---|
| #2 | Primeiras impressões do projeto herdado | AntonioRogerr | Commits diretos em 27/11, sem PR |
| #3 | Registrar entrevista com os autores da AP1 | AntonioRogerr | Commits diretos em 27/11, sem PR |
| #4 | CI no GitHub Actions com quality gates | AntonioRogerr | Commits diretos em 27/11, sem PR |
| #5 | Deploy próprio em produção com endpoint de versão | polysamo | PR #30 e ajustes diretos em 28/11 |
| #8 | Status de comparecimento | AntonioRogerr | PR #35 |
| #9 | Marcação de comparecimento na agenda | AntonioRogerr | PR #38 |
| #10 | Relatório de comparecimento | AntonioRogerr | PR #39 |
| #11 | Categorias e variações de serviço | polysamo | PR #33 |
| #12 | Fotos e descrição rica das opções de corte | polysamo | PR #36 |
| #13 | Preço e duração por profissional | polysamo | PR #37 |
| #16 | Regras de fidelidade por estabelecimento | AntonioRogerr | PR #40 |
| #17 | Carteira e extrato de pontos | AntonioRogerr | PR #41 |
| #28 | Testes de regressão do núcleo de agenda | AntonioRogerr | PR #34 |

### 2.3 Issues abertas e motivo

| Issue | Título | Responsável | Motivo |
|---|---|---|---|
| #1 | Regras da AP2 e meta de 100 mil linhas | dupla | Issue fixada de regras; não é para fechar |
| #6 | Script de métricas da AP2 | AntonioRogerr | Liberada desde 27/11; não foi iniciada no prazo |
| #7 | Proteção da main, templates e verificação de trailers | polysamo | Liberada desde 27/11; não foi iniciada. A `main` segue sem proteção (seção 4) |
| #14 | Vitrine de opções de corte no fluxo do cliente | polysamo | Liberada desde 30/11 (#11 e #13 fechadas); não foi iniciada |
| #15 | Gestão do catálogo de opções pelo administrador | polysamo | Liberada desde 30/11; não foi iniciada |
| #18 | Recompensas e resgate | AntonioRogerr | Depende da #17, fechada só no fim de 30/11 |
| #19 | Telas de fidelidade e níveis | AntonioRogerr | Depende da #18 |
| #20 | Código e link de indicação | polysamo | Liberada; não foi iniciada |
| #21 | Liberação do benefício da indicação | polysamo | Depende da #20 |
| #22 | Telas de indicação e relatório | polysamo | Depende da #20 e da #21 |
| #23 | Reserva para eventos: backend | AntonioRogerr | Liberada; não foi iniciada |
| #24 | Reserva para eventos: frontend | polysamo | Depende da #23 |
| #25 | Notificações dos novos eventos | polysamo | Depende da #21 e da #23 |
| #26 | Ferramentas MCP para as novas funcionalidades | AntonioRogerr | Depende da #23 |
| #27 | Testes E2E (Playwright) | polysamo | Depende da #14, #19, #22 e #24 |
| #29 | Auditoria do catálogo e da fidelidade | polysamo | Depende da #15 |

## 3. Métricas medidas

Todos os comandos rodaram na raiz do repositório, com a `main` em `a5a8f8d`.

### 3.1 Linhas novas (`cloc --diff`)

As duas árvores foram exportadas com `git archive`, sem `prompts/sessoes`, e
comparadas pelo `cloc` 2.04 (pacote npm `cloc@2.4.0-cloc`):

```bash
git archive 6d92a36 -- . ':!prompts/sessoes' | tar -x -C base
git archive main    -- . ':!prompts/sessoes' | tar -x -C main
npx --yes cloc@2.4.0-cloc --diff base main \
  --exclude-dir=node_modules,build,dist,target,.angular,coverage \
  --not-match-f='(package-lock\.json|yarn\.lock|pnpm-lock\.yaml|poetry\.lock|uv\.lock)$'
```

| Linguagem | Arquivos novos | Código adicionado | Modificado | Removido |
|---|---:|---:|---:|---:|
| Java (src e testes) | 246 | 20.036 | 93 | 337 |
| TypeScript | 33 | 3.613 | 51 | 7 |
| Markdown | 14 | 2.226 | 31 | 1 |
| JavaScript (testes do frontend) | 18 | 2.008 | 13 | 278 |
| Python | 11 | 871 | 0 | 0 |
| YAML | 3 | 321 | 10 | 0 |
| SQL | 10 | 261 | 0 | 0 |
| Shell, Maven, JSON, TOML, CSS, SVG, Dockerfile | 6 | 199 | 14 | 0 |
| **Total** | **341** | **29.535** | **212** | **623** |

Pelo `cloc`, também entraram 5.301 linhas em branco e 2.149 de comentário.
A meta era 100 mil linhas novas: o medido é **29,5% da meta**.

Para comparação, o `git diff` sem sessões nem lockfiles conta 37.411 linhas
inseridas e 4.357 removidas em 424 arquivos. A maior remoção (4.042 linhas) é
o commit `ec0cbc4`, que apagou cópias de testes que nenhuma suíte executava.

```bash
git diff --shortstat 6d92a36..main -- . ':!prompts/sessoes' ':!**/package-lock.json'
```

### 3.2 Duplicação (`jscpd` 4.0.5)

```bash
npx --yes jscpd@4.0.5 --config .jscpd.json src tests scripts
python scripts/ci/duplicacao_codigo_novo.py --relatorio jscpd-relatorio/jscpd-report.json \
  --base 6d92a3653d682810b50e7c09b03426655491e77f --limite 5
```

| Escopo | Linhas | Duplicadas | % | Limite |
|---|---:|---:|---:|---:|
| Repositório inteiro (567 arquivos, 300 clones) | 57.625 | 2.475 | 4,30% | — |
| Linhas adicionadas desde a AP1 | 29.135 | 1.344 | **4,61%** | 5% |

No Windows, o `jscpd` com o `.jscpd.json` não gerou relatório sem as pastas
na linha de comando. As pastas passadas são as mesmas do campo `path` do
arquivo de configuração.

### 3.3 Trailers `Agent:` e `Spec:`

Contei os commits de `6d92a36..main` cujo corpo tem as linhas `Agent: ...` e
`Spec: ...` (script Python sobre `git show -s --format=%B <sha>`):

| Medida | Valor |
|---|---:|
| Commits no período | 296 |
| Com `Agent:` | 291 (98,3%) |
| Com `Spec:` | 291 (98,3%) |
| Com os dois | 291 (98,3%) |

Os cinco commits sem trailer são ajustes manuais de deploy feitos
diretamente na `main` em 28/11: `6e1b661`, `ce38599`, `afcf357`, `67c4f73`
e `2a43927`.

### 3.4 Dias com commit e tamanho dos commits

```bash
git log --format=%ad --date=short 6d92a36..main | sort | uniq -c
git show --numstat --format= <sha>   # soma de adicionadas + removidas por commit
```

| Dia | Commits |
|---|---:|
| 27/11 (sexta) | 13 |
| 28/11 (sábado) | 84 |
| 29/11 (domingo) | 89 |
| 30/11 (segunda) | 110 |

- **4 dias com commit**: três na semana de 23 a 29/11 e um na de 30/11.
- **Mediana de linhas por commit:** 146 em todos os commits. Sem os commits
  de sessão e sem lockfiles, a mediana é 137 em 282 commits.
- **7 commits acima de 400 linhas** (sem sessão e lockfile): `ec0cbc4`
  (4.042, remoção de testes copiados), `6e1b661` (771), `afcf357` (735),
  `f208116` (480), `0f10bed` (455), `a33cac4` (452) e `bbaf972` (405).

### 3.5 Commits por pessoa

```bash
git log --format=%an 6d92a36..main | sort | uniq -c
```

| Pessoa | Commits | % |
|---|---:|---:|
| Antonio Roger | 208 | 70,3% |
| Polyana Moraes | 88 | 29,7% |

A meta era de pelo menos 30% dos commits para cada integrante. A Polyana
ficou 0,3 ponto abaixo; faltou 1 commit.

### 3.6 Merges por PR

```bash
gh api repos/AntonioRogerr/dsai-ap2-EstiloMarcado/commits/<sha>/pulls \
  --jq '[.[] | select(.merged_at != null) | .number]'
```

Dos 296 commits, **266 (89,9%)** estão associados a um PR mergeado e **30
(10,1%)** chegaram à `main` sem PR: 13 do Antonio em 27/11 (issues #2, #3 e
#4) e 17 da Polyana em 28/11 (deploy e versão, incluindo os cinco ajustes
manuais). A meta era 100% dos merges por PR aprovado.

### 3.7 Segredos e vulnerabilidades

```bash
gitleaks git --no-banner --redact --exit-code 1 .     # gitleaks 8.24.2, a versão do CI
npm --prefix src/frontend audit --json
```

| Verificação | Resultado |
|---|---|
| gitleaks (histórico inteiro, 565 commits incluindo os da AP1) | **Nenhum vazamento**. O `.gitleaksignore` tem 25 achados revisados, todos falsos positivos dos logs de sessão |
| npm audit (frontend) | **0 críticas**, 4 altas, 16 moderadas (20 no total) |

O CI barra só vulnerabilidades críticas (`npm audit --audit-level=critical`).

### 3.8 CI na `main`

```bash
gh run list --branch main --limit 30 --json workflowName,conclusion,headSha,createdAt,event
```

| Workflow | Execuções | Sucesso | Falha | Ignorado |
|---|---:|---:|---:|---:|
| CI | 15 | 13 (86,7%) | 2 | 0 |
| Deploy producao | 15 | 12 | 1 | 2 |

- As duas falhas do CI (`afcf357` e `67c4f73`, ambos em 28/11) vieram de
  ajustes empurrados direto na `main`. Os dois deploys ignorados são desses
  mesmos commits: o deploy só roda quando o CI passa.
- A falha de deploy (`eed23d4`, 28/11) aconteceu antes de o clone de
  produção ser acertado.
- **O último commit (`a5a8f8d`) passou no CI e no deploy.**

### 3.9 Produção

```bash
curl -s -o /dev/null -w "%{http_code} %{time_total}s\n" https://estilomarcado-ap2.samuelsantos.qzz.io/
curl -s https://estilomarcado-ap2.samuelsantos.qzz.io/api/versao
```

| Verificação | Resultado |
|---|---|
| URL de produção | HTTP 200 em 0,31 s |
| `/api/versao` | `{"commit":"a5a8f8dcc42405620e0109b97bfde3b41f9716d9","dataBuild":"2026-12-01T01:31:46.661Z","versaoSchema":"204"}` |
| Commit publicado = topo da `main` | **Sim** (`a5a8f8d`) |

### 3.10 Metas da disciplina e valores medidos

| Meta (issue #1) | Medido | Atingida |
|---|---|---|
| 100 mil linhas novas | 29.535 (`cloc`) | Não |
| Duplicação ≤ 5% | 4,61% no código novo | Sim |
| 80% dos commits com `Agent:`/`Spec:` | 98,3% | Sim |
| 2 dias por semana com commit e mediana < 400 | 4 dias em duas semanas (3 + 1); mediana 146 | Na primeira semana sim; na segunda só houve 30/11 |
| Sessão salva em todos os dias com commit de agente | Sessões de 27, 28, 29 e 30/11 em `prompts/sessoes/` | Sim |
| ≥ 30% dos commits para cada integrante | 70,3% / 29,7% | Não (por 1 commit) |
| CI verde no último commit e em 80% dos builds | Último verde; 86,7% | Sim |
| 100% dos merges por PR aprovado | 89,9% | Não |
| Zero segredos e alertas críticos | 0 vazamentos, 0 críticas | Sim |
| Produção no ar | HTTP 200 e commit certo | Sim |
| Custo registrado em todas as sessões | 14 arquivos `.tokens.json` | Sim |
| Diff coverage ≥ 70% | O job `cobertura-diff` (limite 70%) passou nos 12 PRs mergeados; o total do período não foi medido | Por PR, sim |

Comando da última linha: `gh pr list --state merged --json number,statusCheckRollup`.

## 4. Revisão de código (`6d92a36..main`)

Escopo: o diff sem `prompts/sessoes`, lockfiles e arquivos gerados. São 424
arquivos: backend (Java), 10 migrations, frontend (Angular), CI e deploy. O
código do MCP (`src/mcp`) não mudou. As pré-reservas que ele cria mudaram
pelo lado do backend.

Os critérios foram correção (sobretudo a proteção contra agendamentos
sobrepostos), segurança (permissões por perfil e filial, validação e
segredos), qualidade (duplicação, código morto e mudanças localizadas) e
migrations.

### 4.1 Achados confirmados

Cada linha abaixo foi conferida no código ou com um comando.

| Severidade | Área | Arquivo:linha | Problema | Sugestão |
|---|---|---|---|---|
| Média | CI/processo | `main` do repositório (`gh api repos/AntonioRogerr/dsai-ap2-EstiloMarcado/branches/main --jq .protected` → `false`; 0 rulesets) | A `main` não tem proteção. 30 commits entraram sem PR, e dois deles (`afcf357` e `67c4f73`) quebraram o CI na `main` | Criar o ruleset descrito em `deploy/CI_CD.md` §4: exigir PR e os seis checks (issue #7) |
| Média | Deploy | `scripts/deploy/producao.sh:45` | O backup antes do deploy é só o `pg_dump`. As fotos do catálogo ficam no volume `fotos_catalogo` (`docker-compose.prod.yml:101`) e não entram no backup. Depois de um restore, as fotos podem faltar ou ficar órfãs | Copiar o volume das fotos (`tar`) junto com o dump e documentar a restauração conjunta |
| Média | Backend (fidelidade) | `src/backend/src/main/java/br/ufpa/dsai/estilomarcado/fidelidade/PontosDoAtendimentoService.java:58` | O cálculo passa `variacaoId = null` porque a reserva não grava a variação escolhida. Um bônus por variação pode ser publicado (V102), mas nunca credita. O bônus por categoria usa a categoria atual do serviço, não a do dia da reserva | Gravar variação e categoria na reserva (previsto para a vitrine, #14). Até lá, avisar na tela de regras que o bônus por variação ainda não vale |
| Baixa | Backend (fidelidade) | `src/backend/src/main/java/br/ufpa/dsai/estilomarcado/fidelidade/carteira/Movimento.java:34` | O estorno sempre retira o valor inteiro do crédito, mesmo quando os pontos dele já expiraram. Atendimento corrigido para falta depois da expiração deixa saldo negativo por pontos que o cliente nunca pôde usar. É o comportamento da SPEC da carteira | Estornar só o que resta do lote do próprio crédito mais o que foi gasto, ou deixar a regra explícita para a equipe |
| Baixa | Migrations | `V102__regras_de_fidelidade.sql:50`, `V103__bonus_por_categoria.sql:5` | `variacao_id` e `categoria_id` não têm chave estrangeira, porque numa base nova essas migrations rodam antes da V200 e da V201. A integridade fica só na aplicação | Migration nova com `FOREIGN KEY ... NOT VALID` seguida de `VALIDATE CONSTRAINT` |
| Baixa | Migrations/config | `src/backend/src/main/resources/application.yml:17` | `spring.flyway.out-of-order: true`. Produção aplicou V200–V204 antes de V100–V104, e uma base nova aplica na ordem numérica. Hoje as migrations são independentes, mas uma futura que dependa da ordem pode divergir entre os ambientes | Numerar as próximas migrations acima de V204 e desligar o `out-of-order` |
| Baixa | Frontend | `.github/workflows/ci.yml:185` | `npm audit` mostra 4 vulnerabilidades altas e 16 moderadas. O CI barra só as críticas | Rodar `npm audit fix` e revisar os alertas do Dependabot (`.github/dependabot.yml` já existe) |
| Baixa | Deploy | `deploy/env.production.example:13`, `:30-31` | O exemplo traz `FRONTEND_URL` com o domínio da AP1 e `MCP_ISSUER`/`MCP_AUDIENCE` com valores de desenvolvimento. O compose sobrescreve esses dois, mas o exemplo engana quem instala | Usar o domínio da AP2 e remover as duas linhas do MCP |
| Baixa | Deploy | `scripts/deploy/comando_ssh.sh` | Código morto: o instalador (`instalar_acesso_restrito.sh`) usa `acesso_ssh.py` como comando forçado, e nada referencia `comando_ssh.sh` | Remover o arquivo |
| Baixa | Deploy (docs) | `deploy/CI_CD.md:84-87` | O documento público traz o caminho do clone, o usuário e o local da chave privada no servidor de produção | Mover esses dados para a documentação interna do servidor |
| Baixa | Backend (fidelidade) | `src/backend/src/main/java/br/ufpa/dsai/estilomarcado/fidelidade/carteira/ReprocessamentoDePontos.java:21` | O reprocessamento só olha registros dos últimos 7 dias. Se o servidor ficar parado mais tempo depois de uma falha no crédito, esses atendimentos ficam sem pontos | Expor a janela em configuração ou criar um reprocessamento manual por período |

### 4.2 A confirmar

Estes pontos não foram verificados até o fim e ficam como hipóteses:

- **Tarefas agendadas com mais de uma instância.** Há 6 métodos
  `@Scheduled` e nenhum lock distribuído (ShedLock ou advisory lock). A
  expiração e o reprocessamento da carteira travam a linha e são
  idempotentes. As outras tarefas não foram conferidas para execução
  paralela. Hoje a produção roda uma instância só.
- **Código antigo sobre schema novo no rollback.** Voltar o backend a um
  commit anterior deixa no banco migrations que o código antigo não
  conhece. A configuração padrão do Flyway ignora migrations "futuras", e as
  colunas novas aceitam nulo, mas isso não foi testado.
- **Dados pessoais nos logs de sessão.** O gitleaks não acha segredos em
  `prompts/sessoes/`, mas os JSONL não foram revisados em busca de nomes,
  e-mails ou dados de clientes.
- **Cobertura total do período.** Só a cobertura por PR foi medida (seção
  3.10).

### 4.3 Avaliação por área

**Backend.** Ninguém reescreveu módulo: cada funcionalidade entrou num
pacote próprio (`catalogo/condicao`, `catalogo/foto`, `fidelidade`,
`fidelidade/carteira`, `relatorio`) com mudanças pequenas nos serviços
existentes. A reserva continua gravando o snapshot (`servicoNome`,
`precoAcordado`, `duracaoMinutos`), agora com o preço e a duração do
profissional escolhido. A carteira roda depois do commit do registro de
comparecimento, numa transação própria, e por isso não interfere na agenda.

**Proteção contra sobreposição.** Continua no banco: a restrição
`ex_atendimento_ocupacao` (V12) e o `EXCLUDE ... WHERE (ativa)` de
`agenda_ocupacao` (V17). A V100 mantém atendimentos com resultado
(`REALIZADO` ou `NAO_COMPARECEU`) ocupando a agenda, para que uma correção
nunca colida com outra reserva. A duração por profissional (V204) entra pela
duração gravada no atendimento, que o gatilho copia para a ocupação.
Conferido com `ConcorrenciaDasCondicoesTest`, `ReservasSimultaneasTest`,
`DisputaPelaAgendaTest` e `ConcorrenciaDaCarteiraTest`.

**Segurança.** `SegurancaConfig` só abriu rotas `GET` públicas: catálogo,
variações, fotos, versão e resumo público da fidelidade. Nessas rotas o
serviço esconde o que está inativo (`FotoVariacaoService.visivelAoPublico`,
`VariacaoServicoService.listarPublicas`). As outras rotas conferem perfil e
filial no serviço, e há testes de matriz de acesso para cada módulo
(`regressao/Permissoes*Test`, `PermissoesDaCarteiraTest`,
`PermissoesDoProgramaTest`, `PermissoesDeComparecimentoTest`). O upload de
foto valida o tipo pelos bytes iniciais, o tamanho (2 MB) e as dimensões, e
regrava a imagem sem EXIF. O nginx e o Spring limitam a requisição a 3 MB.

**Migrations.** São dez, todas aditivas. Só a V100 troca uma restrição
existente (`ck_atendimento_status`). Há CHECKs para cada combinação válida
de campos, e as tabelas novas têm índices parciais.

**Frontend.** As telas novas usam funções de apresentação puras
(`*-apresentacao.ts`, `fidelidade-carteiras.ts`, `relatorio-comparecimento.ts`)
testadas com `node --test`. As rotas novas usam os guards que já existiam
(`equipeGuard`, `administradorGuard`).

**CI e deploy.** O deploy só publica commits da `main` com CI verde. A
chave SSH do Actions só pode chamar `deploy <SHA>`, e o servidor confere se
o SHA ainda é o topo da `main`. Antes das migrations, o deploy faz o backup
do banco; depois, confere o commit publicado em `/api/versao`.

### 4.4 Pontos fortes

- Toda funcionalidade tem uma SPEC datada em `SPEC/`, commitada antes do
  código.
- Concorrência tratada no banco (restrições, travas de linha, índices
  únicos parciais) e testada com disputas reais em PostgreSQL
  (`regressao.Largada`).
- A idempotência da carteira vem do estado do atendimento, não do evento:
  evento repetido, fora de ordem ou reprocessado chega sempre ao mesmo
  resultado.
- Os testes de regressão do núcleo de agenda (#28) entraram antes das
  mudanças na agenda.
- Duplicação abaixo de 5% no código novo, com o limite verificado no CI.

### 4.5 Testes que pegam a regressão

Para três mudanças importantes, a regra foi desfeita numa worktree
temporária fora do repositório, criada a partir da `main`. Depois, só a
classe de teste da mudança rodou, primeiro sem a alteração e depois com ela.
A worktree foi apagada no fim (`git worktree remove --force` e `git worktree
prune`; `git worktree list` mostra só o clone principal).

```bash
git worktree add --detach <pasta-temporaria> main
mvn -q -f <pasta-temporaria>/src/backend/pom.xml test -Dtest=<Classe> -Djacoco.skip=true
```

| Mudança (issue) | O que foi revertido | Classe de teste | Na `main` | Com a reversão |
|---|---|---|---|---|
| Duração por profissional (#13) | `CondicoesEfetivas.combinar` volta a usar só a duração do serviço | `CondicoesDoAtendimentoTest` | 7/7 passam | **3 falham** (`cadaCampoDoProfissionalSobrepoeSoOProprioCampo`, `paraBuscaAsCondicoesDoParServicoProfissional`, `porProfissionalResolveTodosNumaConsultaSo`: esperado 60/45, obtido 30) |
| Pendência de registro de comparecimento (#8/#9) | `Atendimento.pendenteDeRegistro` deixa de exigir que o início já tenha passado | `AtendimentoComparecimentoTest` | 12/12 passam | **1 falha** (`pendenteDeRegistroSoQuandoEmAbertoEDepoisDoInicio`) |
| Consumo dos lotes de pontos (#17) | `LoteDePontos.consumir` deixa de limitar o consumo ao que resta no lote | `LotesEMovimentosTest` | 10/10 passam | **2 falham** (`loteConsomeAteORestanteENuncaFicaNegativo`: esperado 20, obtido 50; `consumoPercorreOsLotesNaOrdemEDevolveOQueFaltou`: esperado 0, obtido −7) |

Nos três casos, o teste falha quando a regra é desfeita.

Foram escolhidas classes que rodam sem Docker. Os testes com Testcontainers
(PostgreSQL real) rodam no CI e não foram repetidos localmente (seção 7).

## 5. Custo de uso

Fonte: os arquivos `prompts/sessoes/2026-11-*.tokens.json`. Há 14 arquivos,
mas vários são cópias cumulativas da mesma conversa (mesmo campo
`origem`). Para cada origem, contei só o arquivo com o maior
`total_tokens`, o que dá **9 conversas**. O dia é o do nome do arquivo
escolhido. Todas usaram o modelo `claude-opus-5-5`.

```bash
python - <<'PY'
import json, glob, os
maior = {}
for a in glob.glob("prompts/sessoes/2026-11-*.tokens.json"):
    d = json.load(open(a, encoding="utf-8")); d["arq"] = os.path.basename(a)
    if d["origem"] not in maior or d["total_tokens"] > maior[d["origem"]]["total_tokens"]:
        maior[d["origem"]] = d
# soma input, output, cache_creation, cache_read e total por d["arq"][:10]
PY
```

### 5.1 Tokens por dia

| Dia | Conversas | Entrada | Saída | Escrita de cache | Leitura de cache | Total |
|---|---:|---:|---:|---:|---:|---:|
| 27/11 | 1 | 350 | 140.240 | 251.381 | 29.284.750 | 29.676.721 |
| 28/11 | 2 | 680 | 339.355 | 668.920 | 92.224.844 | 93.233.799 |
| 29/11 | 3 | 1.676 | 802.564 | 2.975.749 | 265.304.154 | 269.084.143 |
| 30/11 | 3 | 1.066 | 776.440 | 1.625.605 | 142.421.898 | 144.825.009 |
| **Total** | **9** | **3.772** | **2.058.599** | **5.521.655** | **529.235.646** | **536.819.672** |

Por pessoa (autor do commit que adicionou o arquivo): Antonio Roger,
323.221.956 tokens em 7 conversas; Polyana Moraes, 213.597.716 em 2. Uma
das conversas da Polyana atravessou vários dias: o arquivo escolhido, de
29/11, também traz o trabalho de 28/11.

### 5.2 Valor em US$

Preço oficial do Claude Opus 5.5 na API da Anthropic, por milhão de tokens:
US$ 4,00 de entrada, US$ 20,00 de saída e US$ 0,20 de leitura de cache. A
escrita de cache custa 1,25× a entrada com TTL de 5 minutos (US$ 5,00) ou
2× com TTL de 1 hora (US$ 8,00). Os arquivos não separam a escrita de cache
por TTL, então o valor aparece como faixa.

| Dia | Entrada | Saída | Escrita de cache (5 min – 1 h) | Leitura de cache | Total (US$) |
|---|---:|---:|---:|---:|---:|
| 27/11 | 0,00 | 2,80 | 1,26 – 2,01 | 5,86 | 9,92 – 10,67 |
| 28/11 | 0,00 | 6,79 | 3,34 – 5,35 | 18,44 | 28,58 – 30,59 |
| 29/11 | 0,01 | 16,05 | 14,88 – 23,81 | 53,06 | 84,00 – 92,92 |
| 30/11 | 0,00 | 15,53 | 8,13 – 13,00 | 28,48 | 52,15 – 57,02 |
| **Total** | **0,02** | **41,17** | **27,61 – 44,17** | **105,85** | **174,64 – 191,21** |

É o valor equivalente em preço de API. Se as sessões foram cobradas por um
plano de assinatura do Claude Code, o gasto real é o do plano.

## 6. Notas de passagem para os autores da AP1

### 6.1 O que mudou

**Funcionalidades**

- **Comparecimento:** a equipe registra `REALIZADO` ou `NAO_COMPARECEU`
  depois do início do atendimento e pode corrigir o registro dentro de um
  prazo (`app.comparecimento.prazo-correcao`, padrão 48 h). O painel não
  trata mais agendamento passado como realizado. Atendimentos sem registro
  aparecem como pendentes.
- **Relatório de comparecimento:** taxas por profissional, serviço,
  categoria e período, faltas recorrentes, retorno de quem faltou e CSV.
- **Catálogo:** categorias, variações (opções de corte) com fotos e
  miniaturas, e preço, duração e intervalo próprios por profissional. A
  descoberta pública e o catálogo mostram a faixa de preço.
- **Fidelidade:** regras versionadas por estabelecimento (pontos por
  atendimento, por faixa de valor e bônus por serviço, variação ou
  categoria), simulação, impacto e comparação de versões. Há também a
  carteira de pontos: crédito ao comparecimento, estorno quando o registro
  vira falta, validade e expiração, ajuste manual, painel, pontos a vencer e
  CSV.
- **Versão:** `/api/versao` e o rodapé mostram o commit publicado.

**Endpoints novos**

| Módulo | Rotas |
|---|---|
| Versão | `GET /api/versao` (pública) |
| Comparecimento | `POST`/`PATCH /api/agendamentos/{id}/comparecimento`, `GET /api/agendamentos/{id}/comparecimento/historico`, `POST /api/unidades/{id}/comparecimentos`, `GET /api/unidades/{id}/comparecimentos/pendentes[/dia-anterior|/atrasados]`, `GET /api/painel/comparecimentos/pendentes[...]` |
| Relatório | `GET /api/unidades/{id}/relatorios/comparecimento`, `/faltas-recorrentes`, `/clientes/{id}/faltas`, `/retorno`, `/exportacao` |
| Catálogo | `GET /api/unidades/{id}/catalogo` (público); `/api/unidades/{id}/categorias` e `/api/categorias/{id}[/ativar|/desativar]`; `/api/servicos/{id}/variacoes` (GET público) e `/api/variacoes/{id}[...]`; `/api/variacoes/{id}/fotos` e `/api/fotos/{id}[/capa|/conteudo|/miniatura]` (GETs públicos); `GET /api/servicos/{id}/condicoes`, `PUT`/`DELETE /api/servicos/{id}/profissionais/{pid}/condicoes` |
| Fidelidade (regras) | `/api/estabelecimentos/{id}/fidelidade/regras[...]`, `/impacto`, `/simulacao`, `/publica` (pública); `GET /api/agendamentos/{id}/pontos-previstos` |
| Fidelidade (carteira) | `/api/fidelidade/carteiras[/{estabelecimentoId}/extrato]` (cliente); `/api/estabelecimentos/{id}/fidelidade/carteiras[...]`, `/ajustes`, `/validade`, `/painel`, `/vencimentos`, `/lancamentos.csv`, `/carteiras/{clienteId}/extrato.csv` (equipe); `GET /api/agendamentos/{id}/pontos` |

**Telas novas**

- `/equipe/relatorios/comparecimento` (equipe).
- `/administracao/fidelidade` (administrador): regras, simulador, impacto,
  validade, painel de pontos, carteiras e extrato, pontos a vencer.
- Na agenda e no painel: as ações de registro de comparecimento e a lista de
  pendentes. No histórico do agendamento: a situação dos pontos.

**Migrations novas** (todas aditivas): V100 (comparecimento), V101 (índices
do relatório), V102 e V103 (regras de fidelidade e bônus por categoria),
V104 (carteira de pontos), V200 e V201 (categorias e variações), V202 e V203
(fotos e miniaturas), V204 (condições por profissional).

**Configuração e variáveis de ambiente**

| Item | Onde | Observação |
|---|---|---|
| `spring.flyway.out-of-order: true` | `application.yml` | Migrations V1xx e V2xx chegaram fora da ordem (seção 4.1) |
| Upload: `max-file-size 2MB`, `max-request-size 3MB` | `application.yml` | nginx da AP2 com `client_max_body_size 3m` |
| Grupo de readiness com o banco | `application.yml` | Healthcheck do compose usa `/actuator/health/readiness` |
| `APP_FOTOS_DIRETORIO` e volume `fotos_catalogo` | `docker-compose.prod.yml` | Padrão local: `${java.io.tmpdir}/estilo-marcado-fotos` |
| `GIT_SHA` (build arg) | `docker-compose.prod.yml`, `Dockerfile` | Preenchido pelo deploy |
| `FRONTEND_BIND` (8083) e `MCP_BIND` (8084) | `deploy/env.production.example` | Portas próprias da AP2, sem conflito com a AP1 |
| `app.fidelidade.expiracao.cron` | propriedade | Padrão `0 15 3 * * *` |
| `app.fidelidade.reprocessamento.intervalo-ms` e `atraso-inicial-ms` | propriedade | Padrões 1 h e 5 min |

O projeto do compose passou a se chamar `estilo-marcado-ap2-prod`, e os
containers e as imagens ganharam o sufixo `ap2`. Numa instalação da AP1,
manter o nome antigo evita criar um volume de banco novo e vazio
(`deploy/CI_CD.md` §1).

**CI e deploy automático.** `.github/workflows/ci.yml` roda seis jobs:
`backend` (Testcontainers e JaCoCo), `frontend` (build, testes e LCOV),
`mcp`, `duplicacao` (jscpd, até 5% no código novo), `seguranca` (gitleaks e
`npm audit` para críticas) e `cobertura-diff` (70% das linhas novas). Quando
o CI passa num push na `main`, `.github/workflows/deploy.yml` conecta por
SSH com uma chave restrita (`scripts/deploy/acesso_ssh.py` e
`executar_restrito.py`, instalados por `instalar_acesso_restrito.sh`) e roda
`scripts/deploy/producao.sh`. Esse script compila as imagens, faz o
`pg_dump`, sobe os containers e, por fim, `verificar_versao.py` confere o
commit em `/api/versao`.

### 6.2 Rollback

O deploy não faz rollback automático (`deploy/CI_CD.md`, "Comportamento em
falhas"). Os caminhos abaixo saem dos arquivos de `scripts/deploy`, `deploy/`
e `.github/workflows`.

**Voltar o código a um commit anterior.** O servidor só publica o SHA que é o
topo da `main` (`producao.sh` responde `DEPLOY_RESULT=skipped` para qualquer
outro). O caminho normal é um revert revisado:

```bash
git revert <sha-do-merge-ou-commits>   # numa branch, com PR para a main
# merge -> CI -> "Deploy producao" publica e confere /api/versao
```

Em emergência, o usuário que opera a aplicação pode publicar um commit
antigo manualmente no clone de produção:

```bash
cd <clone-de-producao>
git fetch origin && git checkout --detach <sha-anterior>
export GIT_SHA=<sha-anterior>
docker compose --env-file deploy/.env.production -f docker-compose.prod.yml build backend frontend mcp
docker compose --env-file deploy/.env.production -f docker-compose.prod.yml up -d --no-build --wait
```

O próximo deploy automático volta a publicar a `main`. Por isso, desligue o
deploy automático antes (abaixo) ou faça o revert logo depois.

**Migrations Flyway só avançam.** Nenhuma migration tem script de desfazer.
Voltar o código não desfaz o schema: tabelas e colunas novas continuam no
banco. Rodar código antigo sobre o schema novo está na lista "a confirmar"
(seção 4.2). Para desfazer o schema, restaure o backup.

**Restaurar o backup do `pg_dump`.** Cada deploy grava
`deploy/backups/pre-deploy-<data>-<sha12>.sql.gz` (`producao.sh:42-45`),
um dump em SQL puro, sem `--clean`. Para restaurar:

```bash
c="docker compose --env-file deploy/.env.production -f docker-compose.prod.yml"
$c stop backend mcp frontend
$c exec -T postgres sh -c 'dropdb -U "$POSTGRES_USER" "$POSTGRES_DB" && createdb -U "$POSTGRES_USER" "$POSTGRES_DB"'
gunzip -c deploy/backups/pre-deploy-<data>-<sha12>.sql.gz \
  | $c exec -T postgres sh -c 'psql -v ON_ERROR_STOP=1 -U "$POSTGRES_USER" -d "$POSTGRES_DB"'
# depois, publique o código do mesmo commit do backup (passo anterior) e suba os serviços
```

Dois cuidados:

- O backup não inclui as fotos (volume `fotos_catalogo`, seção 4.1).
- Restaurar um backup anterior a uma migration e subir o código novo faz o
  Flyway aplicá-la de novo.

**Desligar o deploy automático.** Escolha um dos caminhos:

- `gh workflow disable "Deploy producao"`, ou **Actions → Deploy producao →
  Disable workflow**. Para religar: `gh workflow enable "Deploy producao"`.
- Remover um dos secrets do environment `production` (`DEPLOY_HOST`,
  `DEPLOY_USER`, `DEPLOY_SSH_KEY` ou `DEPLOY_KNOWN_HOSTS`). O workflow
  termina com o aviso "Deploy não executado" (`deploy.yml`, passo "Conferir
  configuracao de producao").
- No servidor, como root, apagar a chave em
  `/var/lib/deploy-estilo-ap2/.ssh/authorized_keys`, criada por
  `instalar_acesso_restrito.sh`.

### 6.3 Custo em tokens

536,8 milhões de tokens em 9 conversas, 98,6% deles lidos do cache. Em preço
de API do Claude Opus 5.5, isso equivale a US$ 174,64 a 191,21 (seção 5).

### 6.4 Pendências e riscos

- **16 issues abertas** (seção 2.3). As mais próximas de sair são a vitrine
  de opções (#14), que grava a variação na reserva e destrava o bônus por
  variação, e as recompensas (#18), que usam o débito já pronto na carteira.
- **`main` sem proteção** (seção 4.1): enquanto não houver ruleset, um push
  direto pode quebrar o CI e ainda assim chegar à `main`.
- **Backup sem as fotos** e sem retenção ou cópia externa. O workflow não
  apaga os dumps antigos.
- **Bônus por variação** publicável, mas sem efeito até a reserva gravar a
  variação.
- **Estorno depois da expiração** deixa saldo negativo (seção 4.1).
- **Migrations fora de ordem** entre produção e bases novas.
- **4 vulnerabilidades altas** no frontend.
- **Meta de linhas:** 29,5 mil de 100 mil.

## 7. Limitações

- **Testes com banco:** os testes com Testcontainers não rodaram localmente,
  porque a máquina não tem Docker. O resultado deles vem do CI (job
  `backend` verde no último commit). Os testes de reversão usaram só classes
  sem banco.
- **Amostra de reversão:** a disciplina pede 5 testes; este relatório
  reverteu 3 mudanças.
- **Cobertura:** a cobertura do diff foi medida por PR no CI. A cobertura
  total do período não foi calculada.
- **`cloc`:** não estava instalado. Usei o pacote npm `cloc@2.4.0-cloc`,
  que traz o `cloc` 2.04.
- **`jscpd`:** no Windows, com o `.jscpd.json`, ele só gerou o relatório com
  as pastas na linha de comando.
- **Custo:**
  - Os arquivos de tokens não separam a escrita de cache por TTL, por isso o
    valor em US$ é uma faixa.
  - Não sei se as sessões foram cobradas por API ou por plano.
  - O dia vem do nome do arquivo, e uma conversa pode cobrir mais de um dia.
  - A sessão em que este relatório foi escrito continua depois dele. O
    arquivo dela, salvo no mesmo PR, terá mais tokens do que os contados
    aqui.
- **PRs:** a associação entre commit e PR vem da API do GitHub. Um commit
  empurrado direto na `main` antes do merge do PR aparece como "sem PR".
- **Produção:** foi verificada uma vez, em 30/11 à noite. Não medi a
  disponibilidade ao longo do período.
- **Revisão de código:** foi feita por leitura dirigida e por comandos, não
  linha a linha nos 424 arquivos. O que não foi conferido está em "a
  confirmar".
