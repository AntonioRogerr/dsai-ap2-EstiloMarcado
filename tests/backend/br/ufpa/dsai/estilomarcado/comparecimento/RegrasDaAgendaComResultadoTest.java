package br.ufpa.dsai.estilomarcado.comparecimento;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.LocalDateTime;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

/**
 * Jornadas, folgas, feriados, bloqueios e afastamentos com um atendimento
 * registrado no mesmo dia. So reservas que ainda vao comecar contam como
 * conflito: o atendimento da Ana as 10:00, ja registrado as 10:05, nunca
 * impede a mudanca; a reserva das 11:00, ainda por vir, impede.
 */
class RegrasDaAgendaComResultadoTest extends CenarioDeComparecimento {

    private static final LocalDateTime DEZ_HORAS = SEGUNDA.atTime(10, 0);

    private Equipe centro;
    private long registrado;
    private long futura;

    @BeforeEach
    void dia() throws Exception {
        centro = equipe("Centro");
        registrado = reserva(cliente("Pedro"), centro, centro.ana(), DEZ_HORAS);
        futura = reserva(cliente("Joana"), centro, centro.ana(), SEGUNDA.atTime(11, 0));
        chegarEm(DEZ_HORAS.plusMinutes(5));
    }

    @ParameterizedTest(name = "folga com atendimento {0} no dia")
    @ValueSource(strings = {"REALIZADO", "NAO_COMPARECEU"})
    void folgaSoConflitaComAReservaQueAindaVaiComecar(String resultado) throws Exception {
        registrar(centro.recepcao(), registrado, resultado).andExpect(status().isOk());
        String folga = "{\"data\":\"" + SEGUNDA + "\",\"tipo\":\"FOLGA\"}";
        assertEquals(List.of(futura), conflitos(como(centro.contaAna(), post("/api/profissionais/me/excecoes"), folga)));
        cancelarAFutura();
        como(centro.contaAna(), post("/api/profissionais/me/excecoes"), folga).andExpect(status().is2xxSuccessful());
        assertRegistradoIntacto(resultado);
        assertEquals(List.of(), inicios(centro, centro.corte(), SEGUNDA, centro.ana()));
    }

    @Test
    void feriadoSoConflitaComAReservaQueAindaVaiComecar() throws Exception {
        registrar(centro.recepcao(), registrado, "REALIZADO").andExpect(status().isOk());
        String feriado = "{\"data\":\"" + SEGUNDA + "\",\"nome\":\"Feriado municipal\"}";
        assertEquals(List.of(futura), conflitos(como(centro.admin(), filial("/feriados"), feriado)));
        cancelarAFutura();
        como(centro.admin(), filial("/feriados"), feriado).andExpect(status().is2xxSuccessful());
        assertRegistradoIntacto("REALIZADO");
    }

    @Test
    void bloqueioDaFilialSoConflitaComAReservaQueAindaVaiComecar() throws Exception {
        registrar(centro.recepcao(), registrado, "NAO_COMPARECEU").andExpect(status().isOk());
        assertEquals(List.of(futura), conflitos(como(centro.admin(), filial("/bloqueios"),
                bloqueio("10:00", "12:00"))));
        como(centro.admin(), filial("/bloqueios"), bloqueio("13:00", "14:00")).andExpect(status().is2xxSuccessful());
        assertRegistradoIntacto("NAO_COMPARECEU");
    }

    @Test
    void bloqueioDoProprioProfissionalNoDiaInteiroSoConflitaComAFutura() throws Exception {
        registrar(centro.contaAna(), registrado, "REALIZADO").andExpect(status().isOk());
        String diaInteiro = "{\"data\":\"" + SEGUNDA + "\",\"diaInteiro\":true}";
        assertEquals(List.of(futura), conflitos(como(centro.contaAna(), post("/api/profissionais/me/bloqueios"),
                diaInteiro)));
        cancelarAFutura();
        como(centro.contaAna(), post("/api/profissionais/me/bloqueios"), diaInteiro)
                .andExpect(status().is2xxSuccessful());
        assertRegistradoIntacto("REALIZADO");
    }

    @Test
    void jornadaRegravadaSemASegundaSoConflitaComAFutura() throws Exception {
        registrar(centro.recepcao(), registrado, "REALIZADO").andExpect(status().isOk());
        String semSegunda = "{\"intervalos\":[{\"diaSemana\":2,\"horaInicio\":\"09:00\",\"horaFim\":\"12:00\"}]}";
        assertEquals(List.of(futura), conflitos(como(centro.admin(), put("/api/unidades/{u}/profissionais/{p}/jornada",
                centro.unidade().getId(), centro.ana().getId()), semSegunda)));
        cancelarAFutura();
        como(centro.admin(), put("/api/unidades/{u}/profissionais/{p}/jornada", centro.unidade().getId(),
                centro.ana().getId()), semSegunda).andExpect(status().isOk());
        assertRegistradoIntacto("REALIZADO");
    }

    @Test
    void afastamentoSoConflitaComAFutura() throws Exception {
        registrar(centro.recepcao(), registrado, "NAO_COMPARECEU").andExpect(status().isOk());
        String ferias = "{\"dataInicio\":\"" + SEGUNDA + "\",\"dataFim\":\"" + SEGUNDA.plusDays(2)
                + "\",\"tipo\":\"FERIAS\"}";
        assertEquals(List.of(futura), conflitos(como(centro.admin(), post("/api/unidades/{u}/profissionais/{p}/afastamentos",
                centro.unidade().getId(), centro.ana().getId()), ferias)));
        cancelarAFutura();
        como(centro.admin(), post("/api/unidades/{u}/profissionais/{p}/afastamentos", centro.unidade().getId(),
                centro.ana().getId()), ferias).andExpect(status().is2xxSuccessful());
        assertRegistradoIntacto("NAO_COMPARECEU");
    }

    @Test
    void pendenteDeRegistroTambemNaoImpedeMudancaNoDia() throws Exception {
        cancelarAFutura();
        como(centro.contaAna(), post("/api/profissionais/me/excecoes"),
                "{\"data\":\"" + SEGUNDA + "\",\"tipo\":\"FOLGA\"}").andExpect(status().is2xxSuccessful());
        registrar(centro.recepcao(), registrado, "REALIZADO").andExpect(status().isOk());
        assertRegistradoIntacto("REALIZADO");
    }

    private void cancelarAFutura() throws Exception {
        como(centro.recepcao(), post("/api/agendamentos/{id}/cancelamentos", futura)).andExpect(status().isOk());
    }

    private void assertRegistradoIntacto(String resultado) {
        assertEquals(resultado, statusGravado(registrado));
        assertEquals(DEZ_HORAS, jdbc.queryForObject("select inicio from atendimento where id=?",
                LocalDateTime.class, registrado));
        assertEquals(Boolean.TRUE, jdbc.queryForObject("select ativa from agenda_ocupacao "
                + "where origem_tipo='ATENDIMENTO' and origem_id=?", Boolean.class, registrado));
    }

    private MockHttpServletRequestBuilder filial(String caminho) {
        return post("/api/unidades/{u}" + caminho, centro.unidade().getId());
    }

    private static String bloqueio(String inicio, String fim) {
        return "{\"data\":\"" + SEGUNDA + "\",\"diaInteiro\":false,\"horaInicio\":\"" + inicio
                + "\",\"horaFim\":\"" + fim + "\"}";
    }

    /** Ids dos atendimentos que a resposta 409 apontou como conflito. */
    private static List<Long> conflitos(ResultActions resposta) throws Exception {
        List<Number> ids = campo(resposta.andExpect(status().isConflict()).andReturn(), "$.conflitos[*].id");
        return ids.stream().map(Number::longValue).toList();
    }
}
