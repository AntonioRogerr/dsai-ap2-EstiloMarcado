package br.ufpa.dsai.estilomarcado.comparecimento;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.Map;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.ResultActions;

/**
 * O relatorio operacional conta os resultados de comparecimento sem perder
 * reservas. Segunda no Centro: Ana 09:00 (falta corrigida para realizado),
 * Ana 10:00 (falta), Bruno 10:00 (pendente), Ana 10:30 (cancelado) e
 * Ana 14:00 (ainda por vir). O relatorio e gerado as 11:00.
 */
class RelatorioOperacionalComComparecimentoTest extends CenarioDeComparecimento {

    private static final String DIA = "2026-10-05";

    private Equipe centro;
    private long nove;
    private long anaDez;

    @BeforeEach
    void montarDia() throws Exception {
        centro = equipe("Centro");
        nove = reserva(cliente("Alice"), centro, centro.ana(), SEGUNDA.atTime(9, 0));
        anaDez = reserva(cliente("Joana"), centro, centro.ana(), SEGUNDA.atTime(10, 0));
        reserva(cliente("Pedro"), centro, centro.bruno(), SEGUNDA.atTime(10, 0));
        long cancelado = reserva(cliente("Rita"), centro, centro.ana(), SEGUNDA.atTime(10, 30));
        reserva(cliente("Maria"), centro, centro.ana(), SEGUNDA.atTime(14, 0));
        como(centro.recepcao(), post("/api/agendamentos/{id}/cancelamentos", cancelado)).andExpect(status().isOk());
        chegarEm(SEGUNDA.atTime(9, 30));
        registrar(centro.recepcao(), nove, "NAO_COMPARECEU").andExpect(status().isOk());
        chegarEm(SEGUNDA.atTime(10, 20));
        corrigir(centro.recepcao(), nove, "REALIZADO", "chegou atrasada").andExpect(status().isOk());
        registrar(centro.recepcao(), anaDez, "NAO_COMPARECEU").andExpect(status().isOk());
        chegarEm(SEGUNDA.atTime(11, 0));
    }

    @Test
    void contaRealizadosFaltasPendentesECorrecoesNoDia() throws Exception {
        relatorio(null).andExpect(status().isOk())
                .andExpect(jsonPath("$.total.agendados").value(2))
                .andExpect(jsonPath("$.total.confirmados").value(0))
                .andExpect(jsonPath("$.total.cancelados").value(1))
                .andExpect(jsonPath("$.total.realizados").value(1))
                .andExpect(jsonPath("$.total.naoCompareceu").value(1))
                .andExpect(jsonPath("$.total.pendentesRegistro").value(1))
                .andExpect(jsonPath("$.total.correcoesRegistro").value(1))
                .andExpect(jsonPath("$.dias[0].indicadores.realizados").value(1))
                .andExpect(jsonPath("$.dias[0].indicadores.pendentesRegistro").value(1));
    }

    @Test
    void nenhumaReservaSomeDasContagensDeEstado() throws Exception {
        Map<String, Integer> total = campo(relatorio(null).andExpect(status().isOk()).andReturn(), "$.total");
        int estados = total.get("agendados") + total.get("confirmados") + total.get("cancelados")
                + total.get("realizados") + total.get("naoCompareceu");
        assertEquals(contar("select count(*) from atendimento"), estados);
    }

    @Test
    void filtroPorProfissionalSeparaOsResultados() throws Exception {
        relatorio(centro.bruno().getId()).andExpect(status().isOk())
                .andExpect(jsonPath("$.total.agendados").value(1))
                .andExpect(jsonPath("$.total.pendentesRegistro").value(1))
                .andExpect(jsonPath("$.total.realizados").value(0))
                .andExpect(jsonPath("$.total.naoCompareceu").value(0))
                .andExpect(jsonPath("$.total.correcoesRegistro").value(0));
        relatorio(centro.ana().getId()).andExpect(status().isOk())
                .andExpect(jsonPath("$.total.pendentesRegistro").value(0))
                .andExpect(jsonPath("$.total.realizados").value(1))
                .andExpect(jsonPath("$.total.naoCompareceu").value(1));
    }

    @Test
    void antesDoInicioNadaEPendente() throws Exception {
        chegarEm(SEGUNDA.atTime(8, 59));
        relatorio(null).andExpect(status().isOk()).andExpect(jsonPath("$.total.pendentesRegistro").value(0));
    }

    @Test
    void registrarOPendenteTiraDosPendentesEPoeNosRealizados() throws Exception {
        long pendente = jdbc.queryForObject("select id from atendimento where profissional_id=? ",
                Long.class, centro.bruno().getId());
        registrar(centro.recepcao(), pendente, "REALIZADO").andExpect(status().isOk());
        relatorio(null).andExpect(jsonPath("$.total.pendentesRegistro").value(0))
                .andExpect(jsonPath("$.total.realizados").value(2))
                .andExpect(jsonPath("$.total.agendados").value(1));
    }

    @Test
    void eventosDoAtendimentoTrazemOMotivoDaCorrecao() throws Exception {
        MvcResult resultado = como(centro.recepcao(), get("/api/agendamentos/{id}/eventos", nove))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.tipo == 'CORRECAO_REGISTRO')].motivo").value("chegou atrasada"))
                .andExpect(jsonPath("$[?(@.tipo == 'FALTA')].estadoNovo").value("NAO_COMPARECEU"))
                .andReturn();
        assertEquals(3, ((java.util.List<?>) campo(resultado, "$")).size());
    }

    private ResultActions relatorio(Long profissionalId) throws Exception {
        var consulta = get("/api/unidades/{u}/relatorios/operacionais", centro.unidade().getId())
                .param("de", DIA).param("ate", DIA);
        if (profissionalId != null) {
            consulta.param("profissionalId", profissionalId.toString());
        }
        return como(centro.admin(), consulta);
    }
}
