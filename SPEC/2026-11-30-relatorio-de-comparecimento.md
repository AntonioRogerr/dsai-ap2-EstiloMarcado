# Relatório de comparecimento (2026-11-30)

## O que é e por que existe

Na entrevista, os autores da AP1 apontaram: "O painel considera realizado um
agendamento passado que não foi cancelado. Se o cliente faltar, a reserva pode
aparecer como realizada. Isso afeta qualquer relatório de comparecimento ou
recompensa por visita" (resposta 2, `docs/entrevista-autores-ap1-2026-11.md`).

`SPEC/2026-11-28-status-de-comparecimento.md` criou os status `REALIZADO` e
`NAO_COMPARECEU`, e `SPEC/2026-11-29-marcacao-de-comparecimento-na-agenda.md`
levou o registro para as agendas da equipe. Agora que a falta é registrada, a
filial consegue medir o comparecimento de verdade. Este relatório responde:

- qual a taxa de comparecimento e de faltas da filial em um período;
- como essa taxa se distribui por profissional, por serviço, por categoria de
  serviço e ao longo do
  tempo (dia, semana ou mês);
- em que dias da semana e horários os clientes mais faltam;
- se a taxa melhorou ou piorou em relação ao período anterior;
- quais clientes faltam com frequência;
- quantos clientes que faltaram voltaram a ser atendidos;
- e permite levar esses números para uma planilha (CSV).

## Situação encontrada no repositório

- `GET /api/unidades/{id}/relatorios/operacionais`
  (`HistoricoRelatorioService.relatorio`) conta, por dia, agendados,
  confirmados, cancelados, realizados, faltas, pendentes de registro e
  correções. É só do administrador, limita o período a 90 dias, não calcula
  taxas por profissional ou serviço, não lista clientes e não exporta.
- O frontend calcula uma taxa de comparecimento só para o total do relatório
  operacional (`rotuloTaxaComparecimento` em `comparecimento-apresentacao.ts`).
- `atendimento.inicio` é a data e hora local da filial no momento da reserva;
  `fuso_horario_agendamento` guarda o fuso. O relatório operacional já usa
  `inicio::date` para o dia e `inicio at time zone fuso_horario_agendamento`
  para saber se o atendimento começou.
- `cliente` tem `nome` e `telefone_contato`; o cliente com conta tem
  `usuario_id`. A recepção já vê nome e telefone na lista de espera.
- O `equipeGuard` do frontend já libera recepção e administrador.
- Não existe exportação CSV em nenhum módulo.

## Regras de negócio

### Quem vê

- Administrador e recepção, só da própria filial (`sessao.unidadeId`).
- Profissional e cliente recebem 403. Equipe de outra filial recebe 404, sem
  revelar que a filial existe (mesmo comportamento do relatório operacional).

### Período e filtros

- `de` e `ate` obrigatórios, `de <= ate`, no máximo 366 dias. Fora disso, 400.
- O dia de um atendimento é o dia local do seu início (`inicio::date`).
- Filtros opcionais: `servicoId`, `profissionalId` e `categoriaId`, que
  precisam ser da filial (senão 404). Valem para todas as visões, inclusive faltas recorrentes
  e CSV.
- Agrupamento da visão por período: `DIA`, `SEMANA` (de segunda a domingo) ou
  `MES`. A primeira e a última faixa são cortadas pelo período pedido; faixas
  sem atendimento aparecem zeradas, para o gráfico não pular datas.

### Contagens e taxas

Para cada linha (total, profissional, serviço, faixa de período):

- `realizados`: status `REALIZADO`;
- `faltas`: status `NAO_COMPARECEU`;
- `pendentes`: `AGENDADO` ou `CONFIRMADO` com início já passado (no fuso da
  reserva, pelo relógio do servidor);
- `futuros`: `AGENDADO` ou `CONFIRMADO` que ainda não começaram;
- `cancelados`: status `CANCELADO`;
- `taxaComparecimento = realizados / (realizados + faltas)`;
- `taxaFaltas = faltas / (realizados + faltas)`;
- `coberturaRegistro = (realizados + faltas) / (realizados + faltas + pendentes)`,
  que mostra o quanto a taxa é confiável: com muitos pendentes, ela ainda pode
  mudar.

Taxas são frações de 0 a 1 com 4 casas decimais (arredondamento meio para
cima). Sem denominador, a taxa é nula: zero registros não é 0% nem 100%.
Pendentes, futuros e cancelados não entram nas taxas.

- Por profissional: uma linha por profissional da filial com pelo menos um
  atendimento no período, em ordem alfabética.
- Por serviço: uma linha por serviço (`servico_id`) com o nome atual do
  catálogo, em ordem alfabética. Renomear o serviço não divide o histórico em
  duas linhas.

### Por categoria de serviço

- Uma linha por categoria (`servico.categoria_id`, criada em
  `SPEC/2026-11-28-categorias-e-variacoes-de-servico.md`) com algum
  atendimento no recorte, em ordem alfabética. Serviços sem categoria somam na
  linha "Sem categoria" (id 0), sempre a última.
- A categoria é a atual do serviço: mover o serviço de categoria move o
  histórico dele junto.
- A resposta traz `categorias` (id e nome de todas as categorias da filial,
  inclusive inativas) para a tela montar o filtro, porque a listagem de
  categorias do catálogo é só do administrador.

### Quando os clientes faltam

- **Por dia da semana:** sete linhas, de segunda a domingo, sempre presentes
  (zeradas quando não há atendimento), pelo dia local do início.
- **Por horário:** uma linha por hora cheia do início local (`09h` conta de
  09:00 a 09:59) com algum atendimento no recorte, em ordem de hora.
- As duas visões usam as mesmas contagens, taxas e filtros das outras.
- **Momento crítico:** a tela destaca o dia da semana e o horário com a maior
  taxa de faltas, considerando só linhas com pelo menos 3 atendimentos
  registrados (menos que isso é ruído). Empate: mais faltas, depois o primeiro
  da ordem. Sem linha elegível, não há destaque.

### Comparação com o período anterior

- O período anterior tem o mesmo número de dias e termina na véspera de `de`
  (pedido de 01/10 a 31/10 compara com 31/08 a 30/09). Mesmos filtros.
- A resposta traz `periodoAnterior` com `de`, `ate`, o `total` e as linhas por
  profissional e por serviço do período anterior.
- A tela mostra a variação das taxas em pontos percentuais (`+5,2 p.p.`,
  `−3,0 p.p.`, `0,0 p.p.`). Sem taxa em um dos dois períodos, não há variação.
  Para a taxa de faltas, subir é ruim; a tela indica isso pela cor e pelo texto
  ("piorou"/"melhorou"), não só pelo sinal.

### Clientes com faltas recorrentes

- Clientes com `faltas >= minimoFaltas` no período e nos filtros.
  `minimoFaltas` é opcional, padrão 2, aceito de 2 a 20.
- Cada item traz `clienteId`, `nome`, `telefone` (do cadastro do cliente ou,
  se não houver, da conta), `faltas`, `realizados`, `pendentes`, `taxaFaltas` e
  `ultimaFalta` (data e hora local do início da última falta).
- Ordem: mais faltas primeiro, depois a falta mais recente, depois o nome.
  No máximo 200 clientes; `limitado: true` avisa quando há mais.
- **Faltas de um cliente:** a equipe abre a lista das faltas de um cliente no
  período e nos filtros: início local, serviço acordado na reserva
  (`servico_nome`), profissional, quando foi registrada e a observação, da mais
  recente para a mais antiga. Cada falta leva ao histórico do atendimento.
  Cliente sem atendimento na filial responde 404.

### Retorno depois da falta

- Considera cada cliente com pelo menos uma falta no recorte (período e
  filtros) e a **última** dessas faltas.
- **Voltou:** o cliente tem um atendimento `REALIZADO` na mesma filial com
  início depois da última falta, em qualquer data até agora, com qualquer
  profissional ou serviço. Voltar a outra filial não conta.
- **Reagendou:** não voltou, mas tem um atendimento `AGENDADO` ou
  `CONFIRMADO` na filial depois da última falta.
- **Sem retorno:** nenhum dos dois.
- `taxaRetorno = voltaram / clientes`, com 4 casas; nula sem clientes.
- Total e uma linha por profissional da última falta, em ordem alfabética.
- Visão `RETORNO` no CSV.

### Exportação CSV

- Uma visão por arquivo: `PROFISSIONAL`, `SERVICO`, `CATEGORIA`, `PERIODO`,
  `DIA_DA_SEMANA`, `HORARIO`, `FALTAS_RECORRENTES` ou `RETORNO`, com os mesmos filtros e as mesmas regras do JSON.
- UTF-8 com BOM, separador `;`, linhas terminadas em CRLF, cabeçalho em
  português. Taxas em percentual com vírgula decimal e uma casa (`87,5`);
  taxa nula vira célula vazia.
- Campos com `;`, aspas ou quebra de linha vão entre aspas, com aspas
  duplicadas (RFC 4180).
- Texto que começa com `=`, `+`, `-`, `@`, tab ou retorno de carro ganha um
  apóstrofo na frente, para a planilha não executar fórmula vinda de um nome de
  cliente.
- Nome do arquivo: `comparecimento-<visao>-<de>-a-<ate>.csv`.

## Modelo de dados

`V101__indices_relatorio_comparecimento.sql`, só índices:

- `atendimento(cliente_id, inicio) WHERE status = 'NAO_COMPARECEU'`, para as
  faltas recorrentes;
- `atendimento(profissional_id, inicio)`, para as consultas do período por
  filial (que passam por `profissional.unidade_id`).

## API

| Método e caminho | Quem | Resposta |
|---|---|---|
| `GET /api/unidades/{id}/relatorios/comparecimento?de&ate&agrupamento&servicoId&profissionalId` | admin, recepção | `{geradoEm, unidadeId, fusoHorario, de, ate, agrupamento, servicoId, profissionalId, total, porProfissional, porServico, porCategoria, porPeriodo, porDiaDaSemana, porHorario, periodoAnterior, categorias}` |
| `GET /api/unidades/{id}/relatorios/comparecimento/faltas-recorrentes?de&ate&minimoFaltas&servicoId&profissionalId` | admin, recepção | `{de, ate, minimoFaltas, limitado, clientes}` |
| `GET /api/unidades/{id}/relatorios/comparecimento/clientes/{clienteId}/faltas?de&ate&servicoId&profissionalId` | admin, recepção | `{clienteId, nome, faltas: [{atendimentoId, inicio, servico, profissional, registradoEm, observacao}]}` |
| `GET /api/unidades/{id}/relatorios/comparecimento/retorno?de&ate&servicoId&profissionalId&categoriaId` | admin, recepção | `{de, ate, total, porProfissional}`; cada linha com `clientes`, `voltaram`, `reagendaram`, `semRetorno` e `taxaRetorno` |
| `GET /api/unidades/{id}/relatorios/comparecimento/exportacao?visao&de&ate&agrupamento&minimoFaltas&servicoId&profissionalId` | admin, recepção | `text/csv` como anexo |

Todas as respostas com `Cache-Control: no-store`, como o relatório operacional.
O relatório operacional e suas permissões não mudam.

## Telas

- Nova página **Relatório de comparecimento** em `/equipe/relatorios/comparecimento`
  (`equipeGuard`), no menu da recepção e do administrador.
- Filtros: período (com atalhos "Últimos 7 dias", "Últimos 30 dias", "Este
  mês" e "Mês passado", no fuso do navegador), agrupamento, serviço,
  profissional e mínimo de faltas. Os filtros ficam na URL, para o link poder
  ser compartilhado.
- Cartões do total: comparecimento, faltas, realizados, pendentes de registro
  e cobertura do registro. Com cobertura abaixo de 80%, aviso para registrar
  os pendentes antes de tirar conclusões.
- Tabelas por profissional, por serviço, por categoria e por período, com as taxas em
  percentual. Por profissional e por serviço, a tabela pode ser ordenada pela
  taxa de faltas.
- Seção "Quando os clientes faltam", com as tabelas por dia da semana e por
  horário e o destaque do momento crítico.
- Variação de cada taxa em relação ao período anterior nos cartões do total e
  nas tabelas por profissional e por serviço.
- Seção "Retorno depois da falta", com os cartões do total e a tabela por
  profissional.
- Lista de clientes com faltas recorrentes, com telefone para contato e o botão
  "Ver faltas", que abre as faltas do cliente com link para o histórico.
- Botão "Baixar CSV" em cada visão.
- Estados: carregando, erro com "Tentar novamente", período inválido (sem
  chamar a API) e vazio ("Nenhum atendimento no período").

## O que não pode quebrar

- Sequência serviço → profissional → horário, motor de disponibilidade e
  proteção contra reservas simultâneas: o relatório só lê.
- Permissões por perfil e filial: o relatório operacional continua só do
  administrador; o novo só abre a própria filial.
- Condições acordadas na reserva: nada aqui altera `servicoNome`,
  `precoAcordado` ou `duracaoMinutos`.
- As suítes de regressão do núcleo de agenda e de comparecimento continuam
  passando.

## Critérios de aceite

- [ ] Testes das consultas com dados de fixture e das permissões
