# Testes

## Backend

Os testes JUnit ficam em `tests/backend/` e são compilados pelo projeto Maven
em `src/backend/`. A suíte inclui testes unitários e de integração com
PostgreSQL via Testcontainers. `tests/backend/` é a única fonte de testes do
backend (`testSourceDirectory` no `pom.xml`). Para rodar todos a partir da raiz:

```powershell
mvn -f src/backend/pom.xml test
```

Pré-requisitos: JDK 21, Maven 3.9 ou superior e Docker disponível para os
testes de integração. Para executar somente uma classe, por exemplo:

```powershell
mvn -f src/backend/pom.xml -Dtest=OperacaoIntegrationTest test
```

## Frontend

Os testes Node ficam em `tests/frontend/` e usam o TypeScript instalado em
`src/frontend/node_modules`. Cada teste carrega o arquivo `.ts` com
`carregarTs` de `tests/frontend/carregar-ts.cjs`, que transpila com source map
para a cobertura apontar para as linhas originais. Instale as dependências e
execute (`npm run test:cobertura` gera `coverage/lcov.info`):

```powershell
npm --prefix src/frontend ci
npm --prefix src/frontend test
npm --prefix src/frontend run build
```

`npm test` executa todos os arquivos `*.test.cjs` no diretório raiz de testes.
O build valida também os templates Angular em modo estrito.
