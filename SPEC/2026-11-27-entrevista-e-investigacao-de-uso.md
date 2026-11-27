# Registro da entrevista com os autores da AP1 e investigação de uso (2026-11-27)

## O que é e por que existe

A evolução do Estilo Marcado parte de uma entrevista com os autores da AP1,
Samuel Santos e Renan Vieira, que fazem o papel de cliente. As respostas estão
hoje apenas na issue #3 do GitHub. Como as decisões do backlog dependem delas,
a entrevista precisa ficar versionada no repositório, junto com as evidências
que confirmam ou corrigem cada resposta.

A resposta 1 motivou a investigação: "Não é utilizado por nenhum cliente ou
estabelecimento real ainda." Sem uso real não há dados para medir demanda,
então as prioridades seguem a ordem definida pelos autores na resposta 4
(opções de corte, fidelidade, indicação, reserva para eventos).

## Situação encontrada no repositório

- Não existe pasta `docs/`. A documentação está no `README.md`, em `SPEC/`,
  em `deploy/` e no `diario/`.
- O banco criado pelas migrations V1 a V18 começa vazio. Os únicos dados vêm de
  `scripts/seed.sql`, com IDs a partir de 1000 e contas `@estilomarcado.dev`.
- Nenhuma migration cria tabelas de pontos, cupons, recompensas, fidelidade ou
  indicação.
- `AtendimentoStatus` tem só `AGENDADO`, `CONFIRMADO` e `CANCELADO`.
  `AgendamentoService` calcula `realizados` como todo atendimento passado não
  cancelado, o que confirma a limitação descrita na resposta 2.
- `Atendimento` grava `servicoNome`, `precoAcordado` e `duracaoMinutos` no
  momento da reserva, que é o comportamento a preservar pedido na resposta 5.

## Conteúdo do documento

Arquivo `docs/entrevista-autores-ap1-2026-11.md`, em português, com:

1. **Entrevista:** as cinco perguntas e as respostas dos autores da AP1,
   transcritas sem alteração a partir da issue #3.
2. **Investigação de uso:** para cada resposta que admite verificação, a
   evidência encontrada no código ou no banco local, com o comando usado e o
   resultado observado. Afirmações sem evidência não entram.
3. **Origem do backlog:** a tabela que liga cada resposta às issues que ela
   gerou (#4 a #29), para que cada funcionalidade possa ser rastreada até a
   necessidade que a justificou.
4. **Prioridades:** a ordem definida pelos autores e o motivo que eles deram.

## Regras

- A transcrição é fiel: não resume, não corrige e não completa as respostas.
- Evidências citam arquivo e linha ou o comando reproduzível que as produziu.
- O documento não contém credenciais, conteúdo de `.env` nem dados pessoais
  além dos nomes dos autores da AP1.

## O que não pode quebrar

Esta entrega é só documentação. Nenhum arquivo de código, migration,
configuração ou teste é alterado.

## Critérios de aceitação

- O documento está commitado em `docs/entrevista-autores-ap1-2026-11.md` e
  linkado na issue #3.
- O backlog (issues #4 a #29) referencia esta investigação pela tabela
  "Origem do backlog", presente no documento e nas issues #1 e #3.

## Fora do escopo

- Novas rodadas de entrevista ou coleta de dados de uso em produção.
- Mudanças de código motivadas pela investigação, que ficam nas próprias issues
  do backlog (por exemplo, o status de comparecimento na #8).
