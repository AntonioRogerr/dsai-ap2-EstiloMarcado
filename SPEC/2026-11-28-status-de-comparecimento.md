# Status de comparecimento: REALIZADO e NAO_COMPARECEU (2026-11-28)

## O que é e por que existe

Na entrevista, os autores da AP1 apontaram uma limitação conhecida: "O painel
considera realizado um agendamento passado que não foi cancelado. Se o cliente
faltar, a reserva pode aparecer como realizada. Isso afeta qualquer relatório
de comparecimento ou recompensa por visita" (resposta 2,
`docs/entrevista-autores-ap1-2026-11.md`). Sobre a fidelidade, completaram: "é
preciso registrar se o atendimento realmente foi realizado" (resposta 4).

Esta especificação cria o registro explícito do comparecimento. Depois do
início de um atendimento, a equipe marca se o cliente compareceu (`REALIZADO`)
ou faltou (`NAO_COMPARECEU`). Um atendimento passado sem esse registro passa a
ser tratado como **pendente de registro**, e não como realizado. O registro
publica eventos de domínio que a fidelidade e a indicação vão consumir.

A correção do painel do cliente, as ações na tela e o relatório de
comparecimento usam esta base e ficam fora desta entrega.

## Situação encontrada no repositório

- `AtendimentoStatus` tem só `AGENDADO`, `CONFIRMADO` e `CANCELADO`. A V8
  restringe a coluna `atendimento.status` a esses três valores
  (`ck_atendimento_status`).
- `AgendamentoService.painel` conta como realizado todo atendimento passado
  não cancelado.
- A proteção contra sobreposição fica em `agenda_ocupacao` (V17). O trigger
  `sincronizar_ocupacao_atendimento` marca a ocupação como ativa só quando o
  status é `AGENDADO` ou `CONFIRMADO`, e `AtendimentoRepository.buscarIdsOcupacao`
  usa o mesmo filtro. Um status novo fora dessa lista liberaria o horário.
- `confirmar`, `cancelar` e `reagendar` já recusam atendimentos iniciados
  (`AGENDAMENTO_INICIADO`).
- `agendamento_evento` (V12) guarda o autor, o instante, o tipo e os estados
  anterior e novo de cada mudança. Não tem campo para motivo.
- A agenda do profissional (`GET /api/painel/agenda`) devolve o status como
  texto, sem indicar se falta registro.
- Não existe publicação de eventos de domínio (`ApplicationEventPublisher`) no
  backend.

## Regras de negócio

### Estados

- `REALIZADO`: o cliente compareceu e foi atendido.
- `NAO_COMPARECEU`: o cliente faltou.
- **Pendente de registro** não é um status gravado. É a situação calculada de
  um atendimento `AGENDADO` ou `CONFIRMADO` cujo início já passou, no fuso
  gravado na reserva.
- `REALIZADO` e `NAO_COMPARECEU` continuam ocupando o horário do profissional.
  O registro não libera a agenda nem abre encaixe, e uma correção nunca entra
  em conflito com outra reserva.

### Registro

- Só vale para atendimentos `AGENDADO` ou `CONFIRMADO` cujo início já chegou
  (início ≤ agora). Antes disso: 409 `AGENDAMENTO_NAO_INICIADO`.
- Atendimento cancelado: 409 `AGENDAMENTO_CANCELADO`.
- Repetir o mesmo resultado já registrado devolve o atendimento sem mudar nada
  e sem novo evento.
- Pedir o outro resultado quando já existe registro: 409
  `COMPARECIMENTO_JA_REGISTRADO`. A troca é feita pela correção.
- Observação opcional de até 500 caracteres, guardada no atendimento.
- O registro grava `registrado_em`, `registrado_por` e um evento
  `COMPARECIMENTO` ou `FALTA` em `agendamento_evento`.
- O registro não gera notificação para o cliente.

### Correção

- Troca `REALIZADO` por `NAO_COMPARECEU` ou o contrário.
- Só dentro do prazo configurável `app.comparecimento.prazo-correcao`
  (duração ISO-8601, padrão `PT48H`), contado a partir de `registrado_em`.
  Depois do prazo: 409 `PRAZO_CORRECAO_ENCERRADO`.
- Motivo obrigatório, de 3 a 500 caracteres após aparar espaços.
- Atendimento sem registro: 409 `COMPARECIMENTO_NAO_REGISTRADO`. Pedir o
  mesmo resultado já gravado: 409 `COMPARECIMENTO_SEM_MUDANCA`.
- A correção atualiza `registrado_em` e `registrado_por` e grava um evento
  `CORRECAO_REGISTRO` com os estados anterior e novo e o motivo. O prazo
  conta de novo a partir da correção.

### Registro em lote

- A recepção ou o administrador registra de uma vez vários pendentes da
  própria filial com o mesmo resultado (até 100 por pedido).
- Cada item segue as regras do registro individual. O lote é atômico: se um
  item falhar, nada é gravado e a resposta informa o id e o código do erro.

### Permissões

| Perfil | Registrar e corrigir | Pendentes | Histórico |
|---|---|---|---|
| Profissional | só na própria agenda | os próprios | da própria agenda |
| Recepção | na própria filial | da filial | da filial |
| Administrador | na própria filial | da filial | da filial |
| Cliente | não (403) | não (403) | não (403) |

- Atendimento de outra filial ou de outro profissional: 404, sem revelar que
  existe.
- O lote é só para recepção e administrador.

### Concorrência

- Registro, correção, confirmação, cancelamento e reagendamento travam o
  mesmo atendimento (`SELECT ... FOR UPDATE`), na mesma ordem já usada pelo
  agendamento (profissional, depois atendimento).
- Dois registros diferentes ao mesmo tempo: um vence e o outro recebe 409
  `COMPARECIMENTO_JA_REGISTRADO`. Dois iguais: os dois devolvem o mesmo estado
  e só um evento é gravado.

### Eventos de domínio

- `AtendimentoRealizado` e `FaltaRegistrada` são publicados pelo
  `ApplicationEventPublisher` dentro da transação do registro, da correção e
  do lote.
- Cada evento leva: id do evento de auditoria (chave de idempotência para quem
  consome), atendimento, cliente, usuário do cliente (quando existe), filial,
  profissional, serviço, preço acordado, início, instante do registro e estado
  anterior (`AGENDADO`/`CONFIRMADO` no registro, o outro resultado na
  correção).
- Quem consome usa `@TransactionalEventListener` para agir só depois do
  commit. Uma correção de `REALIZADO` para `NAO_COMPARECEU` publica
  `FaltaRegistrada` com estado anterior `REALIZADO`, para a fidelidade
  estornar.

## Modelo de dados

Migration `V100__comparecimento.sql`:

- `ck_atendimento_status` passa a aceitar `REALIZADO` e `NAO_COMPARECEU`.
- `atendimento.registrado_em TIMESTAMPTZ`, `atendimento.registrado_por BIGINT
  REFERENCES usuario(id)` e `atendimento.observacao VARCHAR(500)`.
- `ck_atendimento_registro`: `registrado_em` e `registrado_por` são
  preenchidos se e somente se o status é `REALIZADO` ou `NAO_COMPARECEU`.
- `agendamento_evento.motivo VARCHAR(500)`.
- `sincronizar_ocupacao_atendimento` passa a considerar ativa a ocupação de
  todo status diferente de `CANCELADO`. As ocupações existentes são
  recalculadas.
- Índice parcial `ix_atendimento_pendente_registro (inicio)` para
  `status IN ('AGENDADO','CONFIRMADO')`, usado pela lista de pendentes.

## API

| Método e caminho | Quem | O que faz |
|---|---|---|
| `POST /api/agendamentos/{id}/comparecimento` | equipe | registra `{resultado, observacao}` |
| `PATCH /api/agendamentos/{id}/comparecimento` | equipe | corrige `{resultado, motivo}` |
| `GET /api/agendamentos/{id}/comparecimento/historico` | equipe | eventos de registro e correção, do mais antigo ao mais novo |
| `GET /api/unidades/{id}/comparecimentos/pendentes?de&ate&profissionalId` | recepção, admin | pendentes da filial no período (até 31 dias) |
| `GET /api/painel/comparecimentos/pendentes?de&ate` | profissional | pendentes da própria agenda |
| `POST /api/unidades/{id}/comparecimentos` | recepção, admin | lote `{resultado, atendimentoIds, observacao}` |

- `resultado` aceita `REALIZADO` ou `NAO_COMPARECEU`; outro valor é 400.
- O relatório operacional existente (`GET /api/unidades/{id}/relatorios/operacionais`)
  contava só `AGENDADO`, `CONFIRMADO` e `CANCELADO`, e um atendimento com
  resultado sumiria das contagens. Ele passa a trazer, por dia e no total,
  `realizados`, `naoCompareceu`, `pendentesRegistro` (parte dos agendados e
  confirmados cujo início já passou) e `correcoesRegistro`. Os eventos do
  atendimento (`GET /api/agendamentos/{id}/eventos`) passam a trazer o
  `motivo`.
- As respostas de agendamento (`Resposta`) ganham `registradoEm`,
  `observacao` e `pendenteRegistro`. A agenda do profissional ganha
  `pendenteRegistro`.
- O filtro `status` das listagens existentes aceita os novos valores.

## Telas

- Relatório operacional: mostra realizados, faltas, pendentes de registro,
  correções e a taxa de comparecimento (só entre atendimentos com resultado
  registrado); cada dia ganha um resumo de comparecimento. A lista de eventos
  do atendimento mostra o motivo das correções.
- As ações de registro na agenda e a correção do painel do cliente ficam para
  a entrega das telas de comparecimento.

## O que não pode quebrar

- Sequência serviço → profissional → horário e a simplicidade de marcar.
- Motor de disponibilidade (jornadas, folgas, feriados, bloqueios) e a
  proteção contra reservas simultâneas: a suíte de regressão do núcleo de
  agenda continua passando sem alteração de comportamento.
- Permissões por perfil e filial.
- Condições acordadas na reserva (`servicoNome`, `precoAcordado`,
  `duracaoMinutos`): o registro não as altera.

## Critérios de aceite

- [ ] Testes de transição, de permissão por perfil/filial e de concorrência.
- [ ] A proteção contra sobreposição continua passando.
