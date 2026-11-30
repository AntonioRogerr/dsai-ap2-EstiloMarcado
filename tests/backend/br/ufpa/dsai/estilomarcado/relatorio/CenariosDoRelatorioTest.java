package br.ufpa.dsai.estilomarcado.relatorio;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import br.ufpa.dsai.estilomarcado.autenticacao.model.Usuario;

/**
 * Cenarios que atravessam o relatorio: fuso de outra filial, reagendamento
 * entre dias, ano inteiro e a coerencia entre as visoes e com o relatorio
 * operacional.
 */
class CenariosDoRelatorioTest extends CenarioDeRelatorio {

    private static final List<String> CONTAGENS = List.of("realizados", "faltas", "pendentes", "futuros", "cancelados");

    @Test
    void fusoDaFilialDecideQuandoOAtendimentoViraPendente() throws Exception {
        Equipe manaus = equipe("Manaus");
        jdbc.update("update unidade set fuso_horario = 'America/Manaus' where id = ?", manaus.unidade().getId());
        Usuario cliente = cliente("Lia");
        reservar(cliente, manaus, manaus.corte(), manaus.ana(), SEGUNDA.atTime(10, 0), java.util.UUID.randomUUID())
                .andExpect(status().isCreated());

        chegarEm(SEGUNDA.atTime(10, 30));
        relatorio(manaus.admin(), manaus, "2026-10-05", "2026-10-05").andExpect(status().isOk())
                .andExpect(jsonPath("$.fusoHorario").value("America/Manaus"))
                .andExpect(jsonPath("$.total.futuros").value(1))
                .andExpect(jsonPath("$.total.pendentes").value(0));

        chegarEm(SEGUNDA.atTime(11, 1));
        relatorio(manaus.recepcao(), manaus, "2026-10-05", "2026-10-05")
                .andExpect(jsonPath("$.total.futuros").value(0))
                .andExpect(jsonPath("$.total.pendentes").value(1))
                .andExpect(jsonPath("$.porDiaDaSemana[0].indicadores.pendentes").value(1))
                .andExpect(jsonPath("$.porHorario[0].nome").value("10h"));
    }

    @Test
    void reagendarParaOutroDiaLevaOAtendimentoJunto() throws Exception {
        centro = equipe("Centro");
        joana = cliente("Joana");
        long reserva = reserva(joana, centro.corte(), centro.ana(), SEGUNDA.atTime(9, 0));
        como(joana, patch("/api/agendamentos/{id}/reagendamento", reserva), "{\"inicio\":\"2026-10-06T10:00:00\"}")
                .andExpect(status().isOk());

        relatorio(centro.admin(), centro, "2026-10-05", "2026-10-05")
                .andExpect(jsonPath("$.porProfissional.length()").value(0))
                .andExpect(jsonPath("$.total.futuros").value(0));
        relatorio(centro.admin(), centro, "2026-10-06", "2026-10-06")
                .andExpect(jsonPath("$.total.futuros").value(1))
                .andExpect(jsonPath("$.porDiaDaSemana[1].indicadores.futuros").value(1))
                .andExpect(jsonPath("$.porHorario[0].nome").value("10h"));
    }

    @ParameterizedTest
    @CsvSource({"DIA,,", "SEMANA,bruno,", "MES,,barba", "SEMANA,ana,corte"})
    void todasAsVisoesSomamOTotal(String agrupamento, String profissional, String servico) throws Exception {
        montarFixture();
        MockHttpServletRequestBuilder consulta = consulta(centro, "2026-10-01", "2026-10-31")
                .param("agrupamento", agrupamento);
        if (profissional != null) {
            consulta.param("profissionalId", (profissional.equals("ana") ? centro.ana() : centro.bruno()).getId().toString());
        }
        if (servico != null) {
            consulta.param("servicoId", (servico.equals("barba") ? barba : centro.corte()).getId().toString());
        }
        MvcResult resultado = como(centro.admin(), consulta).andExpect(status().isOk()).andReturn();
        Map<String, Object> total = campo(resultado, "$.total");
        for (String visao : List.of("porProfissional", "porServico", "porPeriodo", "porDiaDaSemana", "porHorario")) {
            List<Map<String, Object>> linhas = campo(resultado, "$." + visao + "[*].indicadores");
            for (String contagem : CONTAGENS) {
                long soma = linhas.stream().mapToLong(l -> ((Number) l.get(contagem)).longValue()).sum();
                assertEquals(((Number) total.get(contagem)).longValue(), soma, visao + "." + contagem);
            }
        }
    }

    @Test
    void relatorioOperacionalEDeComparecimentoConcordamEmCadaDia() throws Exception {
        montarFixture();
        for (String dia : List.of("2026-10-05", "2026-10-06", "2026-10-12")) {
            MvcResult operacional = como(centro.admin(), get("/api/unidades/{u}/relatorios/operacionais",
                    centro.unidade().getId()).param("de", dia).param("ate", dia)).andExpect(status().isOk()).andReturn();
            MvcResult comparecimento = relatorio(centro.admin(), centro, dia, dia).andReturn();
            Map<String, Object> o = campo(operacional, "$.total");
            Map<String, Object> c = campo(comparecimento, "$.total");
            assertEquals(o.get("realizados"), c.get("realizados"), dia);
            assertEquals(o.get("naoCompareceu"), c.get("faltas"), dia);
            assertEquals(o.get("pendentesRegistro"), c.get("pendentes"), dia);
            assertEquals(o.get("cancelados"), c.get("cancelados"), dia);
        }
    }

    @Test
    void anoInteiroPorMesTemDozeFaixasEOAnoAnteriorZerado() throws Exception {
        montarFixture();
        como(centro.recepcao(), consulta(centro, "2026-01-01", "2026-12-31").param("agrupamento", "MES"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.porPeriodo.length()").value(12))
                .andExpect(jsonPath("$.porPeriodo[9].inicio").value("2026-10-01"))
                .andExpect(jsonPath("$.porPeriodo[9].fim").value("2026-10-31"))
                .andExpect(jsonPath("$.porPeriodo[9].indicadores.faltas").value(4))
                .andExpect(jsonPath("$.porPeriodo[8].indicadores.faltas").value(0))
                .andExpect(jsonPath("$.periodoAnterior.de").value("2025-01-01"))
                .andExpect(jsonPath("$.periodoAnterior.ate").value("2025-12-31"))
                .andExpect(jsonPath("$.periodoAnterior.total.realizados").value(0));
    }

    @Test
    void faltasRecorrentesSeguemORegistroDoDia() throws Exception {
        montarFixture();
        como(centro.admin(), get("/api/unidades/{u}/relatorios/comparecimento/faltas-recorrentes",
                centro.unidade().getId()).param("de", "2026-10-05").param("ate", "2026-10-06"))
                .andExpect(jsonPath("$.clientes[0].nome").value("Joana"))
                .andExpect(jsonPath("$.clientes[0].faltas").value(2))
                .andExpect(jsonPath("$.clientes[0].ultimaFalta").value("2026-10-05T10:00:00"));
        registrar(centro.recepcao(), pendenteDoPedro, "NAO_COMPARECEU");
        como(centro.admin(), get("/api/unidades/{u}/relatorios/comparecimento/faltas-recorrentes",
                centro.unidade().getId()).param("de", "2026-10-01").param("ate", "2026-10-31")
                .param("minimoFaltas", "2"))
                .andExpect(jsonPath("$.clientes.length()").value(1))
                .andExpect(jsonPath("$.clientes[0].nome").value("Joana"));
    }

    private org.springframework.test.web.servlet.ResultActions relatorio(Usuario quem, Equipe equipe, String de,
                                                                         String ate) throws Exception {
        return como(quem, consulta(equipe, de, ate)).andExpect(status().isOk());
    }

    private static MockHttpServletRequestBuilder consulta(Equipe equipe, String de, String ate) {
        return get("/api/unidades/{u}/relatorios/comparecimento", equipe.unidade().getId())
                .param("de", de).param("ate", ate);
    }
}
