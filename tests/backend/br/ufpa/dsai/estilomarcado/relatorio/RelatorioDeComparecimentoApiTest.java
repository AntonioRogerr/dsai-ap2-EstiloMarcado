package br.ufpa.dsai.estilomarcado.relatorio;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import br.ufpa.dsai.estilomarcado.autenticacao.model.Usuario;

/** Respostas JSON do relatorio sobre a fixture de {@link CenarioDeRelatorio}. */
class RelatorioDeComparecimentoApiTest extends CenarioDeRelatorio {

    @BeforeEach
    void montar() throws Exception {
        montarFixture();
    }

    @Test
    void totalTrazContagensETaxasDaFilial() throws Exception {
        relatorio(centro.admin(), "2026-10-01", "2026-10-31", null).andExpect(status().isOk())
                .andExpect(header().string("Cache-Control", "no-store"))
                .andExpect(jsonPath("$.unidadeId").value(centro.unidade().getId()))
                .andExpect(jsonPath("$.agrupamento").value("DIA"))
                .andExpect(jsonPath("$.total.realizados").value(4))
                .andExpect(jsonPath("$.total.faltas").value(4))
                .andExpect(jsonPath("$.total.pendentes").value(1))
                .andExpect(jsonPath("$.total.futuros").value(1))
                .andExpect(jsonPath("$.total.cancelados").value(1))
                .andExpect(jsonPath("$.total.taxaComparecimento").value(0.5))
                .andExpect(jsonPath("$.total.taxaFaltas").value(0.5))
                .andExpect(jsonPath("$.total.coberturaRegistro").value(0.8889));
    }

    @Test
    void porProfissionalEPorServicoEmOrdemAlfabetica() throws Exception {
        relatorio(centro.recepcao(), "2026-10-01", "2026-10-31", null).andExpect(status().isOk())
                .andExpect(jsonPath("$.porProfissional[0].nome").value("Ana Centro"))
                .andExpect(jsonPath("$.porProfissional[0].indicadores.taxaComparecimento").value(0.6))
                .andExpect(jsonPath("$.porProfissional[1].nome").value("Bruno Centro"))
                .andExpect(jsonPath("$.porProfissional[1].indicadores.taxaFaltas").value(0.6667))
                .andExpect(jsonPath("$.porServico[0].nome").value("Barba"))
                .andExpect(jsonPath("$.porServico[0].indicadores.taxaComparecimento").value(1.0))
                .andExpect(jsonPath("$.porServico[1].nome").value("Corte"))
                .andExpect(jsonPath("$.porServico[1].indicadores.faltas").value(4));
    }

    @Test
    void porSemanaCortaAsFaixasPeloPeriodo() throws Exception {
        relatorio(centro.admin(), "2026-10-01", "2026-10-20", "semana").andExpect(status().isOk())
                .andExpect(jsonPath("$.agrupamento").value("SEMANA"))
                .andExpect(jsonPath("$.porPeriodo.length()").value(4))
                .andExpect(jsonPath("$.porPeriodo[0].inicio").value("2026-10-01"))
                .andExpect(jsonPath("$.porPeriodo[0].fim").value("2026-10-04"))
                .andExpect(jsonPath("$.porPeriodo[0].indicadores.taxaComparecimento").doesNotExist())
                .andExpect(jsonPath("$.porPeriodo[1].indicadores.realizados").value(4))
                .andExpect(jsonPath("$.porPeriodo[1].indicadores.faltas").value(3))
                .andExpect(jsonPath("$.porPeriodo[2].indicadores.pendentes").value(1))
                .andExpect(jsonPath("$.porPeriodo[3].fim").value("2026-10-20"))
                .andExpect(jsonPath("$.porPeriodo[3].indicadores.futuros").value(1));
    }

    @Test
    void porDiaDaSemanaEPorHorarioMostramQuandoSeFaltaMais() throws Exception {
        relatorio(centro.recepcao(), "2026-10-01", "2026-10-31", null).andExpect(status().isOk())
                .andExpect(jsonPath("$.porDiaDaSemana.length()").value(7))
                .andExpect(jsonPath("$.porDiaDaSemana[0].nome").value("Segunda"))
                .andExpect(jsonPath("$.porDiaDaSemana[0].indicadores.realizados").value(2))
                .andExpect(jsonPath("$.porDiaDaSemana[0].indicadores.faltas").value(3))
                .andExpect(jsonPath("$.porDiaDaSemana[0].indicadores.futuros").value(1))
                .andExpect(jsonPath("$.porDiaDaSemana[0].indicadores.taxaFaltas").value(0.6))
                .andExpect(jsonPath("$.porDiaDaSemana[1].indicadores.taxaFaltas").value(0.3333))
                .andExpect(jsonPath("$.porDiaDaSemana[1].indicadores.cancelados").value(1))
                .andExpect(jsonPath("$.porDiaDaSemana[2].indicadores.taxaFaltas").doesNotExist())
                .andExpect(jsonPath("$.porHorario.length()").value(2))
                .andExpect(jsonPath("$.porHorario[0].nome").value("09h"))
                .andExpect(jsonPath("$.porHorario[0].indicadores.faltas").value(3))
                .andExpect(jsonPath("$.porHorario[0].indicadores.pendentes").value(1))
                .andExpect(jsonPath("$.porHorario[1].nome").value("10h"))
                .andExpect(jsonPath("$.porHorario[1].indicadores.taxaFaltas").value(0.3333));
    }

    @Test
    void periodoAnteriorDeMesmoTamanhoVemParaAComparacao() throws Exception {
        relatorio(centro.admin(), "2026-10-12", "2026-10-18", null).andExpect(status().isOk())
                .andExpect(jsonPath("$.total.faltas").value(1))
                .andExpect(jsonPath("$.total.pendentes").value(1))
                .andExpect(jsonPath("$.periodoAnterior.de").value("2026-10-05"))
                .andExpect(jsonPath("$.periodoAnterior.ate").value("2026-10-11"))
                .andExpect(jsonPath("$.periodoAnterior.total.realizados").value(4))
                .andExpect(jsonPath("$.periodoAnterior.total.faltas").value(3))
                .andExpect(jsonPath("$.periodoAnterior.total.taxaComparecimento").value(0.5714))
                .andExpect(jsonPath("$.periodoAnterior.porProfissional.length()").value(2))
                .andExpect(jsonPath("$.periodoAnterior.porProfissional[0].id").value(centro.ana().getId()))
                .andExpect(jsonPath("$.periodoAnterior.porServico[0].nome").value("Barba"));
    }

    @Test
    void periodoAnteriorUsaOsMesmosFiltros() throws Exception {
        como(centro.admin(), consulta("", "2026-10-12", "2026-10-18")
                .param("profissionalId", centro.bruno().getId().toString()))
                .andExpect(jsonPath("$.periodoAnterior.total.realizados").value(1))
                .andExpect(jsonPath("$.periodoAnterior.total.faltas").value(2))
                .andExpect(jsonPath("$.periodoAnterior.total.cancelados").value(1))
                .andExpect(jsonPath("$.periodoAnterior.porProfissional.length()").value(1));
    }

    @Test
    void periodoAnteriorSemAtendimentoTemTaxaNula() throws Exception {
        relatorio(centro.admin(), "2026-10-01", "2026-10-31", null)
                .andExpect(jsonPath("$.periodoAnterior.de").value("2026-08-31"))
                .andExpect(jsonPath("$.periodoAnterior.total.taxaComparecimento").doesNotExist())
                .andExpect(jsonPath("$.periodoAnterior.porServico.length()").value(0));
    }

    @Test
    void filtrosVoltamNaRespostaERecortamTudo() throws Exception {
        como(centro.admin(), consulta("", "2026-10-01", "2026-10-31")
                .param("profissionalId", centro.bruno().getId().toString())
                .param("servicoId", centro.corte().getId().toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.profissionalId").value(centro.bruno().getId()))
                .andExpect(jsonPath("$.servicoId").value(centro.corte().getId()))
                .andExpect(jsonPath("$.porProfissional.length()").value(1))
                .andExpect(jsonPath("$.porServico.length()").value(1))
                .andExpect(jsonPath("$.total.faltas").value(2))
                .andExpect(jsonPath("$.total.taxaFaltas").value(1.0));
    }

    @Test
    void periodoSemAtendimentoTemListasVaziasETaxasNulas() throws Exception {
        relatorio(centro.admin(), "2026-09-01", "2026-09-03", null).andExpect(status().isOk())
                .andExpect(jsonPath("$.porProfissional.length()").value(0))
                .andExpect(jsonPath("$.porServico.length()").value(0))
                .andExpect(jsonPath("$.porPeriodo.length()").value(3))
                .andExpect(jsonPath("$.total.taxaComparecimento").doesNotExist());
    }

    @Test
    void faltasRecorrentesComPadraoDeDuasFaltas() throws Exception {
        faltas(centro.recepcao(), null).andExpect(status().isOk())
                .andExpect(jsonPath("$.minimoFaltas").value(2))
                .andExpect(jsonPath("$.limitado").value(false))
                .andExpect(jsonPath("$.clientes.length()").value(1))
                .andExpect(jsonPath("$.clientes[0].nome").value("Joana"))
                .andExpect(jsonPath("$.clientes[0].telefone").value("91988887777"))
                .andExpect(jsonPath("$.clientes[0].faltas").value(3))
                .andExpect(jsonPath("$.clientes[0].realizados").value(1))
                .andExpect(jsonPath("$.clientes[0].taxaFaltas").value(0.75))
                .andExpect(jsonPath("$.clientes[0].ultimaFalta").value("2026-10-12T09:00:00"));
    }

    @Test
    void faltasRecorrentesComMinimoMaiorFicaVazia() throws Exception {
        faltas(centro.admin(), "4").andExpect(status().isOk())
                .andExpect(jsonPath("$.minimoFaltas").value(4))
                .andExpect(jsonPath("$.clientes.length()").value(0));
    }

    @Test
    void corrigirUmaFaltaMudaATaxaEAsFaltasRecorrentes() throws Exception {
        chegarEm(CONSULTA.plusMinutes(5));
        como(centro.recepcao(), org.springframework.test.web.servlet.request.MockMvcRequestBuilders
                .patch("/api/agendamentos/{id}/comparecimento", faltaDaJoanaNoDia12),
                "{\"resultado\":\"REALIZADO\",\"motivo\":\"chegou atrasada\"}").andExpect(status().isOk());
        relatorio(centro.admin(), "2026-10-01", "2026-10-31", null)
                .andExpect(jsonPath("$.total.realizados").value(5))
                .andExpect(jsonPath("$.total.faltas").value(3))
                .andExpect(jsonPath("$.total.taxaComparecimento").value(0.625));
        faltas(centro.admin(), null).andExpect(jsonPath("$.clientes[0].faltas").value(2))
                .andExpect(jsonPath("$.clientes[0].taxaFaltas").value(0.5));
    }

    @Test
    void registrarOPendenteAumentaACobertura() throws Exception {
        registrar(centro.recepcao(), pendenteDoPedro, "REALIZADO");
        relatorio(centro.admin(), "2026-10-01", "2026-10-31", null)
                .andExpect(jsonPath("$.total.pendentes").value(0))
                .andExpect(jsonPath("$.total.coberturaRegistro").value(1.0));
    }

    private ResultActions relatorio(Usuario quem, String de, String ate, String agrupamento) throws Exception {
        MockHttpServletRequestBuilder consulta = consulta("", de, ate);
        if (agrupamento != null) {
            consulta.param("agrupamento", agrupamento);
        }
        return como(quem, consulta);
    }

    private ResultActions faltas(Usuario quem, String minimo) throws Exception {
        MockHttpServletRequestBuilder consulta = consulta("/faltas-recorrentes", "2026-10-01", "2026-10-31");
        if (minimo != null) {
            consulta.param("minimoFaltas", minimo);
        }
        return como(quem, consulta);
    }

    private MockHttpServletRequestBuilder consulta(String sufixo, String de, String ate) {
        return get("/api/unidades/{u}/relatorios/comparecimento" + sufixo, centro.unidade().getId())
                .param("de", de).param("ate", ate);
    }
}
