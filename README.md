# Estilo Marcado

[![CI](https://github.com/AntonioRogerr/dsai-ap2-EstiloMarcado/actions/workflows/ci.yml/badge.svg?branch=main)](https://github.com/AntonioRogerr/dsai-ap2-EstiloMarcado/actions/workflows/ci.yml)

> Agendamentos simples para clientes e uma rotina organizada para salões de beleza e barbearias.

- **Aplicação em produção (AP2):** <https://estilomarcado-ap2.samuelsantos.qzz.io>
  (o commit publicado aparece em `/api/versao` e no rodapé)
- **Repositório da AP2:** <https://github.com/AntonioRogerr/dsai-ap2-EstiloMarcado>
- **Repositório original (AP1):** <https://github.com/samuel06santos/dsai-ap1-EstiloMarcado>
- **Relatório final da AP2:** [docs/RELATORIO-FINAL-AP2.md](docs/RELATORIO-FINAL-AP2.md)

**Equipe**

| Pessoa | GitHub | Papel |
| --- | --- | --- |
| João Samuel Dias Santos | `samuel06santos` | Autor da AP1 (versão original do sistema) |
| Renan Vieira | — | Autor da AP1 (versão original do sistema) |
| Antonio Roger | `AntonioRogerr` | AP2: CI, regressão, comparecimento, relatórios e fidelidade |
| Polyana Moraes | `polysamo` | AP2: deploy e versão, catálogo (categorias, variações, fotos e condições por profissional) e relatório final |

Na AP2, Antonio Roger e Polyana Moraes herdaram o sistema da AP1 e o
mantiveram e evoluíram entre 27 e 30/11/2026. O que mudou está resumido na
[seção 20](#20-ap2-manutenção-e-evolução) e detalhado no relatório final.

---

## Sumário

1. [O que é e para que serve](#1-o-que-é-e-para-que-serve)
2. [Problema que resolve](#2-problema-que-resolve)
3. [Perfis de usuário](#3-perfis-de-usuário)
4. [Funcionalidades](#4-funcionalidades)
5. [Como o sistema funciona (fluxo completo)](#5-como-o-sistema-funciona-fluxo-completo)
6. [Diagramas de usuário e usabilidade](#6-diagramas-de-usuário-e-usabilidade)
7. [Arquitetura e stack](#7-arquitetura-e-stack)
8. [Modelo de dados](#8-modelo-de-dados)
9. [API REST](#9-api-rest)
10. [Segurança](#10-segurança)
11. [Testes e qualidade](#11-testes-e-qualidade)
12. [Como rodar (desenvolvimento)](#12-como-rodar-desenvolvimento)
13. [Seed de dados mock](#13-seed-de-dados-mock)
14. [Implantação em produção](#14-implantação-em-produção)
15. [Estrutura do repositório](#15-estrutura-do-repositório)
16. [Desenvolvimento orientado por specs](#16-desenvolvimento-orientado-por-specs)
17. [Rastreabilidade de IA](#17-rastreabilidade-de-ia)
18. [Contagem de linhas (cloc)](#18-contagem-de-linhas-cloc)
19. [Servidor MCP remoto](#19-servidor-mcp-remoto)
20. [AP2: manutenção e evolução](#20-ap2-manutenção-e-evolução)

---

## 1. O que é e para que serve

O **Estilo Marcado** é uma aplicação web que organiza a rotina de salões de
beleza e barbearias. Em um único sistema, ela conecta quatro tipos de usuário —
cliente, profissional, recepção e administrador — em torno de uma agenda
confiável.

O sistema reúne:

- o cadastro do estabelecimento, suas filiais, profissionais e serviços;
- a descoberta pública de filiais por nome e pelos serviços oferecidos;
- a configuração da jornada de trabalho e das indisponibilidades (folgas,
  feriados, férias e bloqueios);
- o cálculo de **horários realmente disponíveis**, considerando tudo isso;
- o ciclo de vida do atendimento (agendar, confirmar, cancelar e reagendar);
- lista de espera com encaixe de vagas, notificações, histórico e relatórios;
- o registro de comparecimento (`REALIZADO` ou `NAO_COMPARECEU`) e o
  relatório de comparecimento com exportação CSV *(AP2)*;
- catálogo com categorias, variações de serviço (opções de corte) com fotos e
  preço/duração próprios por profissional *(AP2)*;
- programa de fidelidade com regras versionadas por estabelecimento e
  carteira de pontos *(AP2)*.

O cliente encontra serviços e horários válidos e acompanha os próprios
atendimentos. A equipe administra a agenda do dia sem conflitos. A administração
configura as regras que fazem o agendamento funcionar.

## 2. Problema que resolve

Hoje, a agenda de muitos salões é controlada por mensagens e anotações
dispersas. Isso gera:

- **sobreposição de horários** para o mesmo profissional;
- perda de informação sobre quem marcou o quê, quando e com quem;
- dificuldade de acompanhar atendimentos, cancelamentos e reagendamentos;
- desencontro entre a disponibilidade "oferecida" e a disponibilidade "real".

O Estilo Marcado centraliza essas informações e garante, **no banco de dados e
na aplicação**, que um profissional nunca tenha dois atendimentos ativos
sobrepostos. A disponibilidade exibida é sempre calculada a partir da jornada,
exceções, feriados, bloqueios, afastamentos e ocupações reais.

## 3. Perfis de usuário

| Perfil | Descrição | Principais capacidades |
| --- | --- | --- |
| **Cliente** (`CLIENTE`) | Público final. | Consultar filial, serviços e horários; agendar, cancelar, reagendar e repetir reservas; entrar na lista de espera e aceitar ofertas; ver painel, histórico e notificações; editar contato. |
| **Profissional** (`PROFISSIONAL`) | Atende e gerencia a própria agenda. | Ver agenda em visões dia/semana/mês; manter jornada, folgas, jornadas especiais, afastamentos e bloqueios próprios; registrar e corrigir o comparecimento dos próprios atendimentos; ver notificações e perfil. |
| **Recepção** (`RECEPCAO`) | Opera a agenda da filial. | Ver/confirmar/reagendar/cancelar atendimentos; criar agendamento para cliente existente ou avulso; gerir a fila da lista de espera e realizar encaixes; registrar comparecimento (individual ou em lote) e ver o relatório de comparecimento. |
| **Administrador** (`ADMINISTRADOR`) | Configura a filial/estabelecimento. | Gerir filiais, profissionais, serviços, categorias, variações, fotos, preço/duração por profissional, equipe e conta; cadastrar feriados e bloqueios de filial; ver relatórios operacionais e de comparecimento; configurar o programa de fidelidade e ajustar carteiras de pontos; editar dados do estabelecimento. |

Cada conta interna pode ter no máximo um profissional vinculado e pertence a uma
filial. O cliente é identificado pela sessão — nunca por um identificador
enviado pelo navegador.

## 4. Funcionalidades

### 4.1 Autenticação e controle de acesso

> A integração com Firebase Authentication para senha e Google é configurada em
> [deploy/FIREBASE_AUTH.md](deploy/FIREBASE_AUTH.md). O fluxo abaixo descreve a
> autenticação anterior enquanto `FIREBASE_AUTH_ENABLED=false`.

- Cadastro de cliente com ativação por e-mail (link com token).
- Convite de contas internas (profissional, recepção, administrador) enviado
  pelo administrador.
- Login com sessão em servidor (Spring Session JDBC), cookie `HttpOnly` +
  `SameSite=Lax` (e `Secure` em produção), proteção **CSRF** por duplo envio.
- Recuperação e redefinição de senha por e-mail.
- Bloqueio automático da conta após **5 falhas de login em 15 minutos**
  (desbloqueio automático após 15 minutos).
- Limite de requisições por IP e por e-mail (login, cadastro, reenvio e
  recuperação) contra força bruta e abuso.
- Auditoria de eventos de segurança (`LOGIN`, `LOGOUT`, `CADASTRO`,
  `REDEFINICAO_SENHA`, `CONVITE_ACEITO`, alterações de acesso, etc.).
- Bootstrap opcional de administradores por e-mails configurados no ambiente, sem senha fixa versionada.

### 4.2 Estabelecimento, filiais, profissionais e catálogo

- Um **estabelecimento** agrupa várias **filiais** (`unidade`), com endereço,
  telefone, fuso horário IANA e uma única filial **principal** por
  estabelecimento.
- **Profissionais** pertencem a uma filial, possuem apresentação e podem ser
  ativados/desativados (desativar é recusado se houver atendimentos futuros).
- **Serviços** pertencem a uma filial e definem **duração**, **preço** e
  **intervalo** (pausa após o atendimento). Cada serviço é habilitado para um
  conjunto de profissionais.
- O catálogo é versionado por migrações Flyway e tem unicidade de nome por
  filial (case/acento-insensível), resistente a corrida.
- Visitantes podem abrir `/filiais` sem conta, buscar por nome de filial ou
  estabelecimento e combinar tags de serviços. A tag **Todos** limpa os filtros
  de serviço; as demais mostram filiais que oferecem qualquer serviço escolhido.
  A seleção, a busca e a página ficam na URL ao abrir uma filial e voltar.

### 4.3 Jornada, folgas, feriados, férias e bloqueios

| Conceito | Abrangência | Efeito |
| --- | --- | --- |
| Jornada semanal | Profissional | Padrão repetitivo, até 4 intervalos por dia (ISO 1–7). |
| Exceção de data | Profissional | `FOLGA` fecha o dia; `JORNADA_ESPECIAL` substitui a jornada. |
| Feriado | Filial | Fecha o dia para todos os profissionais da filial. |
| Férias / afastamento | Profissional | Fecha o período inteiro (inclusive). |
| Bloqueio de agenda | Filial ou profissional | Remove uma janela do dia sem alterar a jornada. |

Toda alteração que deixaria um atendimento futuro ativo fora da disponibilidade
é **recusada** (HTTP `409`), com a lista de conflitos. As escritas usam bloqueios
pessimistas para serializar com o agendamento.

### 4.4 Motor de disponibilidade

O motor calcula os horários oferecidos para um **serviço** em uma **data**,
opcionalmente filtrando por **profissional**.

- Considera apenas hoje até o **60º dia** futuro, na data local da filial.
- Trabalha com janelas semiabertas `[início, fim)`.
- Gera inícios em uma **grade fixa de 15 minutos**; descarta início passado,
  horários ambíguos/inexistentes por fuso (DST) e períodos que não cabem na
  mesma janela.
- A **pausa** do serviço (`intervaloMinutos`) ocupa a agenda: nem o novo serviço
  começa durante a ocupação anterior, nem o próximo atendimento começa antes do
  fim da pausa do novo.
- Ocupações usam a duração/intervalo **históricos salvos no atendimento**, para
  que editar o catálogo não mude a ocupação de reservas antigas.

### 4.5 Agendamento

- Criação de atendimento com status `AGENDADO`, copiando snapshots de nome do
  serviço, preço, fuso, duração e intervalo.
- Confirmação (`CONFIRMADO`) pela equipe, idempotente e apenas antes do início.
- Cancelamento pelo cliente dono ou pela equipe, com motivo opcional.
- Reagendamento para um novo horário válido, voltando a `AGENDADO`.
- Criação exige o cabeçalho **`Idempotency-Key`** (UUID): repetir a mesma chave
  com o mesmo pedido devolve o mesmo resultado, sem segunda reserva;
  reutilizá-la com pedido diferente retorna `409 CHAVE_IDEMPOTENCIA_REUTILIZADA`.
- Cliente pode criar/reservar apenas para si; a equipe informa um cliente
  existente **ou** um cliente avulso (nome + telefone).

### 4.6 Proteção contra conflitos e concorrência

Garantia em **duas camadas**:

1. **Aplicação:** transação com bloqueio pessimista (`PESSIMISTIC_WRITE`) na
   linha do profissional (e do atendimento, no reagendamento); revalidação de
   catálogo, janelas e ocupações dentro da transação.
2. **Banco:** `EXCLUDE USING gist` (`ex_atendimento_ocupacao`) sobre
   `profissional_id` e a interseção de `tsrange`, válida apenas para
   `AGENDADO`/`CONFIRMADO`. Dois atendimentos ativos nunca se sobrepõem, mesmo
   por escrita direta no banco.

Perdedor de uma disputa recebe `409 HORARIO_INDISPONIVEL`, sem expor dados da
outra reserva. Cancelar não ocupa; confirmar não duplica o período.

### 4.7 Lista de espera, encaixes e notificações

- Cliente registra **uma solicitação ativa** por filial e serviço, com período
  e faixa de horário preferenciais e profissional opcional.
- O sistema varre a fila periodicamente e emite **ofertas** de horários que se
  encaixam, com prazo de expiração (15 minutos).
- O cliente aceita uma oferta e o agendamento é criado; ao aceitar/mudar
  preferências, as demais ofertas ficam indisponíveis.
- A equipe pode fazer **encaixe manual** mediante autorização explícita do
  cliente.
- **Notificações internas** (com contagem de não lidas) e **e-mails** por
  outbox, com deduplicação e backoff de reenvio. O usuário liga/desliga
  lembretes e avisos de lista.

### 4.8 Histórico e relatórios

- Cada atendimento tem uma trilha de eventos (`CRIACAO`, `CONFIRMACAO`,
  `CANCELAMENTO`, `REAGENDAMENTO`) visível conforme o vínculo do usuário.
- Relatório operacional por filial (período de até 90 dias): estados por dia,
  eventos, encaixes e solicitações ativas da lista de espera.

### 4.9 Painéis por perfil

- **Cliente:** painel com próximo atendimento, próximos horários, resumo
  (ativos/realizados/cancelados), histórico e atalhos.
- **Profissional:** agenda em dia/semana/mês e gestão de disponibilidade.
- **Recepção:** agenda operacional da filial e fila de lista de espera.
- **Administrador:** visão geral do estabelecimento/filial, equipe, catálogo,
  feriados/bloqueios, relatórios e fidelidade.

### 4.10 Comparecimento *(AP2)*

- Depois do início do atendimento, a equipe registra `REALIZADO` ou
  `NAO_COMPARECEU`. Antes do início o registro é recusado
  (`409 AGENDAMENTO_NAO_INICIADO`).
- Atendimentos `AGENDADO`/`CONFIRMADO` com início já passado aparecem como
  **pendentes de registro** (situação calculada, não gravada), com atalhos na
  agenda e no painel para o dia anterior e para os atrasados.
- A recepção e o administrador podem registrar até 100 pendentes da filial de
  uma vez; o lote é atômico.
- A correção troca um resultado pelo outro, com motivo obrigatório, dentro de
  `app.comparecimento.prazo-correcao` (padrão 48 h). Registro e correção geram
  eventos no histórico do agendamento.
- `REALIZADO` e `NAO_COMPARECEU` continuam ocupando a agenda, então uma
  correção nunca colide com outra reserva. O painel do cliente deixou de
  tratar agendamento passado como realizado.

### 4.11 Relatório de comparecimento *(AP2)*

Em `/equipe/relatorios/comparecimento`: taxas de comparecimento e falta por
profissional, serviço, categoria, dia da semana, horário e período;
comparação com o período anterior de mesmo tamanho; faltas recorrentes e
faltas de um cliente; retorno dos clientes depois da falta; gráficos e
exportação de cada visão em CSV (com proteção contra injeção de fórmula).

### 4.12 Catálogo: categorias, variações, fotos e condições *(AP2)*

- **Categorias** agrupam os serviços da filial.
- **Variações** (opções de corte) pertencem a um serviço, com descrição rica e
  recomendações.
- **Fotos** das variações, com capa e miniaturas. O upload valida o tipo pelos
  bytes iniciais, o tamanho (2 MB) e as dimensões, e regrava a imagem sem EXIF.
- **Condições por profissional:** cada profissional habilitado pode ter
  preço, duração e intervalo próprios para um serviço. A reserva grava as
  condições do profissional escolhido, e o motor de horários usa essa duração.
  A descoberta pública e o catálogo mostram a faixa de preço.

### 4.13 Fidelidade: regras por estabelecimento *(AP2)*

- Regras **versionadas** com vigência: pontos por atendimento, por faixa de
  valor e bônus por serviço, variação ou categoria, com teto e
  arredondamento.
- Publicação, cancelamento de versão programada, histórico e comparação entre
  versões. Publicações simultâneas são serializadas.
- **Simulação** de pontos pela regra vigente ou por uma proposta e **impacto**
  da proposta sobre os atendimentos realizados (por dia).
- Resumo público das regras vigentes, sem sessão.
- Tela do administrador em `/administracao/fidelidade`.

### 4.14 Fidelidade: carteira e extrato de pontos *(AP2)*

- Crédito ao registrar `REALIZADO` e estorno quando o registro vira falta. A
  idempotência vem do estado do atendimento, então eventos repetidos ou
  reprocessados chegam ao mesmo saldo.
- Pontos em **lotes** com validade configurável; uma tarefa diária expira os
  lotes vencidos e outra reprocessa atendimentos fora de sincronia.
- Ajuste manual pela equipe, extrato com autor, painel de pontos do
  estabelecimento (movimento por tipo e por dia), clientes com pontos a
  vencer e exportação do extrato e dos lançamentos em CSV.
- O histórico do agendamento mostra a situação dos pontos daquele
  atendimento.

### 4.15 Versão publicada *(AP2)*

`GET /api/versao` (público) devolve o commit, a data do build e a versão do
schema. O rodapé do frontend mostra o commit, e o deploy usa essa rota para
conferir o que foi publicado.

## 5. Como o sistema funciona (fluxo completo)

### 5.1 Visão de alto nível

```mermaid
flowchart LR
    U[Usuário / Navegador] -->|HTTPS 443| NG[nginx do host<br/>TLS, rate limit, anti-scanner, fail2ban]
    NG -->|127.0.0.1:8081| FE[Frontend Angular<br/>servido por nginx interno]
    FE -->|/api e /actuator| BE[Backend Spring Boot]
    BE --> DB[(PostgreSQL 17<br/>Flyway)]

    subgraph Docker Compose
        FE
        BE
        DB
    end
```

Em produção, apenas o `nginx` do host é público. O frontend publica apenas em
`127.0.0.1`; backend e banco não publicam portas.

### 5.2 Fluxo de agendamento do cliente (fim a fim)

```mermaid
sequenceDiagram
    actor Cliente
    participant Web as Frontend Angular
    participant API as Backend Spring Boot
    participant DB as PostgreSQL

    Cliente->>Web: Abre /unidades/:id
    Web->>API: GET /unidades/:id/publico e /servicos
    Cliente->>Web: Escolhe serviço, profissional e data
    Web->>API: GET .../servicos/:id/horarios?data=
    API->>DB: janelas + ocupações ativas
    DB-->>API: janelas e atendimentos
    API-->>Web: horários disponíveis (grade de 15 min)
    Cliente->>Web: Escolhe horário -> /unidades/:id/revisar
    Web->>API: POST /unidades/:id/agendamentos (Idempotency-Key)
    API->>API: lock no profissional, revalida catálogo e slots
    API->>DB: INSERT atendimento (constraint EXCLUDE)
    alt sucesso
        DB-->>API: atendimento persistido
        API-->>Web: 201 Created
        Web-->>Cliente: Agendamento confirmado
    else conflito
        DB-->>API: violação de exclusão
        API-->>Web: 409 HORARIO_INDISPONIVEL
        Web-->>Cliente: Horário ocupado, sugere alternativas
    end
```

### 5.3 Ciclo de vida do atendimento

```mermaid
stateDiagram-v2
    [*] --> AGENDADO: criação (cliente ou equipe)
    AGENDADO --> AGENDADO: reagendamento
    AGENDADO --> CONFIRMADO: confirmação (equipe)
    CONFIRMADO --> AGENDADO: reagendamento
    AGENDADO --> CANCELADO: cancelamento
    CONFIRMADO --> CANCELADO: cancelamento
    AGENDADO --> REALIZADO: comparecimento (após o início)
    CONFIRMADO --> REALIZADO: comparecimento (após o início)
    AGENDADO --> NAO_COMPARECEU: falta (após o início)
    CONFIRMADO --> NAO_COMPARECEU: falta (após o início)
    REALIZADO --> NAO_COMPARECEU: correção (até 48 h)
    NAO_COMPARECEU --> REALIZADO: correção (até 48 h)
    CANCELADO --> [*]
    REALIZADO --> [*]
    NAO_COMPARECEU --> [*]
```

`AGENDADO`, `CONFIRMADO`, `REALIZADO` e `NAO_COMPARECEU` ocupam a agenda;
`CANCELADO` não ocupa. Os estados de comparecimento entraram na AP2 (V100).

### 5.4 Como a disponibilidade é calculada

```mermaid
flowchart TD
    A[Profissional + data] --> B{Filial e profissional ativos?}
    B -- não --> Z[Zero janelas]
    B -- sim --> C{Há feriado da filial?}
    C -- sim --> Z
    C -- não --> D{Afastamento cobre a data?}
    D -- sim --> Z
    D -- não --> E{Exceção de data?}
    E -- FOLGA --> Z
    E -- JORNADA_ESPECIAL --> F[Intervalos da exceção]
    E -- sem exceção --> G[Jornada semanal do dia da semana]
    F --> H
    G --> H[Subtrai bloqueios de filial e do profissional]
    H --> I[Janelas efetivas ordenadas]
    I --> J[Gera inícios na grade de 15 min]
    J --> K{Passado, DST ambíguo ou não cabe na janela?}
    K -- sim --> L[Descarta]
    K -- não --> M{Intersecta atendimento ativo?}
    M -- sim --> L
    M -- não --> N[Horário disponível]
```

### 5.5 Estados da conta

```mermaid
stateDiagram-v2
    [*] --> PENDENTE: cadastro (cliente) ou convite (equipe)
    PENDENTE --> ATIVA: ativação / aceite de convite
    ATIVA --> BLOQUEADA: 5 falhas de login em 15 min
    BLOQUEADA --> ATIVA: 15 min ou redefinição de senha
    ATIVA --> DESATIVADA: administrador desativa
    DESATIVADA --> ATIVA: administrador reativa
    ATIVA --> [*]
```

### 5.6 Lista de espera e ofertas

```mermaid
stateDiagram-v2
    [*] --> ATIVA: cliente entra na lista
    ATIVA --> ATIVA: atualiza preferências
    ATIVA --> ATENDIDA: aceita oferta ou encaixe da equipe
    ATIVA --> CANCELADA: cliente ou equipe cancela
    ATIVA --> EXPIRADA: período preferido passou
    ATENDIDA --> [*]
    CANCELADA --> [*]
    EXPIRADA --> [*]
```

As ofertas emitidas para uma solicitação seguem `ENVIADA → ACEITA`,
`EXPIRADA` ou `INDISPONIVEL`.

## 6. Diagramas de usuário e usabilidade

### 6.1 Mapa de navegação por perfil

| Perfil | Rotas principais | Guard |
| --- | --- | --- |
| Público | `/` (início), `/filiais`, `/checkout`, `/entrar`, `/cadastro`, `/ativar`, `/acao-email`, `/recuperar-conta`, `/redefinir-senha`, `/convite`, `/unidades/:id`, `/unidades/:id/revisar` | — |
| Comum autenticado | `/conta`, `/notificacoes`, `/agendamentos/:id/historico` | `autenticadoGuard` |
| Cliente | `/`, `/meus-agendamentos`, `/lista-espera` | `autenticadoGuard` |
| Profissional | `/profissional/agenda`, `/profissional/disponibilidade`, `/minha-filial` | `profissionalGuard` |
| Recepção | `/equipe/agendamentos`, `/equipe/lista-espera`, `/equipe/relatorios/comparecimento` *(AP2)*, `/minha-filial` | `equipeGuard` |
| Administrador | `/administracao/estabelecimento`, `/administracao/agenda`, `/administracao/usuarios`, `/administracao/relatorios`, `/administracao/fidelidade` *(AP2)*, `/equipe/*` | `administradorGuard` |

### 6.2 Fluxo do cliente

```mermaid
flowchart LR
    P[Página pública da filial] --> S[Escolhe serviço e data]
    S --> H[Consulta horários]
    H --> R[Revisar agendamento]
    R -->|logado| C[Confirma reserva]
    R -->|visitante| E[Entrar / Criar conta]
    E --> C
    C --> PA[Painel do cliente]
    PA --> M[Meus agendamentos]
    M --> A{Cancelar / Reagendar / Agendar novamente}
    PA --> L[Lista de espera]
```

### 6.3 Fluxo da equipe (recepção) e do administrador

```mermaid
flowchart TD
    ADM[Administrador] --> EST[Configura filial e estabelecimento]
    EST --> PROF[Profissionais]
    EST --> SERV[Serviços, duração e preço]
    EST --> DISP[Jornada, feriados e bloqueios]
    EST --> USR[Equipe e convites]
    DISP --> AGENDA[Agenda disponível]
    PROF --> AGENDA
    SERV --> AGENDA

    REC[Recepção] --> OP[Agenda operacional da filial]
    AGENDA --> OP
    OP --> CONF[Confirmar atendimento]
    OP --> REAG[Reagendar]
    OP --> CANC[Cancelar]
    OP --> CRIA[Criar para cliente existente ou avulso]
    REC --> FILA[Fila da lista de espera]
    FILA --> ENC[Encaixe com autorização do cliente]
    ADM --> REL[Relatórios operacionais]
```

### 6.4 Usabilidade

- **Layout consistente:** cabeçalho fixo, sidebar com ícone + rótulo e destaque
  da rota atual, área principal com título e ações primárias visíveis.
- **Responsivo:** sidebar vira drawer abaixo de 760 px (abre por botão, fecha por
  `Escape`, clique fora ou navegação); sem rolagem horizontal a partir de 320 px.
- **Estados claros:** carregando, vazio, sucesso e erro padronizados
  (`.loading-state`, `.empty-state`, `.notice`), com `role="status"`,
  `role="alert"` e `aria-live`.
- **Acessibilidade:** foco visível, alvos de toque adequados, navegação por
  teclado no calendário (`role="grid"`) e menus com `aria-expanded` /
  `aria-current`.
- **Calendário reutilizável:** visões mês/semana/dia, navegação ‹ › Hoje e
  seleção de dia; em telas estreitas inicia no modo dia.
- **Idioma e formato:** pt-BR, datas com `Intl.DateTimeFormat` e moeda em BRL.
- **Segurança percebida:** a interface nunca decide autorização sozinha —
  esconder um botão não é controle de acesso; o backend sempre revalida.

## 7. Arquitetura e stack

| Camada | Tecnologia |
| --- | --- |
| Backend | Java 21, Spring Boot 4.1.1 (MVC, Data JPA, Security, Validation, Mail, Session JDBC, Actuator) |
| Frontend | Angular 20.3 (standalone, signals, `OnPush`), TypeScript 5.9 |
| Banco de dados | PostgreSQL 17 |
| Migrações | Flyway: `V1`–`V18` (AP1), `V100`–`V104` e `V200`–`V204` (AP2) |
| Servidor MCP | Python, FastMCP (`src/mcp`) |
| Testes backend | JUnit 5, Spring Boot Test, Testcontainers (PostgreSQL real), Spring Security Test, JaCoCo |
| Testes frontend | `node --test` com cobertura LCOV |
| CI/CD | GitHub Actions (`ci.yml` com seis jobs e `deploy.yml` por SSH restrito) |
| Empacotamento | Docker multi-stage; desenvolvimento via Docker Compose |
| Produção | Docker Compose + nginx do host (TLS) + fail2ban |

O backend é um **monólito modular**, organizado por domínio: `autenticacao`,
`catalogo` (com `condicao` e `foto`), `estabelecimento`, `disponibilidade`,
`agendamento` (inclui o comparecimento), `operacao`, `painel`, `relatorio`,
`fidelidade` (com `carteira`), `versao` e `mcp`. O frontend é uma SPA Angular
sem SSR, com fallback de rotas no nginx.

As migrations da AP2 usam duas faixas de número (V1xx e V2xx) porque foram
criadas em paralelo pela dupla. Por isso `spring.flyway.out-of-order` está
ligado: a produção aplicou V200–V204 antes de V100–V104, enquanto uma base nova
aplica na ordem numérica. As próximas migrations devem ser numeradas acima de
V204.

## 8. Modelo de dados

```mermaid
erDiagram
    ESTABELECIMENTO ||--o{ UNIDADE : "possui"
    UNIDADE ||--o{ PROFISSIONAL : "tem"
    UNIDADE ||--o{ SERVICO : "oferece"
    SERVICO }o--o{ PROFISSIONAL : "habilitado"
    USUARIO ||--o| PROFISSIONAL : "conta de"
    USUARIO ||--o| CLIENTE : "conta de"
    USUARIO }o--|| UNIDADE : "pertence a"
    CLIENTE ||--o{ ATENDIMENTO : "marca"
    PROFISSIONAL ||--o{ ATENDIMENTO : "atende"
    SERVICO ||--o{ ATENDIMENTO : "referencia"
    PROFISSIONAL ||--o{ JORNADA_INTERVALO : "jornada"
    PROFISSIONAL ||--o{ EXCECAO_JORNADA : "excecoes"
    PROFISSIONAL ||--o{ AFASTAMENTO : "afastamentos"
    UNIDADE ||--o{ FERIADO : "feriados"
    UNIDADE ||--o{ BLOQUEIO_AGENDA : "bloqueios"
    ATENDIMENTO ||--o{ AGENDAMENTO_EVENTO : "historico"
    LISTA_ESPERA ||--o{ LISTA_ESPERA_OFERTA : "ofertas"
    LISTA_ESPERA ||--o| ATENDIMENTO : "gera"
    USUARIO ||--o{ NOTIFICACAO_INTERNA : "recebe"
    USUARIO ||--o{ NOTIFICACAO_OUTBOX : "emails"
    USUARIO ||--o{ TOKEN_USUARIO : "tokens"
```

Tabelas principais: `estabelecimento`, `unidade`, `profissional`, `servico`,
`servico_profissional`, `cliente`, `usuario`, `token_usuario`,
`evento_seguranca`, `jornada_intervalo`, `excecao_jornada`,
`excecao_jornada_intervalo`, `afastamento`, `feriado`, `bloqueio_agenda`,
`atendimento`, `agendamento_evento`, `agendamento_idempotencia`, `lista_espera`,
`lista_espera_evento`, `lista_espera_oferta`, `notificacao_preferencia`,
`notificacao_interna`, `notificacao_outbox`, `spring_session`, além de
`pre_reserva`, `agenda_ocupacao` e das tabelas `mcp_*` do servidor MCP.

Tabelas novas da AP2:

| Migration | Tabelas / mudanças |
| --- | --- |
| V100 | Status `REALIZADO`/`NAO_COMPARECEU` e campos de registro no `atendimento` |
| V101 | Índices do relatório de comparecimento |
| V102, V103 | `regra_fidelidade_versao`, `regra_fidelidade_bonus` (bônus por categoria) |
| V104 | `carteira_pontos`, `lancamento_pontos`, `lote_pontos`, `validade_pontos` |
| V200, V201 | `categoria_servico`, `variacao_servico` |
| V202, V203 | `foto_variacao` e miniaturas |
| V204 | `condicao_profissional_servico` |

Todas são aditivas; só a V100 troca uma restrição existente
(`ck_atendimento_status`).

## 9. API REST

Resumo por módulo (detalhes nos controllers em `src/backend/...`):

| Módulo | Base | Exemplos |
| --- | --- | --- |
| Autenticação | `/api/autenticacao` | `POST /cadastros`, `/sessoes`, `/ativacoes`, `/recuperacoes`, `/redefinicoes`, `/convites`; `GET/DELETE /sessao`; `GET /csrf` |
| Perfil | `/api/usuarios/me` | `GET`, `PATCH` |
| Contas internas | `/api/unidades/{id}/usuarios-internos` | `GET`, `POST`, `PATCH`, `POST /{id}/reenviar-convite` |
| Estabelecimento | `/api/estabelecimentos/{id}` | `GET`, `PATCH`, `POST /unidades` |
| Filiais | `/api/unidades/{id}` e `/api/unidades/me` | `GET /publico`, `PATCH`, CRUD de profissionais |
| Descoberta pública | `/api/filiais/publicas` | `GET ?busca=&servico=&pagina=&tamanho=`; `GET /servicos` para as tags. Repetir `servico` combina filtros por OU. |
| Catálogo | `/api/unidades/{id}/servicos`, `/api/servicos/{id}` | `GET`, `POST`, `PUT`, `PATCH /ativar|/desativar` |
| Disponibilidade | `/api/unidades/{id}/profissionais/{pid}/...` | jornada, janelas, exceções, afastamentos, feriados, bloqueios |
| Autoatendimento | `/api/profissionais/me/...` | jornada, janelas, exceções, afastamentos, bloqueios |
| Motor de horários | `/api/unidades/{u}/servicos/{s}/horarios` | `GET ?data=&profissionalId=` |
| Agendamento | `/api/unidades/{u}/agendamentos`, `/api/me/agendamentos`, `/api/agendamentos/{id}` | criar, listar, detalhar, confirmar, cancelar, reagendar |
| Painel | `/api/me/painel`, `/api/painel/agenda` | painel do cliente e agenda do profissional |
| Lista de espera | `/api/unidades/{u}/lista-espera`, `/api/me/lista-espera` | entrar, listar, cancelar, ofertas, aceitar, encaixe |
| Notificações | `/api/me/notificacoes` | lista, contagem, leitura, preferências |
| Histórico/relatórios | `/api/agendamentos/{id}/eventos`, `/api/unidades/{u}/relatorios/operacionais` | eventos e indicadores |
| Versão *(AP2)* | `/api/versao` | `GET` público: commit, data do build e versão do schema |
| Comparecimento *(AP2)* | `/api/agendamentos/{id}/comparecimento`, `/api/unidades/{u}/comparecimentos`, `/api/painel/comparecimentos/pendentes` | registrar (`POST`), corrigir (`PATCH`), histórico, lote, pendentes (`/dia-anterior`, `/atrasados`) |
| Relatório de comparecimento *(AP2)* | `/api/unidades/{u}/relatorios/comparecimento` | visões, `/faltas-recorrentes`, `/clientes/{id}/faltas`, `/retorno`, `/exportacao` (CSV) |
| Catálogo estendido *(AP2)* | `/api/unidades/{u}/catalogo`, `/api/unidades/{u}/categorias`, `/api/servicos/{id}/variacoes`, `/api/variacoes/{id}/fotos`, `/api/fotos/{id}`, `/api/servicos/{id}/condicoes` | catálogo público, categorias, variações, fotos (`/capa`, `/conteudo`, `/miniatura`), condições por profissional (`PUT`/`DELETE .../profissionais/{pid}/condicoes`) |
| Fidelidade: regras *(AP2)* | `/api/estabelecimentos/{id}/fidelidade/regras` | versões, `/impacto`, `/simulacao`, `/publica` (pública); `GET /api/agendamentos/{id}/pontos-previstos` |
| Fidelidade: carteira *(AP2)* | `/api/fidelidade/carteiras` (cliente), `/api/estabelecimentos/{id}/fidelidade/carteiras` (equipe) | extrato, `/ajustes`, `/validade`, `/painel`, `/vencimentos`, `/lancamentos.csv`, `/carteiras/{clienteId}/extrato.csv`; `GET /api/agendamentos/{id}/pontos` |

Códigos de erro relevantes: `400` (validação), `401` (não autenticado), `403`
(acesso negado), `404` (não encontrado), `409` (conflito/idempotência),
`422` (token inválido/regra de negócio), `429` (limite de requisições).

## 10. Segurança

- **Sessão em servidor** (Spring Session JDBC), cookie `HttpOnly`,
  `SameSite=Lax` e `Secure` em produção; regeneração de ID no login.
- **CSRF** por cookie `XSRF-TOKEN` + header `X-XSRF-TOKEN` com token mascarado.
- **Senhas** com BCrypt (`cost` 12) e regra mínima de 8–72 caracteres com letra e
  número; e-mail normalizado e único.
- **Bloqueio de conta** após 5 falhas e **rate limit** por IP/e-mail.
- **Tokens** de ativação, convite e recuperação guardados apenas como hash
  SHA-256, com validade curta e uso único.
- **Autorização** sempre pela sessão; consultas escopadas por unidade/perfil.
- **Auditoria** de eventos de segurança em `evento_seguranca`.
- **Produção:** TLS no nginx do host, HSTS, CSP, headers de segurança, rate limit
  em três faixas, bloqueio silencioso (`444`) de scanners e fail2ban. Backend e
  banco sem porta pública. Segredos só em `deploy/.env.production`.
- **Rotas públicas novas da AP2** são só `GET` (catálogo, variações, fotos,
  versão e resumo da fidelidade) e escondem o que está inativo. As demais
  conferem perfil e filial no serviço, com testes de matriz de permissões por
  módulo.
- **Upload de fotos** validado pelos bytes iniciais, tamanho (2 MB) e
  dimensões, regravado sem EXIF; nginx e Spring limitam a requisição a 3 MB.
- **Deploy:** a chave SSH do GitHub Actions só executa `deploy <SHA>`, e o
  servidor confere se o SHA é o topo da `main`.
- **Varredura de segredos:** gitleaks no CI e no histórico inteiro, sem
  vazamentos; os falsos positivos revisados ficam em `.gitleaksignore`.

Passo a passo completo em [`deploy/README.md`](deploy/README.md).

## 11. Testes e qualidade

- **146 classes de teste** de backend em `tests/backend/br/ufpa/dsai/estilomarcado/...`
  (eram 20 na AP1) cobrindo autenticação, estabelecimento/filiais, catálogo
  (categorias, variações, fotos e condições), disponibilidade, motor de
  horários, agendamento, comparecimento, relatórios, fidelidade e carteira,
  painéis, operação, versão, migrações e CSRF. O Maven usa esse diretório como
  fonte de testes.
- **Regressão do núcleo de agenda** (`regressao/`, issue #28): escrita antes
  das mudanças da AP2 na agenda, com disputas reais em PostgreSQL e matrizes
  de permissões.
- Testes de integração usam **PostgreSQL real via Testcontainers**, inclusive
  para validar concorrência (`ReservasSimultaneasTest`, `DisputaPelaAgendaTest`,
  `ConcorrenciaDasCondicoesTest`, `ConcorrenciaDaCarteiraTest`) e a constraint
  `EXCLUDE`.
- Testes de migração verificam os estados intermediários do Flyway.
- **23 arquivos de teste** do frontend em `tests/frontend/` (eram 6),
  executados por `npm test`, cobrem as funções de apresentação puras das
  telas: datas, fusos, descoberta, agenda, comparecimento, relatório,
  variações, fidelidade, notificações e versão.
- `tests/ci/` (pytest) cobre os scripts de deploy, duplicação, LCOV e limites
  de upload; `tests/mcp/` cobre o contrato do servidor MCP.
- TypeScript em modo `strict` e templates Angular com `strictTemplates`.

**CI (`.github/workflows/ci.yml`)**, em todo PR e push na `main`:

| Job | O que verifica |
| --- | --- |
| `backend` | Testes Maven com Testcontainers e cobertura JaCoCo |
| `frontend` | Build, testes e cobertura LCOV |
| `mcp` | Testes do servidor MCP |
| `duplicacao` | jscpd: no máximo 5% de duplicação nas linhas novas desde a AP1 |
| `seguranca` | gitleaks e `npm audit` (barra vulnerabilidades críticas) |
| `cobertura-diff` | Pelo menos 70% das linhas novas do PR cobertas |

Execute da raiz do repositório:

```powershell
mvn -f src/backend/pom.xml test   # JDK 21, Maven 3.9+ e Docker disponíveis
npm --prefix src/frontend test
npm --prefix src/frontend run build
```

As instruções e os pré-requisitos das duas suítes estão em
[`tests/README.md`](tests/README.md).

## 12. Como rodar (desenvolvimento)

Com Docker Desktop em execução:

```powershell
Copy-Item .env.example .env
docker compose up --build
```

Serviços locais:

| Serviço | URL |
| --- | --- |
| Frontend Angular | `http://localhost:4200` |
| API Spring Boot | `http://localhost:8080` |
| Saúde da API | `http://localhost:8080/actuator/health` |
| pgAdmin | `http://localhost:5050` |
| Mailpit (e-mails de teste) | `http://localhost:8025` |

As credenciais locais de PostgreSQL e pgAdmin estão em `.env`. Não use esses
valores em produção e não versione esse arquivo.

## 13. Seed de dados mock

Depois de subir os containers, popule o banco com dados de exemplo (filiais,
profissionais, serviços, contas de acesso, clientes vinculados e avulsos,
jornadas, atendimentos, lista de espera e notificações):

```powershell
# Windows / PowerShell
docker compose up --build -d
scripts/seed.ps1
```

```bash
# Linux / macOS
docker compose up --build -d
scripts/seed.sh
```

A seed cria o estabelecimento **Estilo Marcado**, usa a faixa de IDs
`1000+` e é idempotente. Para recriar do zero (preservando as migrações):

```powershell
scripts/seed.ps1 -Reset
```

```bash
scripts/seed.sh --reset
```

Com `FIREBASE_AUTH_ENABLED=true`, as contas fictícias `@estilomarcado.dev`
criadas pela seed podem permanecer sem UID Firebase no perfil local `docker`;
isso não impede a API de iniciar, mas essas contas não conseguem entrar até
serem importadas. Contas reais sem UID continuam impedindo a inicialização, e
em produção a checagem exige UID para todas as contas. Veja
[`deploy/FIREBASE_AUTH.md`](deploy/FIREBASE_AUTH.md) antes de importar contas.

Contas mock criadas (senha única: `Estilo@2026`):

| E-mail | Perfil |
| --- | --- |
| `admin@estilomarcado.dev` | ADMINISTRADOR (Unidade Centro) |
| `recepcao@estilomarcado.dev` | RECEPCAO (Unidade Centro) |
| `admin.batista@estilomarcado.dev` | ADMINISTRADOR (Unidade Batista Campos) |
| `ana.souza@estilomarcado.dev` | PROFISSIONAL (Ana Souza) |
| `carlos.lima@estilomarcado.dev` | PROFISSIONAL (Carlos Lima) |
| `beatriz.rocha@estilomarcado.dev` | PROFISSIONAL (Beatriz Rocha) |
| `diego.mendes@estilomarcado.dev` | PROFISSIONAL (Diego Mendes) |
| `cliente@estilomarcado.dev` | CLIENTE |
| `joao.pereira@estilomarcado.dev` | CLIENTE |
| `maria.oliveira@estilomarcado.dev` | CLIENTE |

## 14. Implantação em produção

A aplicação está publicada em <https://estilomarcado-ap2.samuelsantos.qzz.io> com
Docker Compose, nginx do host (TLS + segurança) e fail2ban. O guia operacional
completo, incluindo DNS, certificado, fail2ban, firewall, verificação, backup e
atualização, está em [`deploy/README.md`](deploy/README.md).

O [guia de CI/CD](deploy/CI_CD.md) configura a publicação automática após
merge na `main`, com testes aprovados, backup do banco, healthchecks e
verificação do commit pela API pública.

Desde a AP2, o deploy é automático. Quando o CI passa num push na `main`, o
workflow `.github/workflows/deploy.yml` conecta por SSH com uma chave restrita
(`scripts/deploy/acesso_ssh.py` e `executar_restrito.py`, instalados por
`instalar_acesso_restrito.sh`) e roda `scripts/deploy/producao.sh`. O script
compila as imagens, grava um `pg_dump` em
`deploy/backups/pre-deploy-<data>-<sha12>.sql.gz`, sobe os containers e, no
fim, `verificar_versao.py` confere o commit em `/api/versao`.

A instalação da AP2 convive com a da AP1 no mesmo servidor: o projeto do
compose se chama `estilo-marcado-ap2-prod`, containers e imagens têm o sufixo
`ap2` e as portas são próprias (`FRONTEND_BIND` 8083, `MCP_BIND` 8084). As
fotos do catálogo ficam no volume `fotos_catalogo` (`APP_FOTOS_DIRETORIO`).

Resumo manual:

```bash
docker compose --env-file deploy/.env.production -f docker-compose.prod.yml up -d --build
```

Não há rollback automático. Os caminhos de rollback (revert, publicação
manual de um commit anterior, restauração do `pg_dump` e como desligar o
deploy automático) estão na seção 6.2 do
[relatório final](docs/RELATORIO-FINAL-AP2.md#62-rollback). O backup não
inclui o volume das fotos.

## 15. Estrutura do repositório

```text
.
├── .github/             # workflows de CI e deploy, Dependabot
├── .claude/ .codex/     # configuração dos agentes (permissões do MCP)
├── deploy/              # nginx do host, fail2ban, env de produção, guias de CI/CD, Firebase e MCP
├── diario/              # diário de desenvolvimento
├── docs/                # relatório final da AP2 e entrevista com os autores da AP1
├── prompts/sessoes/     # exportação bruta das sessões de IA e resumo de tokens
├── scripts/
│   ├── ci/              # duplicação no código novo e preparo do LCOV
│   ├── deploy/          # deploy em produção, acesso SSH restrito e verificação de versão
│   └── seed.*           # seed.ps1, seed.sh e seed.sql
├── SPEC/                # especificações datadas (fonte da verdade)
├── tests/               # suítes do backend, frontend, CI e MCP
├── src/
│   ├── backend/         # API Java/Spring Boot + migrações Flyway
│   ├── frontend/        # SPA Angular (standalone)
│   └── mcp/             # servidor FastMCP remoto
├── docker-compose.yml       # ambiente de desenvolvimento
├── docker-compose.prod.yml  # ambiente de produção
└── README.md
```

## 16. Desenvolvimento orientado por specs

Cada parte do sistema possui uma especificação datada em `SPEC/`, commitada
**antes** do código que ela descreve. Mudanças substanciais de rumo recebem uma
nova spec indicando qual documento foi substituído. As specs são a fonte da
verdade dos fluxos e critérios de aceitação deste README.

Specs existentes: visão geral, ambiente de desenvolvimento, autenticação,
estabelecimentos/filiais/profissionais, catálogo, painel profissional, painel do
cliente, navegação/Meu perfil, motor de disponibilidade, jornada/folgas/feriados,
agenda do profissional, agendamento, proteção contra concorrência, lista de
espera/notificações/relatórios, seed, descoberta pública de filiais e
segurança/produção.

Specs da AP2 (27 a 30/11/2026): CI com quality gates, entrevista e
investigação de uso, deploy próprio e endpoint de versão, testes de regressão
do núcleo de agenda, status de comparecimento, marcação de comparecimento na
agenda, relatório de comparecimento, categorias e variações de serviço, fotos
e descrição rica das variações, preço e duração por profissional, regras de
fidelidade por estabelecimento, carteira e extrato de pontos e relatório
final. O fluxo combinado na AP2 foi: SPEC commitada na branch da issue antes
do código e merge por PR aprovado pela outra pessoa da dupla. As exceções
(commits diretos na `main` em 27 e 28/11) estão na seção 20.3.

## 17. Rastreabilidade de IA

Os prompts e exportações brutas das sessões de IA ficam em `prompts/sessoes/`,
incluindo tentativas que falharam, correções e prompts curtos. Todo commit de
implementação termina com trailers como:

```text
Agent: deepseek/<modelo-exato> + manual
Spec: SPEC/AAAA-MM-DD-nome-da-parte.md
```

Na AP2, o agente foi o Claude Code com o modelo Claude Opus 5.5, e os
trailers ficaram assim:

```text
Agent: claude-code/claude-opus-5-5
Spec: SPEC/AAAA-MM-DD-nome-da-parte.md
```

291 dos 296 commits da AP2 (98,3%) têm os dois trailers; os cinco sem
trailer são ajustes manuais de deploy de 28/11. Cada dia com commit de agente
tem a sessão salva em `prompts/sessoes/` com um arquivo `.tokens.json` ao lado,
que registra o consumo de tokens. O custo está na seção 5 do relatório final.

### O que ficou de fora?

A [SPEC de visão geral](SPEC/2026-09-30-visao-geral.md) define como fora do
escopo inicial:

1. Processamento de pagamentos reais.
2. Integração direta com WhatsApp ou outros mensageiros externos.
3. Aplicativos nativos para Android e iOS.
4. Marketplace entre estabelecimentos diferentes.
5. Importação de dados de sistemas de terceiros.

### Três prompts: o que melhor funcionou, o que pior funcionou e o que mudou o rumo do projeto, e por quê

Entre os prompts registrados em `prompts/sessoes/`, estes três se destacam pelos
resultados documentados nas respectivas sessões:

1. **O que melhor funcionou — atalhos e estados da interface.** O pedido foi:
   “Mova a SPEC/temp/2026-10-05-atalhos-contextuais-e-estados-da-interface.md
   para SPEC/, e depois faça o commit dela nos padrões estabelecidos do projeto.
   Implemente e teste a SPEC. Não faça push, apenas quando eu mandar.” Ele
   definiu o arquivo, a ordem das etapas e o limite de publicação. A sessão
   registrou a SPEC e a implementação em commits separados, 9 testes passando,
   build do frontend concluído e nenhum push. [Sessão OpenCode](prompts/sessoes/2026-10-06-1358-deepseek-v4-flash.json).

2. **O que pior funcionou — configuração de segurança para produção.** O prompt
   pediu Docker de produção e a configuração do Nginx e Fail2ban já instalados
   no servidor. A entrega foi ampla, mas a configuração publicada usou
   `http2 on;`, incompatível com a versão do Nginx do servidor: `nginx -t`
   falhou e foi necessário um commit corretivo. O pedido não informava a versão
   do Nginx, e o agente assumiu uma compatibilidade que não havia verificado.
   A falha foi corrigida depois. [Sessão OpenCode](prompts/sessoes/2026-10-01-0020-deepseek-v4-flash.json).

3. **O que mudou o rumo do projeto — decisão sobre Firebase Authentication.**
   O trecho decisivo pediu “uma avaliação técnica completa” entre migrar o
   login por e-mail e senha para o Firebase Authentication ou manter o login
   local em paralelo com o Google via Firebase. A decisão registrada foi migrar
   senha e Google para o Firebase, mantendo permissões e dados dos usuários no
   backend. Isso mudou a arquitetura de autenticação e levou à
   [SPEC](SPEC/2026-10-05-firebase-authentication.md) e à sua implementação. A
   validação com um projeto Firebase real ainda dependia das credenciais.
   [Sessão Codex](prompts/sessoes/2026-10-05-0603-codex-gpt-6-sol.jsonl).

## 18. Contagem de linhas (cloc)

> Os números desta seção são do fim da AP1 (commit `6d92a36`, 20/10/2026). O
> que entrou na AP2 está na [seção 20.3](#203-métricas-medidas).

### Os números: linhas, specs, prompts, sessões e horas

| Medida | Quantidade |
| --- | ---: |
| Linhas de código (`cloc`) | 23.342 |
| SPECs versionadas em `SPEC/` | 25 |
| Prompts de usuário distintos nas exportações | 97 |
| Sessões | 10 IDs distintos em 27 arquivos exportados |
| Horas de trabalho | Não aferidas pelas exportações |

Os prompts foram contados por ID de mensagem, sem repetir pedidos presentes em
mais de uma exportação e sem contar metadados de interface ou anexos isolados.
Os arquivos de sessão registram eventos e horários, mas não uma medição
confiável das horas de trabalho.

Resultado informado para os arquivos versionados, produzido com
[`cloc`](https://github.com/AlDanial/cloc) v1.98:

```bash
cloc . --vcs=git --exclude-dir=node_modules,vendor,dist,build,prompts --exclude-lang=Markdown,JSON,YAML,CSV,Text,SVG --not-match-f='(lock|\.min\.)'
```

Foram identificados 315 arquivos de texto, dos quais 300 são únicos e 60 foram
ignorados. A execução levou 13,91 s (18,8 arquivos/s; 1.923,6 linhas/s).

| Linguagem | Arquivos | Em branco | Comentários | Código |
| --- | ---: | ---: | ---: | ---: |
| Java | 184 | 2.188 | 287 | 14.537 |
| TypeScript | 33 | 432 | 46 | 6.152 |
| SQL | 17 | 68 | 164 | 1.023 |
| CSS | 7 | 15 | 1 | 660 |
| JavaScript | 11 | 48 | 0 | 460 |
| Python | 1 | 32 | 18 | 164 |
| Maven | 1 | 5 | 0 | 120 |
| PowerShell | 1 | 19 | 19 | 93 |
| Bourne Shell | 1 | 12 | 15 | 82 |
| Dockerfile | 4 | 28 | 13 | 38 |
| HTML | 1 | 0 | 0 | 13 |
| **Total** | **261** | **2.847** | **563** | **23.342** |

Essa contagem inclui os testes versionados, as migrações SQL e a seed.

## 19. Servidor MCP remoto

O servidor FastMCP em `src/mcp` oferece descoberta pública, leitura da agenda
própria com autorização OAuth do Estilo Marcado e operações de escrita sujeitas
à confirmação do agente. O arquivo `.mcp.json` conecta o agente ao endpoint
HTTPS; `.claude/settings.json`, `opencode.json` e `.codex/config.toml`
permitem leituras e pedem aprovação antes das escritas em cada cliente.
O login do site continua por e-mail/senha ou Google e usa a sessão HTTP; o
cliente MCP recebe um JWT separado após código de autorização e PKCE.
O JWT dura cinco minutos e é renovado pelo cliente com refresh token rotativo,
sem novo login enquanto a autorização permanecer válida.
Pré-reservas anônimas duram dez minutos e são concluídas em `/checkout`.
Veja [o guia de implantação](deploy/README.md#mcp-remoto) e a
[SPEC](SPEC/2026-10-17-servidor-fastmcp-e-checkout-de-pre-reserva.md).

### Uso local com Docker

No `.env` local, gere `MCP_SERVICE_KEY` e `MCP_CHECKOUT_KEY` separadamente com
`python -c "import base64,secrets; print(base64.b64encode(secrets.token_bytes(32)).decode())"`.
O checkout exige **exatamente 32 bytes em Base64 padrão**. Use
`MCP_ISSUER=http://localhost:4200` e
`MCP_AUDIENCE=http://127.0.0.1:8000/mcp`; inicie com
`docker compose up -d --build backend frontend mcp` e aguarde o backend responder
em `http://localhost:8080/actuator/health`.

Configure a URL do MCP no cliente como `http://127.0.0.1:8000/mcp` durante o
desenvolvimento. A porta `8000` atende o transporte MCP e sua descoberta OAuth;
o login e a emissão do token usam o site em `http://localhost:4200`. O proxy de
desenvolvimento do Angular não é usado para o transporte MCP. Em OpenCode, altere
temporariamente `opencode.json`; em Codex, `.codex/config.toml`. Faça
`opencode mcp auth estilo_marcado` ou `codex mcp login estilo_marcado`, conforme
o cliente, e restaure as URLs HTTPS antes de versionar a configuração de produção.

## 20. AP2: manutenção e evolução

Na AP2 (27 a 30/11/2026), Antonio Roger e Polyana Moraes herdaram o sistema
da AP1, de João Samuel Dias Santos e Renan Vieira, e o mantiveram e
evoluíram. O detalhamento, com os comandos usados em cada medida, está no
[relatório final](docs/RELATORIO-FINAL-AP2.md). A conversa com os autores da
AP1 está em [docs/entrevista-autores-ap1-2026-11.md](docs/entrevista-autores-ap1-2026-11.md).

### 20.1 O que herdamos

Cerca de 23 mil linhas: backend Java 21/Spring Boot, PostgreSQL com Flyway,
frontend Angular 20 e servidor MCP em Python. O sistema já tinha a sequência
serviço → profissional → horário, o motor de disponibilidade, a proteção
contra reservas simultâneas (restrição `EXCLUDE`), as permissões por perfil e
filial e o snapshot de preço e duração na reserva. Faltavam CI, deploy
automático e uma forma de registrar se o cliente compareceu.

### 20.2 O que entregamos

296 commits na `main`, 12 PRs mergeados e 13 issues fechadas:

| Frente | Issues | PRs | Responsável |
| --- | --- | --- | --- |
| Primeiras impressões e entrevista com os autores da AP1 | #2, #3 | commits diretos | Antonio Roger |
| CI com quality gates | #4 | commits diretos | Antonio Roger |
| Deploy próprio e endpoint de versão | #5 | #30, #31 | Polyana Moraes |
| Testes de regressão do núcleo de agenda | #28 | #34 | Antonio Roger |
| Status de comparecimento | #8 | #35 | Antonio Roger |
| Marcação de comparecimento na agenda e correção do painel | #9 | #38 | Antonio Roger |
| Relatório de comparecimento | #10 | #39 | Antonio Roger |
| Categorias e variações de serviço | #11 | #33 | Polyana Moraes |
| Fotos e descrição rica das opções de corte | #12 | #36 | Polyana Moraes |
| Preço e duração por profissional | #13 | #37 | Polyana Moraes |
| Regras de fidelidade por estabelecimento | #16 | #40 | Antonio Roger |
| Carteira e extrato de pontos | #17 | #41 | Antonio Roger |
| Relatório final da AP2 | — | — | Polyana Moraes |

As funcionalidades estão descritas nas seções 4.10 a 4.15.

### 20.3 Métricas medidas

Medidas em 30/11/2026, com a `main` em `a5a8f8d`:

| Meta da disciplina | Medido | Atingida |
| --- | --- | --- |
| 100 mil linhas novas | 29.535 (`cloc --diff`, 29,5% da meta) | Não |
| Duplicação ≤ 5% no código novo | 4,61% (`jscpd`) | Sim |
| 80% dos commits com `Agent:`/`Spec:` | 98,3% | Sim |
| 2 dias por semana com commit e mediana < 400 linhas | 4 dias (3 + 1); mediana 146 | Só na primeira semana |
| Sessão salva em todo dia com commit de agente | 27, 28, 29 e 30/11 | Sim |
| ≥ 30% dos commits para cada integrante | Antonio 70,3% / Polyana 29,7% | Não (faltou 1 commit) |
| CI verde no último commit e em 80% dos builds | Último verde; 86,7% | Sim |
| 100% dos merges por PR aprovado | 89,9% (30 commits diretos em 27 e 28/11) | Não |
| Zero segredos e alertas críticos | 0 vazamentos (gitleaks), 0 críticas (`npm audit`) | Sim |
| Produção no ar | HTTP 200, commit publicado = topo da `main` | Sim |
| Diff coverage ≥ 70% | Passou nos 12 PRs mergeados | Por PR, sim |

Custo das sessões: 536,8 milhões de tokens em 9 conversas com o Claude Opus
5.5 (98,6% lidos do cache), o equivalente a US$ 174,64–191,21 em preço de API.

### 20.4 Pendências e riscos

- **16 issues abertas**, entre elas a vitrine de opções de corte para o
  cliente (#14), recompensas e resgate (#18), telas de fidelidade e níveis
  (#19), indicação (#20–#22), reserva para eventos (#23, #24), notificações
  dos novos eventos (#25), ferramentas MCP novas (#26), testes E2E (#27) e a
  proteção da `main` (#7). A lista com os motivos está na seção 2.3 do
  relatório.
- A `main` ainda não tem proteção de branch.
- O backup do deploy não inclui o volume das fotos e não tem retenção.
- O bônus por variação pode ser publicado, mas só credita quando a reserva
  passar a gravar a variação (#14).
- Estorno de pontos depois da expiração deixa saldo negativo.
- Migrations com `out-of-order` ligado (seção 7).
- 4 vulnerabilidades altas e 16 moderadas no `npm audit` do frontend.

### 20.5 Fluxo de trabalho com IA

Cada issue foi implementada numa branch própria com o Claude Code: SPEC
primeiro, commits pequenos com testes e os trailers `Agent:`/`Spec:`, sessão
salva em `prompts/sessoes/` ao fim de cada dia e PR revisado pela outra
pessoa da dupla. As skills `/ap2-issue` e `/ap2-sessao` do Claude Code,
instaladas na máquina de cada integrante, automatizam esse fluxo.
