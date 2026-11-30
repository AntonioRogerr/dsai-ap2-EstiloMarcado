# Programa de fidelidade: regras por estabelecimento (2026-11-30)

## O que é e por que existe

Na entrevista, os autores da AP1 disseram que o sistema "não oferece
fidelidades, cupons, funcionalidades de gamificação, pontuações, recompensas"
(resposta 3) e colocaram a fidelidade em segundo lugar nas prioridades, com uma
condição: "A fidelidade pode incentivar o retorno, porém é preciso registrar se
o atendimento realmente foi realizado" (resposta 4,
`docs/entrevista-autores-ap1-2026-11.md`).

O registro de comparecimento (`SPEC/2026-11-28-status-de-comparecimento.md`)
resolveu a condição: hoje o atendimento só fica `REALIZADO` quando a equipe
registra que o cliente compareceu. Esta especificação define **quantos pontos**
um atendimento realizado vale. Cada estabelecimento configura as próprias
regras, que podem dar pontos por atendimento realizado, por valor gasto e por
serviço ou variação. As regras têm vigência e versões: o atendimento é
pontuado pela versão vigente no momento em que ele aconteceu, e mudar a regra
depois não muda esse cálculo.

A carteira, o crédito ao evento `AtendimentoRealizado` e o estorno ficam na
issue da carteira e do extrato de pontos. As recompensas e as telas ficam nas
issues seguintes. Esta entrega devolve o cálculo pronto para a carteira usar.

## Situação encontrada no repositório

- Não existe nenhuma tabela, entidade ou código de pontos, regras ou
  recompensas (migrations V1–V18, V100–V101, V200–V204).
- `Estabelecimento` agrupa as filiais (`unidade.estabelecimento_id`, V6). Só o
  administrador da filial principal altera o estabelecimento
  (`EstabelecimentoService.exigirAdministradorPrincipal`).
- O `Atendimento` guarda o snapshot `servicoNome`, `precoAcordado` e
  `duracaoMinutos`, o `inicio` como data e hora locais e o
  `fusoHorarioAgendamento`. `Atendimento.inicioNoTempo()` converte o início em
  instante.
- `ComparecimentoRegistrado` (`AtendimentoRealizado` e `FaltaRegistrada`) já é
  publicado no registro e na correção, com filial, serviço, preço acordado,
  início e fuso.
- Variações de serviço existem no catálogo (`variacao_servico`, V201), mas a
  reserva ainda não grava a variação escolhida. A SPEC de categorias e
  variações deixou isso para a vitrine de opções de corte.
- A agenda confere o acesso a um atendimento em
  `AgendamentoService.detalhar`: o cliente vê só os próprios, e a recepção e o
  administrador veem os da própria filial.

## Regras de negócio

### Versão de regra

Uma **versão** é a configuração completa do programa de um estabelecimento a
partir de um instante (`vigenteDesde`). Ela contém:

- `pontosPorAtendimento`: pontos fixos por atendimento realizado (0 a 10.000).
- `pontosPorFaixa` e `valorDaFaixa`: pontos por valor gasto, como "5 pontos a
  cada R$ 10,00". `pontosPorFaixa` vai de 0 a 10.000. `valorDaFaixa` vai de
  R$ 0,01 a R$ 100.000,00 e é obrigatório quando há pontos por faixa e proibido
  quando não há.
- `bonus`: lista de até 50 bônus. Cada um vale para um serviço (pontos para
  qualquer atendimento daquele serviço), para uma variação de um serviço ou
  para uma categoria de serviço (pontos para qualquer serviço da categoria,
  como "Cabelo" ou "Barba"). Os pontos vão de 1 a 10.000.
- `limitePorAtendimento`: teto opcional de pontos de um atendimento (1 a
  100.000).
- `programaAtivo`: `false` cria uma versão de **pausa**, em que nenhum
  atendimento ganha pontos. Na pausa, todos os outros campos têm de estar
  zerados ou vazios.
- `motivo`: texto opcional de até 500 caracteres, para o histórico.

Com o programa ativo, a versão precisa dar algum ponto: pontos por
atendimento, pontos por faixa ou pelo menos um bônus. Senão, 400.

### Cálculo

Para um atendimento com status, serviço, variação (quando conhecida), preço
acordado e instante:

1. Se o status não é `REALIZADO`: 0 pontos, motivo `NAO_REALIZADO`.
2. Sem versão vigente no instante: 0 pontos, motivo `SEM_REGRA`.
3. Versão vigente de pausa: 0 pontos, motivo `PROGRAMA_PAUSADO`.
4. Senão, a soma das linhas:
   - `ATENDIMENTO`: `pontosPorAtendimento`;
   - `VALOR`: `floor(precoAcordado / valorDaFaixa) × pontosPorFaixa`, ou seja,
     só faixas completas contam (R$ 59,90 com faixa de R$ 10,00 são 5 faixas);
   - `BONUS_VARIACAO`, `BONUS_SERVICO` ou `BONUS_CATEGORIA`: o bônus **mais
     específico**. Se há bônus para a variação do atendimento, vale só ele.
     Senão, vale o bônus do serviço; senão, o da categoria do serviço. Nunca
     se somam.
5. Se a soma passa de `limitePorAtendimento`, o total fica no limite e a
   resposta informa que o teto foi aplicado.

O motivo é `PONTUADO` quando o total é positivo e `SEM_PONTOS` quando a versão
vigente não dá ponto àquele atendimento. As linhas com zero ponto não
aparecem. Preço acordado zero gera zero na linha `VALOR`.

O cálculo não grava nada. A carteira usará o mesmo cálculo para creditar.

### Vigência

- A versão aplicada é a de maior `vigenteDesde` menor ou igual ao **início do
  atendimento** (`inicioNoTempo()`, no fuso gravado na reserva), entre as
  versões não canceladas. Registrar o comparecimento dias depois não muda a
  versão usada.
- Uma versão vale até o `vigenteDesde` da versão seguinte. O fim
  (`vigenteAte`) é calculado na leitura e não é gravado.
- `vigenteDesde` omitido vale "agora". Um `vigenteDesde` no passado é recusado
  (400), porque mudaria os pontos de atendimentos que já aconteceram. O limite
  é de 365 dias à frente.
- Duas versões não canceladas do mesmo estabelecimento não podem começar no
  mesmo instante (409).
- Cada versão recebe um número sequencial por estabelecimento (1, 2, 3...).
  Versões canceladas mantêm o número.
- Publicações simultâneas no mesmo estabelecimento são serializadas pela trava
  da linha do estabelecimento, para o número nunca repetir.

### Cancelamento de versão programada

- Só uma versão que ainda não começou (`vigenteDesde > agora`) pode ser
  cancelada. Versão já vigente ou encerrada: 409. Versão já cancelada: 409.
- O cancelamento grava quem cancelou e quando. A versão continua no histórico,
  e a versão anterior volta a valer até a próxima não cancelada.
- Para mudar a regra vigente, publica-se uma versão nova. Para suspender o
  programa, publica-se uma versão de pausa.

### Bônus

- O serviço do bônus precisa ser de uma filial do estabelecimento, ativa ou
  não. Senão, 400.
- No bônus de variação, a variação precisa ser do serviço informado. Senão,
  400.
- A categoria do bônus precisa ser de uma filial do estabelecimento, ativa ou
  não. Senão, 400. Bônus de categoria não leva serviço nem variação, e bônus
  de serviço não leva categoria (400).
- Um mesmo alvo (serviço, serviço e variação, ou categoria) não pode aparecer
  duas vezes na mesma versão (400).
- Serviços e variações desativados depois da publicação continuam no bônus. A
  versão é uma fotografia e não muda.
- A versão guarda o nome do serviço, da variação ou da categoria de cada bônus
  no momento da publicação, para o histórico continuar legível.
- O atendimento não grava a categoria do serviço. O bônus de categoria usa a
  categoria que o serviço do atendimento tem no momento do cálculo.

### Variação do atendimento

A reserva ainda não grava a variação. Enquanto isso, o atendimento é calculado
sem variação, e só o bônus do serviço se aplica. A simulação aceita a variação,
então o administrador consegue conferir o bônus por variação, que passa a
valer para os atendimentos quando a reserva gravar a variação escolhida.

### Comparação entre versões

Para o histórico ser útil, o administrador precisa ver o que mudou de uma
versão para outra sem ler as duas inteiras.

- Compara duas versões quaisquer do estabelecimento, inclusive canceladas,
  na ordem pedida (`de` → `para`). Comparar uma versão com ela mesma devolve
  listas vazias.
- Campos comparados: `programaAtivo`, `pontosPorAtendimento`,
  `pontosPorFaixa`, `valorDaFaixa` e `limitePorAtendimento`. Cada mudança traz
  o campo, o valor antes e o valor depois.
- Bônus comparados pelo alvo (serviço, serviço e variação, ou categoria):
  incluído (antes nulo), removido (depois nulo) ou com pontos alterados, com
  o nome gravado na versão mais nova que o tem. Ordem alfabética pelo nome.
- Acesso: o mesmo do histórico. Versão inexistente: 404.

### Impacto de uma proposta

Antes de publicar, o administrador precisa saber quanto a regra nova mudaria
a pontuação. O impacto recalcula, com a proposta, os atendimentos `REALIZADO`
de um período passado de todas as filiais do estabelecimento e compara com os
pontos que eles valem pela versão que de fato valia no início de cada um.

- Período `de`–`ate` em datas locais (o dia do atendimento é o dia local do
  seu início, como no relatório de comparecimento), de no máximo 92 dias, com
  `de ≤ ate`. Datas futuras são permitidas, mas só entram atendimentos já
  registrados como realizados.
- A proposta segue as mesmas validações da publicação, inclusive os alvos dos
  bônus. `vigenteDesde` e `motivo` são ignorados.
- O atendimento é calculado sem variação, como nos pontos previstos.
- A resposta traz: quantidade de atendimentos, total atual, total proposto,
  diferença, quantos atendimentos ficam sem pontos em cada lado, quantos
  bateriam no teto da proposta, e os mesmos números por filial, por serviço
  (pelo nome gravado na reserva) e por dia (todos os dias do período, com
  zeros nos dias sem atendimento).
- Nada é gravado. Acesso: o mesmo da simulação.

## Permissões

| Ação | Quem |
|---|---|
| Publicar e cancelar versões | Administrador da filial principal do estabelecimento (ativa) |
| Histórico, versão vigente detalhada, simulação e impacto | Administrador ou recepção de qualquer filial do estabelecimento |
| Pontos previstos de um atendimento | Quem pode ver o atendimento: o cliente dono, ou a recepção e o administrador da filial |
| Regras vigentes resumidas | Público, sem sessão |

- Profissional e cliente não acessam o histórico nem a simulação (403).
- Administrador de outra filial que não a principal não publica (403).
- Estabelecimento de outra equipe: 404, sem revelar que existe.
- O resumo público omite autor, motivo e versões futuras ou canceladas.

## Modelo de dados

Migration `V102__regras_de_fidelidade.sql`:

```sql
regra_fidelidade_versao (
  id BIGSERIAL PK,
  estabelecimento_id BIGINT NOT NULL FK estabelecimento,
  numero INTEGER NOT NULL,              -- unico por estabelecimento
  programa_ativo BOOLEAN NOT NULL,
  pontos_por_atendimento INTEGER NOT NULL DEFAULT 0,  -- 0..10000
  pontos_por_faixa INTEGER NOT NULL DEFAULT 0,        -- 0..10000
  valor_da_faixa NUMERIC(12,2),         -- obrigatorio sse pontos_por_faixa > 0
  limite_por_atendimento INTEGER,       -- 1..100000
  vigente_desde TIMESTAMPTZ NOT NULL,
  motivo VARCHAR(500),
  criada_por BIGINT NOT NULL FK usuario,
  criada_em TIMESTAMPTZ NOT NULL,
  cancelada_em TIMESTAMPTZ, cancelada_por BIGINT FK usuario
)
-- unico (estabelecimento_id, vigente_desde) entre as nao canceladas
-- pausa: pontos zerados, sem faixa, sem limite

regra_fidelidade_bonus (
  id BIGSERIAL PK,
  versao_id BIGINT NOT NULL FK regra_fidelidade_versao ON DELETE CASCADE,
  servico_id BIGINT NOT NULL FK servico,
  variacao_id BIGINT,                   -- sem FK: a V102 roda antes da V201
                                        -- numa base nova; a publicacao confere
  servico_nome VARCHAR(120) NOT NULL,
  variacao_nome VARCHAR(80),
  pontos INTEGER NOT NULL               -- 1..10000
)
-- unico (versao_id, servico_id, coalesce(variacao_id, 0))
```

Migration `V103__bonus_por_categoria.sql`: `regra_fidelidade_bonus` ganha
`categoria_id` e `categoria_nome` (sem FK: a V103 também roda antes da V200
numa base nova), `servico_id` e `servico_nome` passam a aceitar nulo, e cada
bônus tem exatamente um alvo: serviço (com variação opcional) ou categoria.
Uma categoria aparece no máximo uma vez por versão.

Nenhuma tabela existente muda.

## API

Base: `/api/estabelecimentos/{estabelecimentoId}/fidelidade`.

| Método | Caminho | Resposta |
|---|---|---|
| GET | `/regras` | Histórico: versões da mais nova para a mais antiga, com `vigenteAte` calculado e situação (`PROGRAMADA`, `VIGENTE`, `ENCERRADA`, `CANCELADA`) |
| POST | `/regras` | 201 com a versão publicada |
| DELETE | `/regras/{numero}` | 200 com a versão cancelada |
| GET | `/regras/{de}/comparacao/{para}` | O que mudou da versão `de` para a versão `para` |
| GET | `/regras/vigente?em=<instante ISO>` | Versão vigente no instante (padrão: agora). 404 se não houver |
| POST | `/impacto` | Comparação dos pontos atuais com os de uma proposta nos atendimentos realizados de um período (`de`, `ate`, `proposta`) |
| POST | `/simulacao` | Cálculo para um serviço, variação opcional, preço e instante, com a regra vigente ou com uma proposta de versão no corpo |
| GET | `/publica` | Resumo público das regras vigentes agora (sem sessão) |

E `GET /api/agendamentos/{id}/pontos-previstos`: cálculo para o atendimento,
com a versão usada, as linhas, o total, o teto e o motivo.

Corpo da publicação:

```json
{
  "vigenteDesde": "2026-12-01T03:00:00Z",
  "programaAtivo": true,
  "pontosPorAtendimento": 10,
  "pontosPorFaixa": 1,
  "valorDaFaixa": 10.00,
  "limitePorAtendimento": 200,
  "bonus": [
    {"servicoId": 4, "pontos": 5},
    {"servicoId": 4, "variacaoId": 9, "pontos": 15},
    {"categoriaId": 2, "pontos": 3}
  ],
  "motivo": "Lançamento do programa"
}
```

Corpo da simulação: `servicoId`, `variacaoId` opcional, `preco` (≥ 0),
`instante` opcional (padrão: agora) e `proposta` opcional, com o mesmo formato
da publicação. Com proposta, o cálculo usa a proposta como se estivesse
vigente e não grava nada. O serviço precisa ser do estabelecimento.

Erros: 400 para validação, 403 para perfil sem permissão, 404 para
estabelecimento, versão ou atendimento fora do alcance, 409 para início
repetido e cancelamento fora do prazo.

## Telas

Nova página `/administracao/fidelidade`, no menu do administrador como
"Fidelidade" (rota protegida pelo `administradorGuard`). A visão do cliente
(saldo, extrato, recompensas) e o relatório de pontos ficam na issue das telas
de fidelidade.

- **Regra em vigor**: resumo em texto da versão vigente ("10 pontos por
  atendimento · 1 ponto a cada R$ 10,00 · teto de 200 por atendimento"), com
  o início e, se houver, a próxima troca. Sem versão: aviso de que o programa
  ainda não foi configurado.
- **Comparar versões**: escolha de duas versões do histórico e a lista do
  que mudou entre elas (campos e bônus incluídos, removidos ou alterados).
- **Histórico**: cada versão com número, situação (programada, vigente,
  encerrada, cancelada), período de vigência na hora local, bônus com os
  nomes gravados, motivo e autoria. Versão programada tem o botão "Cancelar".
- **Nova versão** (só o administrador da filial principal; os outros veem o
  aviso de que só ela altera o programa): começar agora ou numa data e hora,
  programa ativo ou pausa, pontos por atendimento, pontos por faixa e valor da
  faixa, teto, bônus por serviço ou variação (serviços das filiais ativas do
  estabelecimento e variações ativas de cada um) e motivo. A tela confere as
  mesmas regras de forma da API antes de enviar e mostra o erro da API se ela
  recusar.
- **Simulação**: serviço, variação opcional, preço e data; calcula pela regra
  vigente ou pela proposta que está no formulário, com as linhas do cálculo.
- **Impacto**: período (padrão: últimos 30 dias) e a proposta do formulário;
  cartões com atendimentos, pontos atuais, pontos propostos e diferença, e as
  tabelas por filial, por serviço e por dia, com um gráfico da parcela dos
  atendimentos de cada dia que pontuam com a proposta.
- Datas e horas aparecem na hora local do navegador; valores em reais no
  formato brasileiro.

## O que não pode quebrar

- Reserva, disponibilidade, proteção contra reservas simultâneas e registro de
  comparecimento: nada disso é alterado. A fidelidade só lê o atendimento.
- Condições acordadas na reserva: o cálculo usa o `precoAcordado` do
  atendimento, nunca o preço atual do catálogo.
- Permissões por perfil e filial, como na tabela acima.
- Testes existentes do backend continuam passando.

## Critérios de aceite

- [ ] Testes de cálculo para cada tipo de regra (por atendimento, por valor,
      por serviço e por variação) e para a combinação e o teto.
- [ ] Testes de vigência: a versão aplicada é a vigente no início do
      atendimento, inclusive nas bordas, no fuso da filial e com versões
      canceladas.
- [ ] Só atendimentos `REALIZADO` geram pontos.
- [ ] Publicações simultâneas no mesmo estabelecimento nunca repetem o número
      nem o início da versão.
