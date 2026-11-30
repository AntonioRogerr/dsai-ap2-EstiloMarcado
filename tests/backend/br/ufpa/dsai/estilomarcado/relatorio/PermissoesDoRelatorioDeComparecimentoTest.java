package br.ufpa.dsai.estilomarcado.relatorio;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import br.ufpa.dsai.estilomarcado.autenticacao.model.Usuario;

/**
 * Quem pode abrir o relatorio de comparecimento: administrador e recepcao da
 * propria filial. Vale para as duas consultas.
 */
class PermissoesDoRelatorioDeComparecimentoTest extends CenarioDeRelatorio {

    @BeforeEach
    void montar() throws Exception {
        montarFixture();
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "/faltas-recorrentes"})
    void administradorERecepcaoDaFilialVeem(String visao) throws Exception {
        como(centro.admin(), consulta(visao, centro)).andExpect(status().isOk());
        como(centro.recepcao(), consulta(visao, centro)).andExpect(status().isOk());
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "/faltas-recorrentes"})
    void profissionalECliente403(String visao) throws Exception {
        como(centro.contaAna(), consulta(visao, centro)).andExpect(status().isForbidden());
        como(joana, consulta(visao, centro)).andExpect(status().isForbidden());
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "/faltas-recorrentes"})
    void equipeDeOutraFilial404SemRevelarAFilial(String visao) throws Exception {
        como(norte.admin(), consulta(visao, centro)).andExpect(status().isNotFound())
                .andExpect(jsonPath("$.mensagem").value("filial nao encontrada"));
        como(norte.recepcao(), consulta(visao, centro)).andExpect(status().isNotFound());
        como(centro.admin(), get("/api/unidades/{u}/relatorios/comparecimento" + visao, 999_999)
                .param("de", "2026-10-01").param("ate", "2026-10-31")).andExpect(status().isNotFound());
    }

    @Test
    void semSessao401() throws Exception {
        mvc.perform(consulta("", centro)).andExpect(status().isUnauthorized());
    }

    @Test
    void cadaFilialSoVeOsProprios() throws Exception {
        como(norte.admin(), consulta("", norte)).andExpect(status().isOk())
                .andExpect(jsonPath("$.total.faltas").value(1))
                .andExpect(jsonPath("$.total.realizados").value(0));
        como(norte.recepcao(), consulta("/faltas-recorrentes", norte).param("minimoFaltas", "2"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.clientes.length()").value(0));
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "/faltas-recorrentes"})
    void filtroDeOutraFilial404(String visao) throws Exception {
        como(centro.admin(), consulta(visao, centro).param("servicoId", norte.corte().getId().toString()))
                .andExpect(status().isNotFound()).andExpect(jsonPath("$.mensagem").value("servico nao encontrado"));
        como(centro.admin(), consulta(visao, centro).param("profissionalId", norte.ana().getId().toString()))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.mensagem").value("profissional nao encontrado"));
    }

    @Test
    void periodoInvalido400() throws Exception {
        periodo(centro.admin(), "2026-10-31", "2026-10-01").andExpect(status().isBadRequest());
        periodo(centro.admin(), "2026-01-01", "2027-01-02").andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.mensagem").value("periodo de ate 366 dias"));
        como(centro.admin(), get("/api/unidades/{u}/relatorios/comparecimento", centro.unidade().getId())
                .param("de", "2026-10-01")).andExpect(status().isBadRequest());
    }

    @Test
    void permissaoVemAntesDaValidacaoDoPeriodo() throws Exception {
        periodo(centro.contaAna(), "2026-10-31", "2026-10-01").andExpect(status().isForbidden());
        periodo(norte.admin(), "2026-10-31", "2026-10-01").andExpect(status().isNotFound());
    }

    @Test
    void agrupamentoEMinimoDeFaltasInvalidos400() throws Exception {
        como(centro.admin(), consulta("", centro).param("agrupamento", "ANO")).andExpect(status().isBadRequest());
        como(centro.admin(), consulta("/faltas-recorrentes", centro).param("minimoFaltas", "1"))
                .andExpect(status().isBadRequest());
        como(centro.admin(), consulta("/faltas-recorrentes", centro).param("minimoFaltas", "21"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void relatorioOperacionalContinuaSoDoAdministrador() throws Exception {
        var operacional = get("/api/unidades/{u}/relatorios/operacionais", centro.unidade().getId())
                .param("de", "2026-10-01").param("ate", "2026-10-31");
        como(centro.recepcao(), operacional).andExpect(status().isForbidden());
        como(centro.admin(), operacional).andExpect(status().isOk());
    }

    private ResultActions periodo(Usuario quem, String de, String ate) throws Exception {
        return como(quem, get("/api/unidades/{u}/relatorios/comparecimento", centro.unidade().getId())
                .param("de", de).param("ate", ate));
    }

    private static MockHttpServletRequestBuilder consulta(String visao, Equipe equipe) {
        return get("/api/unidades/{u}/relatorios/comparecimento" + visao, equipe.unidade().getId())
                .param("de", "2026-10-01").param("ate", "2026-10-31");
    }
}
