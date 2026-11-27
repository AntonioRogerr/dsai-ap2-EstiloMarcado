# CI no GitHub Actions com quality gates (2026-11-27)

## O que é e por que existe

O repositório não tem `.github/workflows`: nenhum teste roda automaticamente
quando alguém envia código. Na entrevista, os autores da AP1 pediram que a
evolução preserve "a simplicidade de marcar um horário e a confiabilidade da
agenda" (resposta 5, `docs/entrevista-autores-ap1-2026-11.md`). Com duas
pessoas enviando código para a `main` ao mesmo tempo, a única forma de manter
essa confiabilidade é rodar as suítes do backend, do frontend e do MCP a cada
push e barrar código sem teste, duplicado ou com segredo.

## Situação encontrada no repositório

- As suítes da AP1 passam localmente: backend com 139 testes (Testcontainers),
  frontend com 16 testes (`node --test`) e MCP com 8 testes (`pytest`).
- O `pom.xml` usa `tests/backend` como fonte de testes e o `npm test` executa
  `tests/frontend`. As cópias antigas em `src/backend/src/test/java` (20
  arquivos, 18 idênticos aos de `tests/backend`) e `src/frontend/tests` (5
  arquivos que só diferem nos caminhos de import) não são executadas por nada.
- O jscpd mede 17,98% de duplicação no repositório (Java 26%, JavaScript 29%),
  quase toda vinda dessas cópias e das ~12 linhas repetidas em cada teste do
  frontend para transpilar o TypeScript.
- O gitleaks encontra 48 achados no histórico, todos em `prompts/sessoes/` da
  AP1: 23 tokens CSRF de sessão local, 12 hashes hexadecimais de 40
  caracteres, 12 UUIDs gravados como `password:` e uma chave web do Firebase.
  O histórico não pode ser reescrito.
- `npm audit` acusa 2 vulnerabilidades críticas (`@angular/build` 20.3.37 e
  `piscina` 5.2.0, transitiva). As duas têm correção dentro de `^20.3.0`.
- Não há relatório de cobertura em nenhum módulo.

## Pipeline

Arquivo `.github/workflows/ci.yml`, disparado em `push` para `main`, em
`pull_request` e manualmente (`workflow_dispatch`). Na `main`, cada push roda
até o fim, para todo commit ter um resultado próprio e nenhum build contar como
cancelado; em pull request, a execução antiga é cancelada quando chega um novo
push. Os nomes dos jobs são fixos para
servirem de checagem obrigatória na proteção da `main`.

| Job | O que faz | Falha quando |
|---|---|---|
| `backend` | Java 21, `mvn -B verify` com Testcontainers; JaCoCo gera `jacoco.xml` | algum teste falha |
| `frontend` | Node 22, `npm ci`, `npm run build`, `npm test` com cobertura em LCOV | build ou teste falha |
| `mcp` | Python 3.12, `pytest tests/mcp tests/ci` com `pytest-cov` | algum teste falha |
| `duplicacao` | jscpd no repositório e `scripts/ci/duplicacao_codigo_novo.py` | mais de 5% das linhas novas estão duplicadas |
| `seguranca` | gitleaks no histórico completo e `npm audit --audit-level=critical` | segredo não revisado ou vulnerabilidade crítica |
| `cobertura-diff` | `diff-cover` sobre os relatórios dos três módulos contra `6d92a36` | cobertura das linhas novas abaixo de 70% |

Dependabot (`.github/dependabot.yml`) abre atualizações semanais para Maven,
npm, pip e GitHub Actions.

## Regras

### Duplicação no código novo

O jscpd roda sobre `src/`, `tests/` e `scripts/`, sem `node_modules`,
`target`, `dist`, lockfiles e JSON. O script cruza os trechos duplicados do
relatório com as linhas adicionadas desde `6d92a36` (`git diff --unified=0`):

- uma linha nova conta como duplicada quando cai dentro de qualquer trecho
  apontado pelo jscpd, inclusive quando a outra ponta é código da AP1;
- a porcentagem é `linhas novas duplicadas / linhas novas` dos arquivos com
  formato analisado; sem linhas novas, o resultado é 0%;
- o limite é 5%, configurável por argumento; o script imprime a tabela por
  arquivo e a escreve em `$GITHUB_STEP_SUMMARY` quando existir.

### Segredos

Os 48 achados do histórico foram revisados um a um e ficam em
`.gitleaksignore` pelo fingerprint (`commit:arquivo:regra:linha`). Qualquer
achado novo, em qualquer commit, falha o job. Logs de sessão novos devem passar
por `scripts/verificar-segredos.py --redigir` antes do commit.

### Cobertura

- Backend: plugin `jacoco-maven-plugin` no `pom.xml`, relatório XML na fase
  `verify`.
- Frontend: um helper `tests/frontend/carregar-ts.cjs` transpila o arquivo
  `.ts` com source map embutido e o carrega como módulo. Os testes existentes
  passam a usá-lo, o que remove a repetição e permite que a cobertura do
  `node --test` aponte para as linhas do `.ts`.
- MCP e scripts da CI: `pytest-cov` em XML.
- `diff-cover` lê os três relatórios e mede só as linhas adicionadas ou
  alteradas desde `6d92a36`. Limite: 70%.

### Remoção das cópias não executadas

`src/backend/src/test/java` e `src/frontend/tests` são removidos. Nenhum teste
deixa de rodar: a CI executa as mesmas suítes de `tests/` antes e depois da
remoção. Não é reescrita de módulo, porque nada é refeito no lugar delas.

## O que não pode quebrar

- Todos os testes da AP1 continuam passando com o mesmo número de casos
  (139 no backend, 16 no frontend, 8 no MCP).
- `docker compose up --build` e o build de produção continuam funcionando
  depois da atualização de dependências.
- Nenhuma regra de negócio é alterada.

## Critérios de aceitação

- Pipeline verde na `main`.
- Badge do workflow no README.
- Jobs com nomes fixos, prontos para serem exigidos na proteção da `main`; um
  job que falha deixa a execução vermelha.

## Fora do escopo

- Configurar a proteção da `main` e os templates de PR (#7).
- Deploy em produção (#5) e script de métricas da AP2 (#6).
- Testes E2E (#27).
