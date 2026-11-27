# Entrevista com os autores da AP1 e investigação de uso (novembro de 2026)

Registro das respostas de Samuel Santos e Renan Vieira, autores da AP1 do
Estilo Marcado, e das evidências levantadas no repositório para cada uma delas.
Todas as issues do backlog (#4 a #29) derivam destas respostas; a tabela
[Origem do backlog](#origem-do-backlog) mostra a ligação.

Especificação: [`SPEC/2026-11-27-entrevista-e-investigacao-de-uso.md`](../SPEC/2026-11-27-entrevista-e-investigacao-de-uso.md).

## Entrevista

Transcrição sem alteração das respostas registradas na issue #3.

**1. O sistema é usado por algum salão ou barbearia? Por quem e com que frequência?**
> Não é utilizado por nenhum cliente ou estabelecimento real ainda.

**2. Quais problemas ou limitações vocês já conhecem? Conseguem dar exemplos?**
> O problema que motivou o projeto foi controlar horários por mensagens e anotações. Por exemplo, duas pessoas da recepção podem oferecer o mesmo horário do mesmo barbeiro. O sistema já protege a agenda contra esse tipo de sobreposição.
>
> O painel considera realizado um agendamento passado que não foi cancelado. Se o cliente faltar, a reserva pode aparecer como realizada. Isso afeta qualquer relatório de comparecimento ou recompensa por visita.
>
> Os horários começam em intervalos de 15 minutos e podem ser consultados até 60 dias à frente. O modelo atual vincula cada reserva a um serviço e um profissional. Um salão que precise marcar cabelo e maquiagem para três pessoas no mesmo horário teria de organizar reservas individuais.

**3. Existe alguma funcionalidade de fidelidade, indicação ou outra forma de gamificação já em uso?**
> Não, o sistema não oferece fidelidades, cupons, funcionalidades de gamificação, pontuações, recompensas ou benefícios por indicações para os clientes diretos ou indiretos que utilizam o sistema.

**4. Entre fidelidade, indicação, opções de corte e reserva para eventos, o que deveria ser priorizado? Por quê?**
> 1 - opções de corte · 2 - fidelidade · 3 - indicação · 4 - reserva para eventos
>
> A diversificação de várias opções de cortes com descrições, preços, durações e profissionais habilitados ajudam a melhorar e atrair mais clientes e indicações. A fidelidade pode incentivar o retorno, porém é preciso registrar se o atendimento realmente foi realizado. A indicação pode ajudar a conquistar novos clientes, mas depende de definir como vincular o novo cliente a quem indicou e em que momento liberar o benefício. Já a reserva para eventos exige mudanças mais amplas na agenda se envolver grupos, pacotes ou vários profissionais em paralelo, e isso depende da demanda dos estabelecimentos.

**5. Há algo que devemos preservar ou evitar alterar?**
> A simplicidade de marcar um horário e a confiabilidade da agenda. Vale preservar a sequência de escolha de serviço, profissional e horário, o cálculo de disponibilidade com jornadas, folgas e bloqueios, e a proteção contra reservas simultâneas. Também é importante manter as permissões por perfil e filial e os dados acordados na reserva. Por exemplo, se um corte mudar de preço ou duração no catálogo, as reservas já feitas devem manter as condições originais.

## Investigação de uso

Levantamento feito em 27/11/2026 sobre o último commit da AP1 (`6d92a36`), com
o ambiente local de `docker compose up --build` e o `.env` criado a partir de
`.env.example`.

### Uso real (resposta 1): nenhum

Logo depois das migrations, antes de rodar a seed, as tabelas principais estão
vazias:

```text
$ docker compose exec -T postgres psql -c "select (select count(*) from estabelecimento) estab, ..."
 estab | unid | prof | serv | cli | atend | usu
-------+------+------+------+-----+-------+-----
     0 |    0 |    0 |    0 |   0 |     0 |   0
```

Os únicos dados disponíveis vêm de `scripts/seed.sql` (`scripts/seed.ps1` no
Windows): IDs a partir de 1000 e contas fictícias `@estilomarcado.dev`. A
produção da AP1 (`https://estilomarcado.samuelsantos.qzz.io`) responde, mas é
mantida pelos autores e não temos acesso aos dados dela; vale a resposta deles
de que nenhum estabelecimento real usa o sistema. Sem dados de uso para medir
demanda, as prioridades seguem a resposta 4.

### Gamificação (resposta 3): não existe

```text
$ grep -il -E "ponto|cupom|recompensa|indicac|fidelidade" src/backend/src/main/resources/db/migration/*
(nenhuma ocorrência)
```

Nenhuma das migrations V1 a V18 cria tabela de pontos, cupons, recompensas,
fidelidade ou indicação. A mesma busca em `src/backend/src/main/java` e
`src/frontend/src` também não encontra nada.

### Falta contada como realizada (resposta 2): confirmado

`AtendimentoStatus` tem apenas três estados:

```java
public enum AtendimentoStatus {
    AGENDADO,
    CONFIRMADO,
    CANCELADO
}
```

Em `src/backend/src/main/java/br/ufpa/dsai/estilomarcado/agendamento/AgendamentoService.java`,
linha 302, o painel calcula os atendimentos realizados assim:

```java
long realizados = itens.stream().filter(item -> !item.cancelado() && !item.futuro()).count();
```

Todo atendimento passado que não foi cancelado entra como realizado, inclusive
quando o cliente faltou. Não há como registrar comparecimento ou falta, e
qualquer recompensa por visita precisa dessa informação antes (#8, #9, #10).

### Proteção contra reservas simultâneas (resposta 2): já existe

A proteção fica no próprio banco. `V12__agendamentos.sql` cria
`ex_atendimento_ocupacao` e `V17__mcp_pre_reserva_e_ocupacao.sql` cria
`ex_agenda_ocupacao`, duas restrições `EXCLUDE USING gist` que impedem dois
intervalos ativos sobrepostos para o mesmo profissional:

```sql
-- V17__mcp_pre_reserva_e_ocupacao.sql
EXCLUDE USING gist (
    profissional_id WITH =,
    tsrange(inicio, inicio + (duracao_minutos + intervalo_minutos) * interval '1 minute', '[)') WITH &&
) WHERE (ativa);
```

Tentativa de gravar uma cópia do atendimento 1000 da seed (Ana Souza,
28/11/2026 às 09:00), dentro de uma transação desfeita com `ROLLBACK`:

```text
ERROR:  conflicting key value violates exclusion constraint "ex_agenda_ocupacao"
DETAIL:  Key (profissional_id, tsrange(...))=(1000, ["2026-11-28 09:00:00","2026-11-28 09:40:00"))
         conflicts with existing key (...)=(1000, ["2026-11-28 09:00:00","2026-11-28 09:40:00")).
```

O motor de horários oferece inícios em intervalos de 15 minutos:

```text
$ curl "http://localhost:8080/api/unidades/1000/servicos/1000/horarios?data=2026-11-30&profissionalId=1000"
{"horarios":[{"inicio":"2026-11-30T09:00:00",...},{"inicio":"2026-11-30T09:15:00",...}, ...]}
```

A suíte do backend da AP1 passa inteira (139 testes, incluindo
`MotorDisponibilidadeIntegrationTest` e `DisponibilidadeIntegrationTest`). Esse
comportamento deve ser mantido e ganha testes de regressão na #28.

### Condições acordadas na reserva (resposta 5): já gravadas

`src/backend/src/main/java/br/ufpa/dsai/estilomarcado/agendamento/model/Atendimento.java`
guarda uma cópia das condições no momento da reserva:

| Campo | Linha |
|---|---|
| `duracaoMinutos` | 49 |
| `servicoNome` | 59 |
| `precoAcordado` | 62 |

Mudar preço ou duração no catálogo não altera reservas já feitas. O teste
`AgendamentoIntegrationTest.conflitoCancelamentoEReagendamentoPreservamSnapshot`
cobre isso: muda o serviço para R$ 99,00 e 60 minutos, reagenda a reserva e
confirma que ela mantém R$ 50,00 e a duração original. O mesmo teste confirma
que a segunda reserva no mesmo horário recebe `HORARIO_INDISPONIVEL`. Isso
precisa continuar valendo quando o preço passar a depender do profissional (#13) e
quando houver resgate de recompensas (#18).

### Uma reserva, um serviço e um profissional (resposta 2): confirmado

Cada `Atendimento` referencia um único profissional e um único serviço
(`Atendimento.java`, linhas 33 a 38, `@ManyToOne` obrigatórios). Marcar
cabelo e maquiagem para três pessoas no mesmo horário exige hoje três ou mais
reservas independentes, sem vínculo entre elas (#23, #24).

## Prioridades definidas pelos autores da AP1

1. Opções de corte, com descrições, preços, durações e profissionais
   habilitados (#11 a #15).
2. Fidelidade, que depende de registrar se o atendimento foi realizado (#8 e
   #16 a #19).
3. Indicação, que depende de definir o vínculo entre quem indica e quem é
   indicado e o momento do benefício (#20 a #22).
4. Reserva para eventos, que exige mudanças amplas na agenda e depende da
   demanda dos estabelecimentos (#23, #24).

## Origem do backlog

| Resposta | O que gerou |
|---|---|
| 1. Sem uso real | Investigação de uso registrada em #3; não há dados reais para medir, então as prioridades seguem a resposta 4 |
| 2. Sobreposição já resolvida | Preservar a proteção existente: testes de regressão do núcleo da agenda (#28) |
| 2. Falta aparece como realizada | Comparecimento: status REALIZADO/NAO_COMPARECEU (#8), correção do painel (#9), relatório de comparecimento (#10) |
| 2. Uma reserva = um serviço e um profissional | Reserva para eventos (#23 backend, #24 frontend) |
| 3. Nenhuma gamificação | Fidelidade (#16 a #19), indicação (#20 a #22), notificações (#25) |
| 4. Prioridade 1: opções de corte | Categorias e variações (#11), fotos (#12), preço/duração por profissional habilitado (#13), vitrine (#14), gestão pelo admin (#15) |
| 4. Fidelidade depende do atendimento realizado | Comparecimento (#8) vem antes da fidelidade (#16 a #19) |
| 4. Indicação: vínculo e momento do benefício | Código e vínculo (#20), benefício no 1º atendimento realizado e antifraude (#21), telas (#22) |
| 4. Eventos: mudança ampla, por último | #23 e #24 no fim do cronograma |
| 5. O que preservar | Seção "Não pode quebrar" nas issues que tocam a agenda; snapshot de preço/duração (#13, #18); testes de regressão (#28) e E2E (#27) |
