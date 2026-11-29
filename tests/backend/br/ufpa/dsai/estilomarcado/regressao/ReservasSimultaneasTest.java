package br.ufpa.dsai.estilomarcado.regressao;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.MvcResult;

import br.ufpa.dsai.estilomarcado.autenticacao.model.PerfilUsuario;
import br.ufpa.dsai.estilomarcado.autenticacao.model.Usuario;
import br.ufpa.dsai.estilomarcado.catalogo.model.Servico;

/**
 * Protecao contra reservas simultaneas: varias requisicoes soltas ao mesmo
 * tempo para o mesmo profissional e horarios que se sobrepoem resultam em uma
 * so reserva, sem deixar cliente, evento ou chave de idempotencia orfaos.
 */
class ReservasSimultaneasTest extends CenarioDeAgenda {

    private static final int CONCORRENTES = 8;

    private Equipe centro;
    private final List<Usuario> clientes = new ArrayList<>();

    @BeforeEach
    void cenario() {
        centro = equipe("Centro");
        clientes.clear();
        for (int i = 0; i < CONCORRENTES; i++) {
            clientes.add(cliente("Cliente " + i));
        }
    }

    @Test
    void intervaloDeOutroServicoTambemEntraNaDisputa() throws Exception {
        Servico barba = servico(centro.unidade(), "Barba", 20, 15, centro.ana());
        List<Integer> respostas = Largada.disputar(CONCORRENTES, i -> status(i % 2 == 0
                ? reservar(clientes.get(i), centro, barba, centro.ana(), SEGUNDA.atTime(9, 0), UUID.randomUUID())
                        .andReturn()
                : reservar(clientes.get(i), centro, centro.ana(), SEGUNDA.atTime(9, 30)).andReturn()));
        assertEquals(1, respostas.stream().filter(s -> s == 201).count(), respostas.toString());
        assertSemOrfaos(1);
    }

    @Test
    void cancelamentoENovaReservaSimultaneosNuncaDeixamDuasAtivas() throws Exception {
        for (int rodada = 0; rodada < 3; rodada++) {
            LocalDateTime inicio = SEGUNDA.plusDays(2).atTime(9, 0).plusHours(rodada);
            Usuario dono = clientes.get(0);
            long reserva = id(reservar(dono, centro, centro.ana(), inicio).andReturn());
            List<Integer> respostas = Largada.disputar(4, i -> i == 0
                    ? status(como(dono, post("/api/agendamentos/{id}/cancelamentos", reserva)).andReturn())
                    : status(reservar(clientes.get(i), centro, centro.ana(), inicio).andReturn()));
            assertEquals(200, respostas.getFirst());
            assertTrue(respostas.subList(1, 4).stream().filter(s -> s == 201).count() <= 1, respostas.toString());
            assertTrue(contar("select count(*) from agenda_ocupacao o join atendimento a on a.id=o.origem_id"
                    + " where o.ativa and a.inicio=?", inicio) <= 1);
        }
    }

    @Test
    void variosClientesNoMesmoHorarioReservamUmaVezPorRodada() throws Exception {
        for (int rodada = 0; rodada < 3; rodada++) {
            LocalDateTime inicio = SEGUNDA.atTime(9, 0).plusHours(rodada);
            List<Integer> respostas = Largada.disputar(CONCORRENTES, i -> status(reservar(clientes.get(i), centro,
                    centro.ana(), inicio).andReturn()));
            assertEquals(1, respostas.stream().filter(s -> s == 201).count(), respostas.toString());
            assertTrue(respostas.stream().allMatch(s -> s == 201 || s == 409), respostas.toString());
            assertEquals(rodada + 1, contar("select count(*) from atendimento"));
        }
        assertSemOrfaos(3);
    }

    @Test
    void horariosQueSeSobrepoemDisputamAMesmaOcupacao() throws Exception {
        List<Integer> respostas = Largada.disputar(CONCORRENTES, i -> status(reservar(clientes.get(i), centro,
                centro.ana(), SEGUNDA.atTime(10, 0).plusMinutes(i % 2 == 0 ? 0 : 15)).andReturn()));
        assertEquals(1, respostas.stream().filter(s -> s == 201).count(), respostas.toString());
        assertSemOrfaos(1);
    }

    @Test
    void cadaProfissionalRecebeUmaReservaNoMesmoHorario() throws Exception {
        List<Integer> respostas = Largada.disputar(CONCORRENTES, i -> status(reservar(clientes.get(i), centro,
                i % 2 == 0 ? centro.ana() : centro.bruno(), SEGUNDA.atTime(15, 0)).andReturn()));
        assertEquals(2, respostas.stream().filter(s -> s == 201).count(), respostas.toString());
        assertEquals(1, contar("select count(*) from atendimento where profissional_id=?", centro.ana().getId()));
        assertEquals(1, contar("select count(*) from atendimento where profissional_id=?", centro.bruno().getId()));
        assertSemOrfaos(2);
    }

    @Test
    void horariosVizinhosDoMesmoProfissionalSaoTodosAceitos() throws Exception {
        List<Integer> respostas = Largada.disputar(CONCORRENTES, i -> status(reservar(clientes.get(i), centro,
                centro.ana(), SEGUNDA.atTime(14, 0).plusMinutes(30L * i)).andReturn()));
        assertEquals(List.of(201, 201, 201, 201, 201, 201, 201, 201), respostas);
        assertSemOrfaos(CONCORRENTES);
    }

    @Test
    void filiaisDiferentesNaoSeBloqueiam() throws Exception {
        Equipe norte = equipe("Norte");
        List<Integer> respostas = Largada.disputar(CONCORRENTES, i -> status(reservar(clientes.get(i),
                i % 2 == 0 ? centro : norte, i % 2 == 0 ? centro.ana() : norte.ana(),
                SEGUNDA.atTime(9, 30)).andReturn()));
        assertEquals(2, respostas.stream().filter(s -> s == 201).count(), respostas.toString());
        assertSemOrfaos(2);
    }

    @Test
    void duasRecepcionistasNaoOferecemOMesmoHorarioDoMesmoProfissional() throws Exception {
        Usuario outraRecepcao = conta(PerfilUsuario.RECEPCAO, centro.unidade(), null);
        List<Usuario> balcao = List.of(centro.recepcao(), outraRecepcao, centro.admin());
        for (int rodada = 0; rodada < 3; rodada++) {
            LocalDateTime inicio = SEGUNDA.plusDays(1).atTime(9, 0).plusMinutes(45L * rodada);
            List<Integer> respostas = Largada.disputar(6, i -> status(reservar(balcao.get(i % 3), centro, centro.bruno(),
                    inicio).andReturn()));
            assertEquals(1, respostas.stream().filter(s -> s == 201).count(), respostas.toString());
        }
        assertEquals(3, contar("select count(*) from atendimento"));
        assertEquals(3, contar("select count(*) from cliente"));
    }

    @Test
    void confirmarECancelarJuntosTerminamSempreCancelado() throws Exception {
        Usuario dono = clientes.get(1);
        for (int hora = 14; hora < 17; hora++) {
            long reserva = id(reservar(dono, centro, centro.bruno(), SEGUNDA.plusDays(3).atTime(hora, 0)).andReturn());
            List<Integer> respostas = Largada.disputar(2, i -> status(i == 0
                    ? como(centro.recepcao(), post("/api/agendamentos/{id}/confirmacoes", reserva)).andReturn()
                    : como(dono, post("/api/agendamentos/{id}/cancelamentos", reserva)).andReturn()));
            assertEquals(200, respostas.get(1), respostas.toString());
            assertTrue(List.of(200, 409).contains(respostas.get(0)), respostas.toString());
            assertEquals("CANCELADO", jdbc.queryForObject("select status from atendimento where id=?",
                    String.class, reserva));
            assertEquals(1, contar("select count(*) from agendamento_evento where atendimento_id=? and tipo="
                    + "'CANCELAMENTO'", reserva));
        }
        assertEquals(0, contar("select count(*) from agenda_ocupacao where ativa"));
    }

    @Test
    void reagendarECancelarJuntosLiberamOsDoisHorarios() throws Exception {
        Usuario dono = clientes.get(2);
        LocalDateTime origem = SEGUNDA.plusDays(4).atTime(9, 0);
        LocalDateTime destino = origem.plusHours(7);
        long reserva = id(reservar(dono, centro, centro.ana(), origem).andReturn());
        List<Integer> respostas = Largada.disputar(2, i -> status(i == 0
                ? como(dono, patch("/api/agendamentos/{id}/reagendamento", reserva),
                        "{\"inicio\":\"" + destino + "\"}").andReturn()
                : como(dono, post("/api/agendamentos/{id}/cancelamentos", reserva)).andReturn()));
        assertEquals(200, respostas.get(1), respostas.toString());
        assertEquals("CANCELADO", jdbc.queryForObject("select status from atendimento where id=?", String.class,
                reserva));
        assertEquals(201, status(reservar(clientes.get(3), centro, centro.ana(), origem).andReturn()));
        assertEquals(201, status(reservar(clientes.get(4), centro, centro.ana(), destino).andReturn()));
    }

    @Test
    void mesmaChaveEnviadaEmParaleloCriaUmAtendimento() throws Exception {
        UUID chave = UUID.randomUUID();
        Usuario joana = clientes.getFirst();
        List<Long> ids = java.util.Collections.synchronizedList(new ArrayList<>());
        List<Integer> respostas = Largada.disputar(CONCORRENTES, i -> {
            MvcResult resultado = reservar(joana, centro, centro.corte(), centro.ana(), SEGUNDA.atTime(16, 0), chave)
                    .andReturn();
            if (status(resultado) == 201) {
                ids.add(id(resultado));
            }
            return status(resultado);
        });
        assertEquals(List.of(201, 201, 201, 201, 201, 201, 201, 201), respostas);
        assertEquals(1, ids.stream().distinct().count(), ids.toString());
        assertSemOrfaos(1);
    }

    private static int status(MvcResult resultado) {
        return resultado.getResponse().getStatus();
    }

    /** Cada atendimento tem exatamente uma ocupacao ativa, um evento de criacao e uma chave. */
    private void assertSemOrfaos(int atendimentos) {
        assertEquals(atendimentos, contar("select count(*) from atendimento"));
        assertEquals(atendimentos, contar("select count(*) from agenda_ocupacao where ativa"));
        assertEquals(atendimentos, contar("select count(*) from agendamento_evento where tipo='CRIACAO'"));
        assertEquals(atendimentos, contar("select count(*) from agendamento_idempotencia"));
        assertEquals(0, contar("select count(*) from agendamento_idempotencia where atendimento_id is null"));
        assertEquals(contar("select count(distinct cliente_id) from atendimento"), contar("select count(*) from cliente"));
    }
}
