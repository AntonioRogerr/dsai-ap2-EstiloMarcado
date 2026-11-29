package br.ufpa.dsai.estilomarcado.comparecimento;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Instant;
import java.util.List;

import org.hamcrest.Matchers;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.ResultActions;

import br.ufpa.dsai.estilomarcado.autenticacao.model.Usuario;

/**
 * Atendimento passado sem registro fica pendente de registro, nao realizado.
 * Agenda do Centro na segunda: Ana 09:00 (realizado), Ana 10:00, Bruno 10:00
 * (confirmado), Ana 10:30 (cancelado) e Ana 14:00. O relogio fica em 11:00.
 */
class PendentesDeRegistroTest extends CenarioDeComparecimento {

    private static final String DIA = "2026-10-05";

    private Equipe centro;
    private long realizado;
    private long anaDez;
    private long brunoDez;
    private long cancelado;
    private long tarde;

    @BeforeEach
    void montarAgenda() throws Exception {
        centro = equipe("Centro");
        realizado = reserva(cliente("Alice"), centro, centro.ana(), SEGUNDA.atTime(9, 0));
        anaDez = reserva(cliente("Joana"), centro, centro.ana(), SEGUNDA.atTime(10, 0));
        brunoDez = reserva(cliente("Pedro"), centro, centro.bruno(), SEGUNDA.atTime(10, 0));
        cancelado = reserva(cliente("Rita"), centro, centro.ana(), SEGUNDA.atTime(10, 30));
        tarde = reserva(cliente("Maria"), centro, centro.ana(), SEGUNDA.atTime(14, 0));
        como(centro.recepcao(), post("/api/agendamentos/{id}/confirmacoes", brunoDez)).andExpect(status().isOk());
        como(centro.recepcao(), post("/api/agendamentos/{id}/cancelamentos", cancelado)).andExpect(status().isOk());
        chegarEm(SEGUNDA.atTime(9, 40));
        registrar(centro.recepcao(), realizado, "REALIZADO").andExpect(status().isOk());
        chegarEm(SEGUNDA.atTime(11, 0));
    }

    @Test
    void filialListaSoOsEmAbertoQueJaComecaramEmOrdemDeInicio() throws Exception {
        assertEquals(List.of(anaDez, brunoDez), ids(pendentesDaFilial(centro.recepcao(), centro, DIA, DIA, null)));
        pendentesDaFilial(centro.admin(), centro, DIA, DIA, null)
                .andExpect(jsonPath("$[*].pendenteRegistro", Matchers.everyItem(Matchers.is(true))))
                .andExpect(jsonPath("$[1].status").value("CONFIRMADO"))
                .andExpect(jsonPath("$[0].clienteId").isNumber());
    }

    @Test
    void filtraPorProfissional() throws Exception {
        assertEquals(List.of(brunoDez), ids(pendentesDaFilial(centro.recepcao(), centro, DIA, DIA,
                centro.bruno().getId())));
    }

    @Test
    void profissionalVeSoOsPendentesDaPropriaAgenda() throws Exception {
        assertEquals(List.of(anaDez), ids(como(centro.contaAna(), get("/api/painel/comparecimentos/pendentes")
                .param("de", DIA).param("ate", DIA)).andExpect(status().isOk())));
    }

    @Test
    void registrarTiraDaListaDePendentes() throws Exception {
        registrar(centro.contaAna(), anaDez, "NAO_COMPARECEU").andExpect(status().isOk());
        assertEquals(List.of(brunoDez), ids(pendentesDaFilial(centro.recepcao(), centro, DIA, DIA, null)));
    }

    @Test
    void periodoSemAtendimentosPassadosDevolveListaVazia() throws Exception {
        assertEquals(List.of(), ids(pendentesDaFilial(centro.recepcao(), centro, "2026-10-06", "2026-10-31", null)));
        RELOGIO.reiniciar();
        assertEquals(List.of(), ids(pendentesDaFilial(centro.recepcao(), centro, DIA, DIA, null)));
    }

    @Test
    void agendaDoProfissionalMarcaQuemEstaPendente() throws Exception {
        como(centro.contaAna(), get("/api/painel/agenda").param("data", DIA))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.id == " + realizado + ")].pendenteRegistro").value(false))
                .andExpect(jsonPath("$[?(@.id == " + realizado + ")].status").value("REALIZADO"))
                .andExpect(jsonPath("$[?(@.id == " + anaDez + ")].pendenteRegistro").value(true))
                .andExpect(jsonPath("$[?(@.id == " + cancelado + ")].pendenteRegistro").value(false))
                .andExpect(jsonPath("$[?(@.id == " + tarde + ")].pendenteRegistro").value(false));
    }

    @Test
    void detalheEListagemDaFilialTrazemOPendente() throws Exception {
        como(centro.recepcao(), get("/api/agendamentos/{id}", anaDez))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.pendenteRegistro").value(true))
                .andExpect(jsonPath("$.status").value("AGENDADO"));
        como(centro.recepcao(), get("/api/unidades/{u}/agendamentos", centro.unidade().getId())
                .param("de", DIA).param("ate", DIA).param("status", "REALIZADO"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].id").value(realizado))
                .andExpect(jsonPath("$[0].registradoEm").value("2026-10-05T12:40:00Z"));
    }

    @Test
    void usaOFusoDaReservaParaSaberSeJaComecou() throws Exception {
        RELOGIO.reiniciar();
        Equipe manaus = equipe("Manaus");
        jdbc.update("update unidade set fuso_horario='America/Manaus' where id=?", manaus.unidade().getId());
        long id = reserva(cliente("Lia"), manaus, manaus.ana(), SEGUNDA.atTime(10, 0));
        RELOGIO.irPara(Instant.parse("2026-10-05T13:59:00Z"));
        assertEquals(List.of(), ids(pendentesDaFilial(manaus.recepcao(), manaus, DIA, DIA, null)));
        RELOGIO.irPara(Instant.parse("2026-10-05T14:00:00Z"));
        assertEquals(List.of(id), ids(pendentesDaFilial(manaus.recepcao(), manaus, DIA, DIA, null)));
    }

    @Test
    void outraFilialNaoApareceENaoEAcessivel() throws Exception {
        RELOGIO.reiniciar();
        Equipe norte = equipe("Norte");
        long doNorte = reserva(cliente("Lia"), norte, norte.ana(), SEGUNDA.atTime(10, 0));
        chegarEm(SEGUNDA.atTime(11, 0));
        assertFalse(ids(pendentesDaFilial(centro.recepcao(), centro, DIA, DIA, null)).contains(doNorte));
        pendentesDaFilial(centro.recepcao(), norte, DIA, DIA, null).andExpect(status().isNotFound());
        assertEquals(List.of(doNorte), ids(pendentesDaFilial(norte.admin(), norte, DIA, DIA, null)));
        assertEquals(List.of(doNorte), ids(como(norte.contaAna(), get("/api/painel/comparecimentos/pendentes")
                .param("de", DIA).param("ate", DIA))));
    }

    @Test
    void soAEquipeDaFilialConsultaOsPendentesDaFilial() throws Exception {
        pendentesDaFilial(cliente("Outra"), centro, DIA, DIA, null).andExpect(status().isForbidden());
        pendentesDaFilial(centro.contaAna(), centro, DIA, DIA, null).andExpect(status().isForbidden());
        mvc.perform(get("/api/unidades/{u}/comparecimentos/pendentes", centro.unidade().getId())
                .param("de", DIA).param("ate", DIA)).andExpect(status().isUnauthorized());
    }

    @Test
    void soProfissionalConsultaOsPendentesDoPainel() throws Exception {
        for (Usuario quem : new Usuario[] {centro.recepcao(), centro.admin(), cliente("Outra")}) {
            como(quem, get("/api/painel/comparecimentos/pendentes").param("de", DIA).param("ate", DIA))
                    .andExpect(status().isForbidden());
        }
    }

    @Test
    void recusaPeriodoInvalido() throws Exception {
        pendentesDaFilial(centro.recepcao(), centro, "2026-10-06", DIA, null).andExpect(status().isBadRequest());
        pendentesDaFilial(centro.recepcao(), centro, "2026-10-01", "2026-11-01", null).andExpect(status().isBadRequest());
        pendentesDaFilial(centro.recepcao(), centro, "2026-10-01", "2026-10-31", null).andExpect(status().isOk());
        como(centro.contaAna(), get("/api/painel/comparecimentos/pendentes").param("de", DIA))
                .andExpect(status().isBadRequest());
    }

    private ResultActions pendentesDaFilial(Usuario quem, Equipe equipe, String de, String ate, Long profissionalId)
            throws Exception {
        var consulta = get("/api/unidades/{u}/comparecimentos/pendentes", equipe.unidade().getId())
                .param("de", de).param("ate", ate);
        if (profissionalId != null) {
            consulta.param("profissionalId", profissionalId.toString());
        }
        return como(quem, consulta);
    }

    private static List<Long> ids(ResultActions resposta) throws Exception {
        List<Number> ids = campo(resposta.andExpect(status().isOk()).andReturn(), "$[*].id");
        return ids.stream().map(Number::longValue).toList();
    }
}
