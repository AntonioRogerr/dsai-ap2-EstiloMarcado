package br.ufpa.dsai.estilomarcado.regressao;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.test.web.servlet.ResultActions;

/**
 * Regras invalidas nunca chegam ao motor: jornada, excecao, afastamento,
 * feriado e bloqueio mal formados ou duplicados sao recusados e a agenda
 * continua exatamente como estava.
 */
class ValidacaoDasRegrasDaAgendaTest extends CenarioDeAgenda {

    private static final int DIA_CHEIO = 26;

    private Equipe centro;
    private String daAna;
    private String daFilial;

    @BeforeEach
    void cenario() {
        centro = equipe("Centro");
        daAna = "/api/unidades/" + centro.unidade().getId() + "/profissionais/" + centro.ana().getId();
        daFilial = "/api/unidades/" + centro.unidade().getId();
    }

    @ParameterizedTest(name = "jornada {0} responde {1}")
    @CsvSource(delimiter = ';', value = {
            "{\"diaSemana\":0,\"horaInicio\":\"09:00\",\"horaFim\":\"12:00\"}; 400",
            "{\"diaSemana\":8,\"horaInicio\":\"09:00\",\"horaFim\":\"12:00\"}; 400",
            "{\"diaSemana\":1,\"horaInicio\":\"12:00\",\"horaFim\":\"09:00\"}; 400",
            "{\"diaSemana\":1,\"horaInicio\":\"09:00\",\"horaFim\":\"09:00\"}; 400",
            "{\"diaSemana\":1,\"horaInicio\":\"09:00\",\"horaFim\":\"12:00\"},{\"diaSemana\":1,\"horaInicio\":\"11:00\",\"horaFim\":\"13:00\"}; 409",
            "{\"diaSemana\":1,\"horaInicio\":\"08:00\",\"horaFim\":\"09:00\"},{\"diaSemana\":1,\"horaInicio\":\"10:00\",\"horaFim\":\"11:00\"},{\"diaSemana\":1,\"horaInicio\":\"12:00\",\"horaFim\":\"13:00\"},{\"diaSemana\":1,\"horaInicio\":\"14:00\",\"horaFim\":\"15:00\"},{\"diaSemana\":1,\"horaInicio\":\"16:00\",\"horaFim\":\"17:00\"}; 400"
    })
    void jornadaInvalidaNaoSubstituiAAtual(String intervalos, int esperado) throws Exception {
        como(centro.admin(), put(daAna + "/jornada"), "{\"intervalos\":[" + intervalos + "]}")
                .andExpect(status().is(esperado));
        assertAgendaIntacta();
    }

    @Test
    void jornadaComIntervalosEncostadosEAceita() throws Exception {
        como(centro.admin(), put(daAna + "/jornada"), "{\"intervalos\":[{\"diaSemana\":1,\"horaInicio\":\"09:00\","
                + "\"horaFim\":\"12:00\"},{\"diaSemana\":1,\"horaInicio\":\"12:00\",\"horaFim\":\"13:00\"}]}")
                .andExpect(status().isOk());
        assertEquals(2, contar("select count(*) from jornada_intervalo where profissional_id=?", centro.ana().getId()));
    }

    @ParameterizedTest(name = "excecao {0} responde {1}")
    @CsvSource(delimiter = ';', value = {
            "\"tipo\":\"FOLGA\",\"intervalos\":[{\"horaInicio\":\"09:00\",\"horaFim\":\"10:00\"}]; 400",
            "\"tipo\":\"JORNADA_ESPECIAL\",\"intervalos\":[]; 400",
            "\"tipo\":\"JORNADA_ESPECIAL\",\"intervalos\":[{\"horaInicio\":\"10:00\",\"horaFim\":\"09:00\"}]; 400",
            "\"tipo\":\"JORNADA_ESPECIAL\",\"intervalos\":[{\"horaInicio\":\"09:00\",\"horaFim\":\"11:00\"},{\"horaInicio\":\"10:00\",\"horaFim\":\"12:00\"}]; 409",
            "\"tipo\":\"FERIAS\"; 400"
    })
    void excecaoInvalidaERecusada(String corpo, int esperado) throws Exception {
        excecao(corpo).andExpect(status().is(esperado));
        assertEquals(0, contar("select count(*) from excecao_jornada"));
        assertAgendaIntacta();
    }

    @Test
    void segundaExcecaoNaMesmaDataERecusada() throws Exception {
        excecao("\"tipo\":\"FOLGA\"").andExpect(status().isCreated());
        excecao("\"tipo\":\"JORNADA_ESPECIAL\",\"intervalos\":[{\"horaInicio\":\"09:00\",\"horaFim\":\"10:00\"}]")
                .andExpect(status().isConflict());
        assertEquals(1, contar("select count(*) from excecao_jornada"));
    }

    @Test
    void afastamentoInvertidoOuSobrepostoERecusado() throws Exception {
        afastamento(SEGUNDA.plusDays(2), SEGUNDA).andExpect(status().isBadRequest());
        afastamento(SEGUNDA, SEGUNDA.plusDays(2)).andExpect(status().isCreated());
        afastamento(SEGUNDA.plusDays(2), SEGUNDA.plusDays(4)).andExpect(status().isConflict());
        afastamento(SEGUNDA.plusDays(3), SEGUNDA.plusDays(4)).andExpect(status().isCreated());
        assertEquals(2, contar("select count(*) from afastamento"));
    }

    @Test
    void feriadoRepetidoNaMesmaDataERecusado() throws Exception {
        String feriado = "{\"data\":\"" + SEGUNDA + "\",\"nome\":\"Feriado\"}";
        como(centro.admin(), post(daFilial + "/feriados"), feriado).andExpect(status().isCreated());
        como(centro.admin(), post(daFilial + "/feriados"), feriado).andExpect(status().isConflict());
        como(centro.admin(), post(daFilial + "/feriados"), "{\"data\":\"" + SEGUNDA.plusDays(1) + "\",\"nome\":\"\"}")
                .andExpect(status().isBadRequest());
        assertEquals(1, contar("select count(*) from feriado"));
    }

    @ParameterizedTest(name = "bloqueio {0} responde {1}")
    @CsvSource(delimiter = ';', value = {
            "\"diaInteiro\":true,\"horaInicio\":\"09:00\",\"horaFim\":\"10:00\"; 400",
            "\"diaInteiro\":false; 400",
            "\"diaInteiro\":false,\"horaInicio\":\"09:00\"; 400",
            "\"diaInteiro\":false,\"horaInicio\":\"10:00\",\"horaFim\":\"10:00\"; 400",
            "\"diaInteiro\":false,\"horaInicio\":\"11:00\",\"horaFim\":\"10:00\"; 400"
    })
    void bloqueioMalFormadoERecusado(String corpo, int esperado) throws Exception {
        bloqueio(corpo).andExpect(status().is(esperado));
        assertAgendaIntacta();
    }

    @Test
    void bloqueiosDaMesmaAbrangenciaNaoSeSobrepoem() throws Exception {
        long manha = id(bloqueio("\"diaInteiro\":false,\"horaInicio\":\"09:00\",\"horaFim\":\"10:00\"")
                .andExpect(status().isCreated()).andReturn());
        bloqueio("\"diaInteiro\":false,\"horaInicio\":\"09:30\",\"horaFim\":\"10:30\"").andExpect(status().isConflict());
        bloqueio("\"diaInteiro\":true").andExpect(status().isConflict());
        bloqueio("\"diaInteiro\":false,\"horaInicio\":\"10:00\",\"horaFim\":\"10:30\"").andExpect(status().isCreated());
        como(centro.admin(), post(daFilial + "/bloqueios"), "{\"profissionalId\":" + centro.ana().getId()
                + ",\"data\":\"" + SEGUNDA + "\",\"diaInteiro\":false,\"horaInicio\":\"09:30\",\"horaFim\":\"10:30\"}")
                .andExpect(status().isCreated());
        como(centro.admin(), patch(daFilial + "/bloqueios/{id}", manha), "{\"profissionalId\":" + centro.ana().getId()
                + ",\"data\":\"" + SEGUNDA + "\",\"diaInteiro\":false,\"horaInicio\":\"15:00\",\"horaFim\":\"16:00\"}")
                .andExpect(status().isBadRequest());
        assertEquals(3, contar("select count(*) from bloqueio_agenda"));
    }

    private ResultActions excecao(String corpo) throws Exception {
        return como(centro.admin(), post(daAna + "/excecoes"), "{\"data\":\"" + SEGUNDA + "\"," + corpo + "}");
    }

    private ResultActions afastamento(java.time.LocalDate inicio, java.time.LocalDate fim) throws Exception {
        return como(centro.admin(), post(daAna + "/afastamentos"), "{\"dataInicio\":\"" + inicio + "\",\"dataFim\":\""
                + fim + "\",\"tipo\":\"FERIAS\"}");
    }

    private ResultActions bloqueio(String corpo) throws Exception {
        return como(centro.admin(), post(daFilial + "/bloqueios"), "{\"data\":\"" + SEGUNDA + "\"," + corpo + "}");
    }

    private void assertAgendaIntacta() throws Exception {
        assertEquals(12, contar("select count(*) from jornada_intervalo where profissional_id=?", centro.ana().getId()));
        java.util.List<String> inicios = campo(horarios(centro, centro.corte(), SEGUNDA, centro.ana()).andReturn(),
                "$.horarios[*].inicio");
        assertEquals(DIA_CHEIO, inicios.size());
    }
}
