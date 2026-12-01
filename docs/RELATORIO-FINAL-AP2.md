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
