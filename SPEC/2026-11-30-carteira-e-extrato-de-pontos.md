# Carteira e extrato de pontos (2026-11-30)

## O que é e por que existe

Os autores da AP1 colocaram a fidelidade em segundo lugar nas prioridades e
pediram uma condição: "A fidelidade pode incentivar o retorno, porém é preciso
registrar se o atendimento realmente foi realizado" (resposta 4,
`docs/entrevista-autores-ap1-2026-11.md`). Também disseram que hoje o sistema
não tem "pontuações, recompensas ou benefícios" (resposta 3).

O registro de comparecimento (`SPEC/2026-11-28-status-de-comparecimento.md`)
diz quando o atendimento foi realizado, e as regras por estabelecimento
(`SPEC/2026-11-30-regras-de-fidelidade-por-estabelecimento.md`) dizem quantos
pontos ele vale. Falta guardar os pontos. Esta especificação cria a
**carteira** de cada cliente em cada estabelecimento e o **extrato** dela:
lançamentos imutáveis de crédito, débito, estorno e expiração.

- O atendimento registrado como realizado credita os pontos uma vez só.
- Se o registro for corrigido para falta, os pontos são estornados.
- Os pontos vencem no prazo que o estabelecimento configurar.
- O débito fica pronto para o resgate de recompensas, que vem na issue
  seguinte, e já é usado no ajuste manual feito pelo administrador.

As telas do cliente (saldo, extrato e progresso) ficam na issue das telas de
fidelidade. Aqui entram a API do cliente e a consulta e o ajuste pela equipe na
página de fidelidade do administrador.

## Situação encontrada no repositório

- Não existe tabela nem código de saldo, lançamento ou carteira de pontos
  (migrations V1–V18, V100–V103, V200–V204).
- `ComparecimentoService.gravar` publica `ComparecimentoRegistrado`
  (`AtendimentoRealizado` ou `FaltaRegistrada`) dentro da transação, tanto no
  registro quanto na correção. O evento traz `eventoId` (linha de
  `agendamento_evento`) e `estadoAnterior`, e o comentário dele pede
  `@TransactionalEventListener` e idempotência.
- `PontosDoAtendimentoService.calcular(Atendimento)` devolve os pontos do
  atendimento pela versão de regra vigente no início dele, sem gravar nada, e
  já informa o número da versão usada.
- O `Cliente` pode ter usuário (cliente que entra no sistema) ou não (cliente
  avulso atendido pela recepção). Um usuário tem no máximo um `Cliente`.
- `AcessoAoPrograma` já separa o gestor do programa (administrador da filial
  principal) da equipe do estabelecimento (administrador ou recepção de
  qualquer filial).
- `@EnableScheduling` já está ativo, e outros módulos usam `@Scheduled` com o
  intervalo em propriedade (`app.lista-espera.intervalo-ms`).

## Regras de negócio

### Carteira

- Uma carteira por cliente e estabelecimento, criada no primeiro lançamento.
  Cliente sem lançamento tem saldo zero, sem carteira gravada.
- O saldo é a soma dos lançamentos. Ele é guardado na carteira e cada
  lançamento grava o saldo logo depois dele (`saldoApos`).
- Toda movimentação trava a linha da carteira. Duas movimentações da mesma
  carteira nunca acontecem ao mesmo tempo, e o saldo e o `saldoApos` nunca se
  perdem.

### Lançamentos

| Tipo | Sinal | Origem |
|---|---|---|
| `CREDITO` | + | `ATENDIMENTO` (atendimento realizado) ou `AJUSTE` (manual) |
| `DEBITO` | − | `AJUSTE` (manual); depois, o resgate de recompensas |
| `ESTORNO` | − | `ATENDIMENTO`: desfaz o crédito de um atendimento que virou falta |
| `EXPIRACAO` | − | `VALIDADE`: pontos de um crédito que venceram sem uso |

- Lançamentos são imutáveis: nunca mudam nem são apagados. Corrigir é lançar
  de novo.
- Todo lançamento grava quando aconteceu e, quando houver, o atendimento, o
  evento de comparecimento que o causou, a versão de regra usada, o autor e o
  motivo.
- Lançamento com zero ponto não é gravado.

### Crédito ao atendimento realizado

- Depois do commit do registro ou da correção de comparecimento, a carteira
  **sincroniza** o atendimento com o estado atual dele, não com o tipo do
  evento:
  - atendimento `REALIZADO` sem crédito ativo: credita os pontos do cálculo
    das regras (versão vigente no início do atendimento);
  - atendimento em outro estado com crédito ativo: estorna o crédito.
  - nos outros casos, nada muda.
- Um crédito é **ativo** enquanto não tiver estorno. Um atendimento tem no
  máximo um crédito ativo. Isso é a idempotência: o mesmo evento entregue duas
  vezes, eventos fora de ordem e o reprocessamento nunca creditam o mesmo
  atendimento duas vezes.
- Realizado → falta → realizado: crédito, estorno e um crédito novo. O crédito
  novo é calculado de novo pela mesma versão (a do início do atendimento).
- Atendimento realizado que vale zero ponto (sem regra, pausa ou nenhum item
  da regra se aplica) não gera lançamento.
- A carteira é a do cliente do atendimento no estabelecimento da filial do
  profissional.

### Reprocessamento

O crédito acontece depois do commit do registro. Se ele falhar (banco fora,
reinício do servidor), o registro do comparecimento continua valendo. Para o
ponto não se perder, uma tarefa agendada sincroniza de novo os atendimentos
com comparecimento registrado nos últimos 7 dias que estão fora de sincronia:
realizados sem crédito ativo e não realizados com crédito ativo. Por padrão,
roda a cada hora (`app.fidelidade.reprocessamento.intervalo-ms`).

### Validade e expiração

- Cada estabelecimento configura a validade dos pontos em dias (1 a 1.825), ou
  nenhuma (os pontos não vencem). Sem configuração, os pontos não vencem.
- Só o gestor do programa altera a validade. A mudança vale para os créditos
  feitos depois dela; créditos antigos mantêm o vencimento que tinham.
- Cada crédito abre um **lote** com os pontos que ainda restam dele e o
  vencimento (instante do crédito + validade), ou sem vencimento.
- Débitos, estornos de outros créditos e expirações consomem os lotes na ordem
  de vencimento: primeiro o que vence antes, os sem vencimento por último, e,
  no empate, o crédito mais antigo.
- O estorno consome primeiro o lote do próprio crédito e depois os outros.
- Uma tarefa agendada expira os lotes vencidos com pontos restantes: um
  lançamento `EXPIRACAO` por lote, com os pontos que restavam. Um lote nunca
  expira duas vezes. Por padrão, roda todo dia às 3h15
  (`app.fidelidade.expiracao.cron`). Um lote vence no instante exato do
  vencimento (vencimento ≤ agora).

### Saldo negativo pelo estorno

O cliente pode gastar os pontos antes de o crédito ser estornado. O estorno
sempre retira o valor inteiro do crédito; se não houver pontos nos lotes, o
saldo fica negativo. Os próximos créditos cobrem primeiro a diferença, e só o
que sobra abre lote. Assim, a soma dos pontos restantes dos lotes é sempre o
saldo, quando positivo, ou zero.

### Débito

- Débito pede pontos de 1 a 100.000 e nunca deixa o saldo negativo: saldo
  menor que o pedido responde 409 (`SALDO_INSUFICIENTE`).
- A operação fica disponível para o resgate de recompensas. Nesta entrega, só o
  ajuste manual a usa.

### Ajuste manual

- Só o gestor do programa faz ajustes. Tipo `CREDITO` ou `DEBITO`, pontos de 1
  a 100.000 e motivo obrigatório (3 a 500 caracteres).
- O crédito manual abre lote com a validade atual do estabelecimento.
- O cliente precisa ter atendimento em alguma filial do estabelecimento.
  Senão, 404.

### Painel de pontos do estabelecimento

Com os pontos gravados, o administrador precisa acompanhar o programa: quanto
foi creditado, quanto voltou por estorno, quanto venceu sem uso e quanto os
clientes ainda têm para gastar.

- Período `de`–`ate` em datas locais, de no máximo 92 dias, com `de ≤ ate`,
  como no impacto das regras. O dia de um lançamento é o dia local do instante
  em que ele aconteceu, no fuso da filial principal do estabelecimento.
- **Movimento do período**: soma dos pontos por tipo (creditados, debitados,
  estornados, expirados), com os créditos separados por origem (atendimento ou
  ajuste), o líquido (soma com sinal), a quantidade de lançamentos e de
  atendimentos creditados, e os mesmos números por dia (todos os dias do
  período, com zeros nos dias sem lançamento).
- **Situação de agora**, que não depende do período: pontos em circulação
  (soma dos saldos positivos), saldo negativo (soma dos saldos negativos),
  quantidade de carteiras e de carteiras com saldo, pontos que vencem nos
  próximos 30 dias e os cinco maiores saldos, com o nome do cliente.
- Acesso: a equipe do estabelecimento, como a consulta das carteiras. Nada é
  gravado.

### Clientes com pontos a vencer

Para a equipe avisar quem vai perder pontos (e, depois, para as notificações),
a lista dos clientes com pontos que vencem nos próximos `dias` dias.

- `dias` de 1 a 365 (padrão 30). Entra o cliente que tem algum lote com pontos
  restantes e vencimento até agora + `dias`; lote já vencido e ainda não
  expirado pela tarefa também entra.
- Cada linha traz o cliente (id, nome e telefone de contato, quando houver),
  os pontos que vencem no prazo, o primeiro vencimento e o saldo atual.
- Ordem: primeiro vencimento mais próximo; no empate, o nome do cliente.
  Paginado como as carteiras, com o total de clientes e de pontos.
- Acesso: a equipe do estabelecimento. Nada é gravado.

### Pontos lançados de um atendimento

Os pontos previstos mostram o cálculo; a equipe também precisa saber se o
crédito de fato entrou na carteira.

- `GET /api/agendamentos/{id}/pontos` devolve os pontos previstos, os
  créditos e estornos do atendimento (do mais antigo para o mais novo, com a
  versão de regra), os pontos do crédito ativo e a situação:
  `CREDITADO` (tem crédito ativo), `ESTORNADO` (todo crédito foi estornado),
  `AGUARDANDO` (realizado com pontos previstos e ainda sem crédito; o
  reprocessamento acerta) ou `SEM_CREDITO` (nada a creditar).
- Acesso: o mesmo dos pontos previstos (o cliente dono, ou a recepção e o
  administrador da filial).
- Tela: o histórico do agendamento mostra, para a equipe, a situação dos
  pontos e os lançamentos do atendimento.

### Exportação em CSV

A equipe precisa levar o extrato para uma planilha, por exemplo para conferir
um caso com o cliente ou fechar o mês.

- `GET .../carteiras/{clienteId}/extrato.csv`: todos os lançamentos da
  carteira do cliente, do mais antigo para o mais novo.
- `GET .../lancamentos.csv?de&ate`: os lançamentos de todas as carteiras do
  estabelecimento no período (datas locais da filial principal, até 92 dias,
  como no painel), do mais antigo para o mais novo.
- Colunas: data e hora local (`dd/mm/aaaa hh:mm`, no fuso da filial
  principal), cliente, tipo, origem, pontos (com sinal), saldo depois,
  serviço e início do atendimento, versão da regra, vencimento do lote,
  autor e motivo.
- Formato para planilhas em português: separador `;`, UTF-8 com BOM, campos
  com `;`, aspas ou quebra de linha entre aspas, e texto que começa com `=`,
  `+`, `-` ou `@` precedido de apóstrofo, para a planilha não o executar
  como fórmula.
- Acesso: o mesmo do extrato da equipe. O nome do arquivo leva o cliente ou o
  período.

## Permissões

| Ação | Quem |
|---|---|
| Ver as próprias carteiras e extratos | Cliente com sessão |
| Listar carteiras e ver o extrato de um cliente | Administrador ou recepção de qualquer filial do estabelecimento |
| Ajuste manual e alteração da validade | Administrador da filial principal (ativa) |
| Consultar a validade | Administrador ou recepção do estabelecimento |

- Profissional não acessa carteiras (403). Cliente não acessa as rotas da
  equipe (403).
- Estabelecimento de outra equipe: 404, sem revelar que existe.
- O extrato do cliente omite o autor dos lançamentos; o da equipe mostra.

## Modelo de dados

Migration `V104__carteira_de_pontos.sql`:

```sql
carteira_pontos (
  id BIGSERIAL PK,
  cliente_id BIGINT NOT NULL FK cliente,
  estabelecimento_id BIGINT NOT NULL FK estabelecimento,
  saldo BIGINT NOT NULL DEFAULT 0,
  criada_em, atualizada_em TIMESTAMPTZ NOT NULL
)  -- unico (cliente_id, estabelecimento_id)

lancamento_pontos (
  id BIGSERIAL PK,
  carteira_id BIGINT NOT NULL FK carteira_pontos,
  tipo VARCHAR(20) NOT NULL,      -- CREDITO, DEBITO, ESTORNO, EXPIRACAO
  origem VARCHAR(20) NOT NULL,    -- ATENDIMENTO, AJUSTE, VALIDADE
  pontos BIGINT NOT NULL,         -- com sinal: credito > 0, os outros < 0
  saldo_apos BIGINT NOT NULL,
  ocorrido_em TIMESTAMPTZ NOT NULL,
  atendimento_id BIGINT FK atendimento,
  evento_id BIGINT,               -- agendamento_evento que causou o lancamento
  versao_regra_id BIGINT FK regra_fidelidade_versao,
  estorna_id BIGINT FK lancamento_pontos,  -- o credito desfeito pelo estorno
  lote_id BIGINT,                 -- o lote vencido, na expiracao
  autor_id BIGINT FK usuario,
  motivo VARCHAR(500)
)
-- um estorno por credito; uma expiracao por lote;
-- credito de atendimento tem atendimento; estorno tem estorna_id

lote_pontos (
  id BIGSERIAL PK,
  carteira_id BIGINT NOT NULL FK carteira_pontos,
  credito_id BIGINT NOT NULL UNIQUE FK lancamento_pontos,
  pontos BIGINT NOT NULL,         -- o que o lote recebeu do credito
  restante BIGINT NOT NULL,       -- 0..pontos
  vence_em TIMESTAMPTZ            -- nulo: nao vence
)

validade_pontos (
  estabelecimento_id BIGINT PK FK estabelecimento,
  dias INTEGER,                   -- 1..1825, nulo: nao vence
  atualizada_por BIGINT NOT NULL FK usuario,
  atualizada_em TIMESTAMPTZ NOT NULL
)
```

Nenhuma tabela existente muda.

## API

Do cliente com sessão (`/api/fidelidade`):

| Método | Caminho | Resposta |
|---|---|---|
| GET | `/carteiras` | Carteiras do cliente: estabelecimento, saldo, pontos que vencem nos próximos 30 dias e o próximo vencimento |
| GET | `/carteiras/{estabelecimentoId}/extrato?pagina&tamanho&tipo` | Extrato paginado, do lançamento mais novo para o mais antigo |

Da equipe (`/api/estabelecimentos/{estabelecimentoId}/fidelidade`):

| Método | Caminho | Resposta |
|---|---|---|
| GET | `/carteiras?busca&pagina&tamanho` | Carteiras do estabelecimento por nome do cliente |
| GET | `/carteiras/{clienteId}` | Resumo da carteira do cliente |
| GET | `/carteiras/{clienteId}/extrato?pagina&tamanho&tipo` | Extrato com autor |
| POST | `/carteiras/{clienteId}/ajustes` | 201 com o lançamento do ajuste |
| GET | `/validade` | Validade atual (`dias` nulo quando não vence) |
| PUT | `/validade` | Altera a validade |
| GET | `/painel?de&ate` | Movimento do período por tipo e por dia e a situação de agora |
| GET | `/vencimentos?dias&pagina&tamanho` | Clientes com pontos que vencem nos próximos `dias` dias |

- `tamanho` de 1 a 100 (padrão 20); `pagina` a partir de 0.
- Cada item do extrato traz: id, tipo, origem, pontos (com sinal), saldo
  depois, quando, motivo, vencimento do lote (crédito), atendimento (id, nome
  do serviço gravado na reserva e início) e número da versão de regra.

Corpo do ajuste: `{"tipo": "CREDITO", "pontos": 50, "motivo": "Cortesia"}`.
Corpo da validade: `{"dias": 180}` ou `{"dias": null}`.

Erros: 400 para validação, 403 para perfil sem permissão, 404 para
estabelecimento ou cliente fora do alcance, 409 para saldo insuficiente.

## Telas

Na página `/administracao/fidelidade`, que já existe:

- **Validade dos pontos**: a validade atual em texto ("Os pontos vencem em
  180 dias" ou "Os pontos não vencem"). O gestor altera; os outros só veem.
- **Carteiras**: busca por nome do cliente e lista com o saldo e os pontos que
  vencem em 30 dias. Ao escolher um cliente, o extrato paginado com tipo,
  pontos com sinal, saldo depois, data e hora locais, atendimento e motivo.
- **Ajuste manual** (só o gestor): crédito ou débito, pontos e motivo, com as
  mesmas regras de forma da API e o erro da API quando ela recusar.
- **Painel de pontos**: período (padrão: últimos 30 dias), cartões com os
  pontos creditados, estornados, expirados e debitados e o líquido, um gráfico
  dos pontos creditados por dia, a situação de agora e os maiores saldos.
- **Pontos a vencer**: prazo (7, 15, 30, 60 ou 90 dias) e a lista dos
  clientes com os pontos que vencem, o primeiro vencimento e o contato.

## O que não pode quebrar

- Registro e correção do comparecimento: o crédito acontece depois do commit,
  numa transação própria. Uma falha na carteira nunca desfaz o registro.
- Reserva, disponibilidade, proteção contra reservas simultâneas e as
  condições acordadas: a carteira só lê o atendimento.
- Regras de fidelidade: a carteira usa o cálculo existente sem mudá-lo.
- Permissões por perfil e filial, como na tabela acima.
- Testes existentes do backend continuam passando.

## Critérios de aceite

- [ ] Testes de idempotência: evento repetido, eventos fora de ordem e
      reprocessamento nunca creditam o mesmo atendimento duas vezes.
- [ ] Testes de estorno: correção para falta estorna, volta para realizado
      credita de novo, e o estorno de pontos já gastos deixa o saldo negativo.
- [ ] Testes de expiração: o lote vence no instante exato, nunca expira duas
      vezes, e os débitos consomem primeiro o que vence antes.
- [ ] Movimentações simultâneas na mesma carteira não perdem saldo nem deixam
      o débito passar do saldo.
- [ ] O painel soma o movimento do período por tipo e por dia local e mostra a
      situação de agora das carteiras.
- [ ] A lista de pontos a vencer traz só os pontos dentro do prazo, na ordem
      do primeiro vencimento.
