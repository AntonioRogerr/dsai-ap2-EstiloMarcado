# Marcação de comparecimento na agenda e correção do painel (2026-11-29)

## O que é e por que existe

Na entrevista, os autores da AP1 apontaram: "O painel considera realizado um
agendamento passado que não foi cancelado. Se o cliente faltar, a reserva pode
aparecer como realizada. Isso afeta qualquer relatório de comparecimento ou
recompensa por visita" (resposta 2, `docs/entrevista-autores-ap1-2026-11.md`).
Também pediram para preservar "os dados acordados na reserva. Por exemplo, se
um corte mudar de preço ou duração no catálogo, as reservas já feitas devem
manter as condições originais" (resposta 5).

`SPEC/2026-11-28-status-de-comparecimento.md` criou os status `REALIZADO` e
`NAO_COMPARECEU`, o registro, a correção, o lote e a lista de pendentes na API.
Esta especificação leva esse registro para as telas da equipe e corrige os dois
painéis que ainda mostravam informação errada:

- o painel do cliente passa a contar como realizado só o que foi registrado
  como `REALIZADO`, e mostra as faltas e os atendimentos pendentes de registro;
- o painel do profissional mostra o nome do serviço acordado na reserva;
- o profissional e a recepção marcam "Compareceu" ou "Faltou" direto na agenda
  e corrigem um registro dentro do prazo;
- a equipe vê, logo ao abrir a agenda, os atendimentos do dia anterior que
  ficaram sem registro.

## Situação encontrada no repositório

- `AgendamentoService.painel` calcula `realizados` como todo atendimento não
  cancelado cujo início já passou. Um atendimento `NAO_COMPARECEU` ou ainda sem
  registro entra na conta. `ResumoPainel` só tem `proximosAtivos`,
  `realizados` e `cancelados`.
- `AgendaAtendimentoResponse` (`GET /api/painel/agenda`) usa
  `atendimento.getServico().getNome()`. Ao renomear "Corte" para "Corte
  premium", os atendimentos já marcados mudam de nome no painel do
  profissional. O `fim` já usa `duracaoMinutos` do atendimento e continua certo.
  O problema foi registrado em
  `SPEC/2026-11-28-testes-de-regressao-do-nucleo-de-agenda.md`.
- A agenda do profissional devolve `status` e `pendenteRegistro`, mas não
  devolve quando o resultado foi registrado nem até quando ele pode ser
  corrigido. O prazo `app.comparecimento.prazo-correcao` só é conhecido pelo
  `ComparecimentoService`.
- `GET .../comparecimentos/pendentes?de&ate` exige que a tela calcule o dia
  anterior. A recepção pode estar num fuso diferente do da filial, então o
  "ontem" do navegador pode não ser o "ontem" do salão.
- No frontend, `EstadoAgendamento` só tem `AGENDADO`, `CONFIRMADO` e
  `CANCELADO`, e cada tela tem o seu `nomeStatus`. A agenda do profissional
  (`workspace-pages.ts`) e a agenda da recepção (`agenda-operacional.component.ts`)
  não têm nenhuma ação de comparecimento.
- Os estados de interface (carregando, erro, vazio, sem resultado) seguem
  `estados-interface.ts` e `EstadoListaComponent`.

## Regras de negócio

### Painel do cliente

- `realizados`: atendimentos com status `REALIZADO`.
- `naoCompareceu`: atendimentos com status `NAO_COMPARECEU`.
- `pendentesRegistro`: atendimentos `AGENDADO` ou `CONFIRMADO` cujo início já
  passou, no fuso gravado na reserva.
- `cancelados` e `proximosAtivos` mantêm o cálculo atual.
- O histórico continua com os mesmos itens. Cada item mostra a situação em
  texto: Realizado, Não compareceu, Aguardando registro ou Cancelado.
- O cliente não marca nem corrige comparecimento.

### Painel do profissional

- O item da agenda usa o nome do serviço acordado na reserva
  (`Atendimento.servicoNome`), como já faz com a duração.
- O item ganha `registradoEm`, `observacao` e `corrigivelAte`. `corrigivelAte`
  é `registradoEm + app.comparecimento.prazo-correcao`; é nulo sem registro.

### Ações na agenda

- **Compareceu / Faltou** aparecem só para atendimentos pendentes de registro
  (em aberto e com início já passado). Antes do início, a tela não oferece as
  ações; a API continua respondendo 409 `AGENDAMENTO_NAO_INICIADO`.
- **Faltou** pede confirmação antes de enviar, porque a falta pesa na
  fidelidade. **Compareceu** envia direto, para não atrapalhar o dia a dia.
- A observação é opcional, até 500 caracteres.
- **Corrigir** aparece só para atendimentos com resultado registrado e com
  `corrigivelAte` no futuro. Ela troca para o outro resultado e exige motivo de
  3 a 500 caracteres após aparar espaços; o botão fica desabilitado até o
  motivo ser válido.
- Depois do prazo, a tela mostra o resultado sem ação e informa que o prazo de
  correção acabou.
- Enquanto uma ação está sendo enviada, os botões daquele atendimento ficam
  desabilitados: um duplo clique não manda dois pedidos.
- Erros da API viram mensagens em português ligadas ao atendimento:
  `COMPARECIMENTO_JA_REGISTRADO` (alguém registrou antes; a agenda é
  recarregada), `PRAZO_CORRECAO_ENCERRADO`, `AGENDAMENTO_NAO_INICIADO`,
  `AGENDAMENTO_CANCELADO`, `COMPARECIMENTO_SEM_MUDANCA` e
  `COMPARECIMENTO_NAO_REGISTRADO`. Outro erro mostra a mensagem genérica.
- Depois de cada ação bem-sucedida, o item é atualizado com a resposta da API e
  a lista de pendentes é recarregada.

### Pendentes do dia anterior

- O dia anterior é calculado pelo backend no fuso da filial (`unidade.fuso_horario`),
  a partir do relógio do servidor.
- O profissional vê os próprios pendentes; recepção e administrador veem os da
  filial e podem filtrar por profissional.
- A lista agrupa os itens por profissional, em ordem de horário.
- O profissional registra um a um. A recepção e o administrador podem
  selecionar vários itens e registrar todos com o mesmo resultado pelo lote
  existente (até 100). Se o lote falhar, nada é gravado e a tela mostra o
  atendimento e o motivo devolvidos pela API.
- Estados da lista: carregando, erro com "Tentar novamente", vazio com a
  mensagem "Tudo registrado" e conteúdo.

### Pendentes atrasados

- Um atendimento sem registro de dias antes de ontem não pode sumir da vista
  da equipe: sem o registro, a falta ou o comparecimento nunca chegam ao
  relatório nem à fidelidade.
- O backend conta os pendentes dos 7 dias anteriores a hoje (de hoje − 7 até
  ontem), no fuso da filial, e devolve a contagem por dia, só dos dias com
  pendentes, do mais recente ao mais antigo.
- O bloco de pendentes mostra esses dias como opções ("Ontem (2)", "03/10 (1)").
  Escolher um dia carrega os pendentes daquele dia pela consulta por período
  que já existe; as ações e o lote funcionam do mesmo modo.
- O bloco abre no dia anterior. Se ontem não tem pendentes mas outro dia
  tem, ele abre no dia mais recente com pendentes e avisa quantos estão
  atrasados no total.

### Histórico do atendimento

- A linha do tempo (`/agendamentos/:id/historico`) mostra cada evento com nome
  legível (Criação, Confirmação, Cancelamento, Reagendamento, Comparecimento,
  Falta, Correção do registro) e os estados com os mesmos nomes das agendas.
- O horário só aparece nos eventos que o definem ou mudam (criação e
  reagendamento).
- Para a equipe, os eventos de comparecimento mostram quem registrou ou
  corrigiu, usando `GET /api/agendamentos/{id}/comparecimento/historico`. O
  cliente continua vendo a linha do tempo sem o autor.
- A equipe vê no topo a situação atual e as mesmas ações Compareceu, Faltou e
  Corrigir; depois de uma ação, a linha do tempo é recarregada.
- O botão de voltar leva cada perfil à sua agenda: cliente para "Meus
  agendamentos", profissional para "Minha agenda", recepção e administrador
  para a agenda da filial.

## Modelo de dados

Sem migration. Os campos já existem desde `V100__comparecimento.sql`.

## API

| Método e caminho | Quem | Mudança |
|---|---|---|
| `GET /api/me/painel` | cliente | `resumo` ganha `naoCompareceu` e `pendentesRegistro`; `realizados` conta só `REALIZADO` |
| `GET /api/painel/agenda` | profissional | `servico` passa a ser o nome acordado; ganha `registradoEm`, `observacao` e `corrigivelAte` |
| respostas de agendamento (`Resposta`) | equipe | ganham `corrigivelAte` |
| `GET /api/unidades/{id}/comparecimentos/pendentes/dia-anterior?profissionalId` | recepção, admin | novo: `{data, fusoHorario, itens}` com os pendentes do dia anterior da filial |
| `GET /api/painel/comparecimentos/pendentes/dia-anterior` | profissional | novo: o mesmo formato, só da própria agenda |
| `GET /api/unidades/{id}/comparecimentos/pendentes/atrasados?profissionalId` | recepção, admin | novo: `{de, ate, fusoHorario, total, dias: [{data, total}]}` dos 7 dias anteriores a hoje |
| `GET /api/painel/comparecimentos/pendentes/atrasados` | profissional | novo: o mesmo formato, só da própria agenda |

As permissões dos endpoints novos são as mesmas dos pendentes por período:
cliente recebe 403, profissional recebe 403 na rota da filial, recepção e
administrador recebem 403 na rota do painel e a equipe de outra filial recebe
404, sem revelar que a filial existe.

## Telas

- **Painel do cliente:** os cartões de resumo passam a ser Próximos,
  Realizados, Faltas, Aguardando registro e Cancelados. O histórico mostra a
  situação de cada atendimento.
- **Agenda do profissional:** cada item mostra a situação ("Aguardando
  registro" em destaque). O detalhe do atendimento ganha as ações Compareceu,
  Faltou e Corrigir. Acima do calendário fica o bloco "Pendentes de registro", aberto em ontem.
- **Agenda da recepção:** os atendimentos passados ganham as mesmas ações. O
  bloco "Pendentes de registro" permite selecionar vários e registrar em lote.
- **Bloco de pendentes:** ganha a escolha do dia entre os 7 anteriores com
  pendentes e o aviso de atrasados.
- **Histórico do atendimento:** nomes legíveis, autor do registro para a
  equipe, ações de comparecimento e voltar para a agenda do perfil.
- **Relatório operacional:** cada dia com pendentes de registro ganha o atalho
  "Registrar pendentes", que abre a agenda da filial naquele dia, mantendo o
  filtro de profissional do relatório.

## O que não pode quebrar

- Sequência serviço → profissional → horário e a simplicidade de marcar: o
  fluxo de reserva não muda.
- Motor de disponibilidade (jornadas, folgas, feriados, bloqueios) e proteção
  contra reservas simultâneas: o registro continua ocupando o horário; as
  suítes de regressão do núcleo de agenda e de comparecimento continuam
  passando.
- Permissões por perfil e filial: os endpoints novos reaproveitam as
  verificações existentes.
- Condições acordadas na reserva (`servicoNome`, `precoAcordado`,
  `duracaoMinutos`): o painel do profissional passa a respeitá-las também no
  nome do serviço.

## Critérios de aceite

- [ ] Teste que falha se o cálculo antigo de 'realizados' voltar
- [ ] Testes de componente das ações
