# Testes de regressão do núcleo de agenda (2026-11-28)

## O que é e por que existe

Na entrevista, os autores da AP1 pediram para preservar "a simplicidade de
marcar um horário e a confiabilidade da agenda. Vale preservar a sequência de
escolha de serviço, profissional e horário, o cálculo de disponibilidade com
jornadas, folgas e bloqueios, e a proteção contra reservas simultâneas. Também
é importante manter as permissões por perfil e filial e os dados acordados na
reserva" (resposta 5, `docs/entrevista-autores-ap1-2026-11.md`). Na resposta
2, contaram que o sistema "já protege a agenda" contra duas pessoas da
recepção oferecerem o mesmo horário do mesmo barbeiro.

As próximas entregas mexem nesse núcleo: preço e duração por profissional
habilitado (#13) e reserva para eventos (#23). Esta especificação define uma
suíte de testes de caracterização que registra o comportamento atual antes
dessas mudanças. A suíte tem de passar antes delas e continuar passando
depois. Se uma entrega precisar mudar uma regra registrada aqui de propósito,
o teste correspondente muda no mesmo PR, com a justificativa na issue.

Esta entrega não altera código de produção nem migrations.

## Situação encontrada no repositório

- **Motor de disponibilidade.** `CalculadoraJanelas` monta as janelas do dia
  nesta ordem: filial e profissional ativos, feriado da filial, afastamento,
  exceção da data (folga ou jornada especial), jornada semanal e bloqueios
  (do dia inteiro ou parciais, da filial ou do profissional).
  `calcularEmLote` faz a mesma composição para vários profissionais na
  consulta pública. `CalculadoraHorarios` gera inícios numa grade de 15
  minutos, com janelas semiabertas, sem atravessar a meia-noite, descartando
  horários passados no relógio da filial e horas inexistentes ou ambíguas nas
  transições de fuso. Também considera o intervalo do serviço depois de cada
  ocupação. `MotorDisponibilidadeService` aceita datas de hoje até hoje + 60
  dias, no fuso da filial.
- **Reserva.** `AgendamentoService.criar` trava o profissional
  (`profissionais.bloquear`), revalida o catálogo e o horário com o mesmo
  motor e grava o `Atendimento` com `servicoNome`, `precoAcordado`,
  `duracaoMinutos` e `intervaloMinutos` copiados do serviço. A tabela
  `agenda_ocupacao` (V17) guarda atendimentos e pré-reservas ativos, e a
  restrição `ex_agenda_ocupacao` (EXCLUDE com `tsrange` semiaberto) recusa
  sobreposição no banco, mesmo que a validação em Java falhe.
- **Permissões.** A `SegurancaConfig` libera as rotas públicas de consulta e
  restringe papéis por rota. Os serviços conferem perfil e filial:
  `exigirEquipe` (recepção ou administrador da própria filial),
  `exigirAcesso` (cliente dono ou equipe da filial; profissional recebe 403),
  `exigirLeitura` e `exigirEscrita` na disponibilidade, e
  `exigirAdministradorDaUnidade` no catálogo e nos feriados e bloqueios da
  filial.
- **Testes existentes.** `CalculadoraHorariosTest`,
  `MotorDisponibilidadeIntegrationTest`, `DisponibilidadeIntegrationTest` e
  `AgendamentoIntegrationTest` cobrem os caminhos principais com um ou dois
  casos por regra. Não há testes unitários de `CalculadoraJanelas` nem de
  `MotorDisponibilidadeService`, não há uma matriz de permissões por endpoint
  e a concorrência só é testada com duas transações.

## Regras de negócio caracterizadas

### Motor de disponibilidade

1. A janela é semiaberta: inclui o início e exclui o fim. Duas janelas
   encostadas não se unem para caber um serviço mais longo.
2. Os inícios caem em múltiplos de 15 minutos, contados a partir da meia-noite.
   Uma janela que começa fora da grade usa o próximo múltiplo.
3. O serviço inteiro (sem o intervalo) precisa caber na janela e no mesmo dia.
   O intervalo do último serviço do dia pode passar do fim da jornada.
4. Uma ocupação existente bloqueia `[início, início + duração + intervalo)`. O
   candidato também reserva o próprio intervalo depois do serviço.
5. Horários que já passaram no relógio da filial não aparecem.
6. Filial ou profissional inativos, feriado da filial, afastamento, folga e
   bloqueio do dia inteiro zeram o dia. A exceção da data substitui a jornada
   semanal. Bloqueios parciais recortam as janelas, e o bloqueio sem
   profissional vale para todos os profissionais da filial.
7. `calcularEmLote` produz, para cada profissional, as mesmas janelas que
   `calcular`.
8. A consulta aceita datas de hoje a hoje + 60 dias. "Hoje" é a data no fuso
   da filial. Data nula, passada ou além do horizonte gera 400.
9. Serviço inativo, de outra filial ou inexistente gera 404. Profissional não
   habilitado, inativo ou de outra filial, quando filtrado, também gera 404.
10. O resultado vem ordenado por início e depois por profissional, sem
    repetições. Pré-reservas ativas ocupam a agenda como atendimentos.

### Reserva

11. A reserva só é aceita num início que o motor ofereceria naquele momento.
    Fora da grade ou do horizonte gera 400. Horário ocupado gera 409
    `HORARIO_INDISPONIVEL`. O reagendamento segue as mesmas regras.
12. Com várias requisições simultâneas para o mesmo profissional e horários
    que se sobrepõem, só uma é aceita. As outras recebem 409 e nenhuma deixa
    dados parciais. Profissionais diferentes reservam em paralelo sem
    interferir uns nos outros.
13. A mesma `Idempotency-Key` enviada em paralelo cria um único atendimento, e
    todas as respostas apontam para ele.
14. Reserva, pré-reserva do checkout e reagendamento disputam a mesma
    ocupação. Um bloqueio novo que atinge um atendimento futuro é recusado
    (409) e não apaga o atendimento.

### Condições acordadas

15. Mudar preço, duração ou intervalo do serviço, ou desativá-lo, não altera
    `servicoNome`, `precoAcordado`, `duracaoMinutos` nem a ocupação de
    reservas já feitas. O motor continua usando a duração histórica dessas
    reservas.

### Permissões por perfil e filial

16. Sem sessão, só as rotas públicas de consulta respondem 200. As demais
    respondem 401, e as escritas sem CSRF respondem 403.
17. Agendamentos: o cliente vê e altera só os próprios agendamentos. Os de
    outros clientes respondem 404. Recepção e administrador atuam só na
    própria filial e recebem 404 em outra filial. O profissional recebe 403
    nas rotas de agendamento da equipe. Confirmar é exclusivo da equipe.
18. Disponibilidade: a equipe da filial lê jornada, exceções e afastamentos.
    Só o administrador da filial e o próprio profissional escrevem. Feriados e
    bloqueios da filial são do administrador. O profissional só mexe nos
    próprios bloqueios.
19. Catálogo, usuários internos e clientes da filial: escrita só pelo
    administrador da filial. O painel do profissional é exclusivo do perfil
    `PROFISSIONAL`.

### Sequência serviço → profissional → horário

20. Pelas rotas públicas, o cliente lista os serviços da filial, vê os
    profissionais habilitados de um serviço, consulta os horários desse
    serviço com ou sem filtro de profissional e reserva um dos horários
    oferecidos.

### Outros caminhos que usam o mesmo núcleo

21. Em cada início da grade de 15 minutos de um dia, a reserva e o
    reagendamento são aceitos se, e somente se, a consulta pública (ou as
    opções de reagendamento) ofereceu aquele início.
22. O MCP devolve os mesmos horários e serviços agendáveis da consulta
    pública, exige a chave do serviço e, sem conta, cria uma pré-reserva que
    ocupa o horário.
23. A lista de espera só aceita preferências dentro do horizonte, e aceitar
    uma oferta ou fazer um encaixe pela recepção passa de novo pelo motor:
    um horário tomado ou bloqueado é recusado.
24. Em fusos com horário de verão, a agenda não oferece nem aceita início ou
    fim em hora inexistente ou repetida.
25. Confirmar e cancelar são idempotentes e registram um evento só. Reserva
    cancelada não é confirmada nem reagendada, e nada muda depois do início
    do atendimento.
26. A recepção reserva para cliente avulso por nome (2 a 120 caracteres) e
    telefone opcional (até 20), ou por um cliente que já reservou na filial,
    nunca pelos dois ao mesmo tempo.
27. Regras inválidas ou duplicadas (jornada, exceção, afastamento, feriado,
    bloqueio) são recusadas e a agenda continua igual.

### Inconsistência encontrada

O painel do profissional (`AgendaAtendimentoResponse`) mostra o nome
**atual** do serviço (`atendimento.getServico().getNome()`), e não o nome
acordado (`servicoNome`). O fim do atendimento usa a duração acordada,
como deveria. Como esta entrega não altera código de produção, os testes
fixam só a duração, e a correção do nome fica para uma issue própria.

Corrigido em `SPEC/2026-11-29-marcacao-de-comparecimento-na-agenda.md`: o
item da agenda passa a usar `servicoNome`, e
`PainelDoProfissionalTest.painelUsaADuracaoAcordadaMesmoDepoisDeMudarOCatalogo`
volta a conferir o nome acordado.

## Modelo de dados

Nenhuma mudança. Os testes de integração usam o PostgreSQL real com as
migrations do Flyway (Testcontainers), como os testes existentes.

## API

Nenhuma rota nova nem alterada. Os testes exercitam as rotas existentes de
`AgendamentoController`, `MotorDisponibilidadeController`,
`DisponibilidadeController`, `MinhaDisponibilidadeController`,
`ServicoController`, `FilialController`, `UsuarioInternoController`,
`PainelProfissionalController`, `PreReservaController`,
`ListaEsperaController` e `McpInternalController`.

## Telas

Nenhuma.

## Organização dos testes

- Testes unitários (sem banco) ficam junto dos existentes, no pacote
  `disponibilidade`: `JanelaTrabalho`, `CalculadoraHorarios`,
  `CalculadoraJanelas` e `MotorDisponibilidadeService`, com Mockito para os
  repositórios.
- Testes de integração ficam no pacote `regressao` e herdam uma base comum
  com o container, o relógio fixo, a montagem do cenário (filial, profissional,
  serviço, jornada) e os perfis de acesso, para não repetir preparação entre
  as classes.
- Os testes de concorrência usam um `CountDownLatch` para soltar as threads
  juntas, contam sucessos e falhas e conferem o estado final do banco.
- O agendador da lista de espera expira solicitações pelo relógio do banco,
  e não pelo relógio fixo dos testes. Por isso os testes registram a oferta
  direto na tabela e exercitam o aceite e o encaixe, que passam pelo motor.

## O que não pode quebrar

- Sequência serviço → profissional → horário e a simplicidade de marcar.
- Motor de disponibilidade (jornadas, folgas, feriados, bloqueios, grade de 15
  minutos, horizonte de 60 dias) e proteção contra reservas simultâneas.
- Permissões por perfil e filial.
- Condições acordadas na reserva (`servicoNome`, `precoAcordado`,
  `duracaoMinutos` do `Atendimento`).
- Os testes existentes continuam como estão.

## Critérios de aceite

- [ ] Os testes rodam antes de #13 e #23 e continuam verdes depois.
