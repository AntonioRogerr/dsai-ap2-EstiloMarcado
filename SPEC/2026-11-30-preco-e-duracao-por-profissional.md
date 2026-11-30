# Preço e duração por profissional habilitado (2026-11-30)

## O que é e por que existe

Os autores da AP1 descreveram as opções de corte como "várias opções de
cortes com descrições, preços, durações e **profissionais habilitados**"
(resposta 4, `docs/entrevista-autores-ap1-2026-11.md`). Num salão, o mesmo
serviço costuma ter condições diferentes conforme quem atende: o corte da
profissional sênior custa mais, e o de quem está começando leva mais tempo.
Hoje cada serviço tem um único preço e uma única duração, e
`servico_profissional` só diz quem está habilitado.

Esta especificação permite definir, para cada profissional habilitado,
**preço, duração e intervalo próprios**. O que não for definido continua
vindo do serviço. A agenda passa a reservar o tempo de quem vai atender, e a
reserva grava as condições desse profissional.

Os autores também pediram para preservar "os dados acordados na reserva.
Por exemplo, se um corte mudar de preço ou duração no catálogo, as reservas
já feitas devem manter as condições originais" (resposta 5). Isso vale
também para as condições por profissional.

## Situação encontrada no repositório

- `servico_profissional` (V4) é a tabela de junção do `@ManyToMany` entre
  `Servico` e `Profissional`, com chave `(servico_id, profissional_id)` e
  `ON DELETE CASCADE` nos dois lados. Não tem outras colunas.
- O motor de disponibilidade (`MotorDisponibilidadeService`) calcula os
  horários de todos os profissionais com a duração e o intervalo do serviço.
- A reserva (`AgendamentoService.criar`) valida o horário com a duração do
  serviço, e o construtor de `Atendimento` grava no snapshot `duracaoMinutos`,
  `intervaloMinutos` e `precoAcordado` do serviço.
- A pré-reserva do MCP (`PreReservaService`) grava a duração do serviço e, ao
  consumir, recusa a pré-reserva se a duração ou o intervalo do serviço
  mudaram (`PRE_RESERVA_ALTERADA`).
- A lista de espera (`ListaEsperaService`) usa a duração do serviço para
  conferir se o horário cabe na faixa preferida do cliente.
- Reagendar usa a duração já gravada no atendimento.

## Regras de negócio

### Condições efetivas

- Para cada par serviço + profissional, a condição efetiva de **preço**,
  **duração** e **intervalo** é, campo a campo, a definida para o
  profissional ou, se ela não existir, a do serviço.
- Só profissional **habilitado** no serviço pode ter condições próprias
  (senão, 422). Desabilitar o profissional apaga as condições dele.
- Preço: maior ou igual a zero, com até duas casas. Duração: minutos inteiros
  positivos. Intervalo: minutos inteiros não negativos. Valores ausentes
  voltam ao padrão do serviço.
- Definir condições sem nenhum campo preenchido equivale a voltar ao padrão.

### Agenda

- O motor de disponibilidade calcula os horários de cada profissional com a
  duração e o intervalo efetivos **dele**. O `fim` de cada horário reflete
  essa duração.
- A reserva valida o horário com as condições efetivas do profissional
  escolhido e grava no `Atendimento` o preço, a duração e o intervalo
  efetivos naquele momento.
- Mudar depois o preço ou a duração do serviço, ou as condições do
  profissional, **não altera** reservas já feitas.
- Reagendar continua usando a duração e o intervalo gravados na reserva.
- A pré-reserva do MCP grava a duração e o intervalo efetivos do profissional
  sorteado. Ao consumir, compara com as condições efetivas atuais desse
  profissional; se mudaram, recusa com `PRE_RESERVA_ALTERADA`.
- A lista de espera confere a faixa preferida com o fim do horário oferecido,
  que já usa a duração do profissional.

### Faixa de preço nas vitrines

- Com preços por profissional, o preço do serviço deixa de ser o único valor
  possível. A **faixa de preço** de um serviço vai do menor ao maior preço
  efetivo entre os profissionais **ativos e habilitados** dele.
- A descoberta de filiais (`/api/filiais/publicas`) usa essa faixa: o "a
  partir de" de cada serviço é o menor preço efetivo, e a faixa da filial vai
  do menor ao maior preço efetivo entre os serviços dela.
- O catálogo público da filial (`/api/unidades/{id}/catalogo`) traz, em cada
  serviço, `precoMinimo` e `precoMaximo` com a mesma regra.
- A regra fica num único trecho de SQL usado pelas duas consultas.

### Concorrência

- Mudar as condições de um profissional e reservar com ele ao mesmo tempo
  trava o profissional nas duas operações. A reserva grava sempre as condições
  de antes ou as de depois da mudança, nunca preço de uma e duração de outra.

### Permissões

- Ler e alterar as condições exige o administrador da filial do serviço.
- A consulta pública do serviço mostra, para cada profissional ativo, o preço e
  a duração efetivos.

## Modelo de dados

**V204** `condicao_profissional_servico`: `servico_id`, `profissional_id`
(chave primária composta, FK para `servico_profissional` com
`ON DELETE CASCADE`), `preco` `NUMERIC(12,2)` (`CHECK >= 0`),
`duracao_minutos` (`CHECK > 0`) e `intervalo_minutos` (`CHECK >= 0`), todos
opcionais, e `atualizado_em`. Nenhuma tabela existente muda.

## API

| Método e rota | Quem | O que faz |
|---|---|---|
| `GET /api/servicos/{id}/condicoes` | admin da filial | condições de cada profissional habilitado: efetivas e próprias |
| `PUT /api/servicos/{id}/profissionais/{profissionalId}/condicoes` | admin da filial | define preço, duração e intervalo próprios |
| `DELETE /api/servicos/{id}/profissionais/{profissionalId}/condicoes` | admin da filial | volta ao padrão do serviço (204) |

Em `ServicoResponse`, cada profissional ganha `preco` e `duracaoMinutos`
efetivos. No catálogo público, cada serviço ganha `precoMinimo` e
`precoMaximo`; na descoberta de filiais, `precoMinimo` e `precoMaximo` passam
a considerar os preços por profissional.

## Telas

Nenhuma nesta entrega. A vitrine (#14) mostra os valores por profissional e a
gestão do catálogo (#15) edita as condições.

## O que não pode quebrar

- Sequência serviço → profissional → horário: o cliente continua escolhendo
  nessa ordem; só os horários e valores do profissional mudam.
- Motor de disponibilidade (jornadas, folgas, feriados, bloqueios) e proteção
  contra reservas simultâneas: a ocupação continua sendo gravada pelo trigger
  a partir da duração do atendimento.
- Permissões por perfil e filial.
- Condições acordadas na reserva (`servicoNome`, `precoAcordado`,
  `duracaoMinutos` do `Atendimento`).
- Sem condições próprias, tudo continua exatamente como antes. A suíte de
  regressão do núcleo de agenda continua passando.

## Critérios de aceite

- Teste: alterar o preço no catálogo não muda `precoAcordado` de reserva já
  feita.
- Testes de disponibilidade com durações diferentes por profissional.
