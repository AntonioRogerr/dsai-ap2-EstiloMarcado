# Relatório final da AP2 (2026-11-30)

## O que é e por que existe

A AP2 termina com a entrega do projeto de volta aos autores da AP1. Eles
precisam saber o que mudou no sistema que escreveram, como medir e reverter
essas mudanças e quanto custou produzi-las com agente. Este documento
especifica o relatório final que reúne essas informações num só lugar:
`docs/RELATORIO-FINAL-AP2.md`.

## Escopo

Só documentação. Nenhum arquivo de código, teste, migration, configuração,
CI ou deploy muda.

## Conteúdo do relatório

1. **Resumo**: o que a dupla herdou (o commit base `6d92a36`) e o que entregou.
2. **O que foi feito**: PRs mergeados e issues fechadas, agrupados por
   funcionalidade, e as issues abertas, com o motivo de cada uma.
3. **Métricas medidas**, cada uma com o comando que a produziu:
   - linhas adicionadas, alteradas e removidas (`cloc --diff` entre
     `6d92a36` e a `main`, sem lockfiles, artefatos de build e sessões);
   - duplicação (`jscpd` 4.0.5 com o `.jscpd.json` do repositório);
   - percentual de commits com os trailers `Agent:` e `Spec:`;
   - dias com commit e mediana de linhas por commit;
   - commits por pessoa;
   - segredos (`gitleaks`) e vulnerabilidades críticas (`npm audit`);
   - execuções do CI na `main`;
   - se a URL de produção responde e se `/api/versao` mostra o último commit
     da `main`.
   Os números são os medidos, mesmo quando uma meta não foi atingida.
4. **Revisão de código** do diff `6d92a36..main` (sem sessões nem arquivos
   gerados), por área: backend, migrations, frontend, MCP e CI/deploy.
   Critérios: correção (proteção contra agendamentos sobrepostos), segurança
   (permissões por perfil e filial, validação, segredos), qualidade
   (duplicação, código morto, mudanças localizadas) e migrations. Os achados
   vão numa tabela `Severidade | Área | Arquivo:linha | Problema | Sugestão`.
   Só entra como confirmado o que foi verificado; o resto fica marcado como
   "a confirmar". Inclui os pontos fortes.
   - **Testes que pegam regressão:** para três mudanças importantes, a
     mudança é revertida numa worktree temporária fora do repositório e só a
     classe de teste envolvida roda. O relatório diz se o teste falhou.
5. **Custo de uso**: soma dos arquivos `prompts/sessoes/2026-11-*.tokens.json`.
   Arquivos com a mesma `origem` são cópias cumulativas da mesma conversa;
   para cada origem conta só o arquivo com o maior `total_tokens`. Tabela por
   dia (entrada, saída, escrita e leitura de cache, total) e total geral. O
   valor em US$ só aparece com o preço oficial do modelo; sem certeza do
   preço, fica "a preencher".
6. **Notas de passagem para os autores da AP1**: o que mudou
   (funcionalidades, endpoints, telas, migrations, variáveis de ambiente, CI
   e deploy automático), como fazer rollback a partir dos arquivos reais de
   `scripts/deploy`, `deploy/` e `.github/workflows` (voltar a um commit
   anterior, migrations Flyway só avançam, restaurar o backup do `pg_dump`,
   desligar o deploy automático), o custo em tokens e as pendências e riscos.
7. **Limitações**: o que não deu para medir e por quê.

## Critérios de aceite

- [ ] `docs/RELATORIO-FINAL-AP2.md` existe, em português, com as sete seções.
- [ ] Cada métrica mostra o comando usado e o número obtido.
- [ ] A tabela da revisão separa o confirmado do "a confirmar".
- [ ] Os três testes de reversão foram rodados de verdade e a worktree
      temporária foi apagada.
- [ ] O custo conta cada conversa uma vez só.
- [ ] Nenhum arquivo fora de `SPEC/`, `docs/` e `prompts/sessoes/` muda.
