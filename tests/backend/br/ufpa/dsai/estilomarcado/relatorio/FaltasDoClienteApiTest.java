package br.ufpa.dsai.estilomarcado.relatorio;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import br.ufpa.dsai.estilomarcado.autenticacao.model.Usuario;

/** Faltas de um cliente no relatorio, sobre a fixture de {@link CenarioDeRelatorio}. */
class FaltasDoClienteApiTest extends CenarioDeRelatorio {

    @BeforeEach
    void montar() throws Exception {
        montarFixture();
    }

    @Test
    void listaAsFaltasDaMaisRecenteParaAMaisAntiga() throws Exception {
        como(centro.recepcao(), faltas(joana)).andExpect(status().isOk())
                .andExpect(header().string("Cache-Control", "no-store"))
                .andExpect(jsonPath("$.nome").value("Joana"))
                .andExpect(jsonPath("$.faltas.length()").value(3))
                .andExpect(jsonPath("$.faltas[0].atendimentoId").value(faltaDaJoanaNoDia12))
                .andExpect(jsonPath("$.faltas[0].inicio").value("2026-10-12T09:00:00"))
                .andExpect(jsonPath("$.faltas[0].servico").value("Corte"))
                .andExpect(jsonPath("$.faltas[0].profissional").value("Ana Centro"))
                .andExpect(jsonPath("$.faltas[0].registradoEm").exists())
                .andExpect(jsonPath("$.faltas[1].inicio").value("2026-10-05T10:00:00"))
                .andExpect(jsonPath("$.faltas[1].profissional").value("Bruno Centro"))
                .andExpect(jsonPath("$.faltas[2].inicio").value("2026-10-05T09:00:00"));
    }

    @Test
    void faltaDeOutraFilialNaoAparece() throws Exception {
        como(norte.admin(), get("/api/unidades/{u}/relatorios/comparecimento/clientes/{c}/faltas",
                norte.unidade().getId(), clienteId(joana)).param("de", "2026-10-01").param("ate", "2026-10-31"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.faltas.length()").value(1))
                .andExpect(jsonPath("$.faltas[0].profissional").value("Ana Norte"));
    }

    @Test
    void usaOServicoAcordadoNaReservaMesmoDepoisDeRenomear() throws Exception {
        jdbc.update("update servico set nome = 'Corte premium' where id = ?", centro.corte().getId());
        como(centro.admin(), faltas(joana)).andExpect(jsonPath("$.faltas[0].servico").value("Corte"));
    }

    @Test
    void mostraAObservacaoDoRegistro() throws Exception {
        como(centro.recepcao(), post("/api/agendamentos/{id}/comparecimento", pendenteDoPedro),
                "{\"resultado\":\"NAO_COMPARECEU\",\"observacao\":\"avisou que nao viria\"}")
                .andExpect(status().isOk());
        como(centro.admin(), faltas(pedro)).andExpect(status().isOk())
                .andExpect(jsonPath("$.faltas.length()").value(1))
                .andExpect(jsonPath("$.faltas[0].servico").value("Barba"))
                .andExpect(jsonPath("$.faltas[0].observacao").value("avisou que nao viria"));
    }

    @Test
    void respeitaPeriodoEFiltros() throws Exception {
        como(centro.admin(), faltas(joana).param("profissionalId", centro.bruno().getId().toString()))
                .andExpect(jsonPath("$.faltas.length()").value(1));
        como(centro.admin(), get("/api/unidades/{u}/relatorios/comparecimento/clientes/{c}/faltas",
                centro.unidade().getId(), clienteId(joana)).param("de", "2026-10-06").param("ate", "2026-10-31"))
                .andExpect(jsonPath("$.de").value("2026-10-06"))
                .andExpect(jsonPath("$.faltas.length()").value(1));
    }

    @Test
    void clienteSemFaltasTemListaVazia() throws Exception {
        como(centro.admin(), faltas(maria)).andExpect(status().isOk())
                .andExpect(jsonPath("$.nome").value("Maria"))
                .andExpect(jsonPath("$.faltas.length()").value(0));
    }

    @Test
    void clienteSemAtendimentoNaFilial404() throws Exception {
        como(norte.admin(), get("/api/unidades/{u}/relatorios/comparecimento/clientes/{c}/faltas",
                norte.unidade().getId(), clienteId(rita)).param("de", "2026-10-01").param("ate", "2026-10-31"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.mensagem").value("cliente nao encontrado"));
        como(centro.admin(), get("/api/unidades/{u}/relatorios/comparecimento/clientes/{c}/faltas",
                centro.unidade().getId(), 999_999).param("de", "2026-10-01").param("ate", "2026-10-31"))
                .andExpect(status().isNotFound());
    }

    @Test
    void mesmasPermissoesDoRelatorio() throws Exception {
        como(centro.contaAna(), faltas(joana)).andExpect(status().isForbidden());
        como(joana, faltas(joana)).andExpect(status().isForbidden());
        como(norte.recepcao(), faltas(joana)).andExpect(status().isNotFound())
                .andExpect(jsonPath("$.mensagem").value("filial nao encontrada"));
        mvc.perform(faltas(joana)).andExpect(status().isUnauthorized());
    }

    private MockHttpServletRequestBuilder faltas(Usuario cliente) {
        return get("/api/unidades/{u}/relatorios/comparecimento/clientes/{c}/faltas",
                centro.unidade().getId(), clienteId(cliente)).param("de", "2026-10-01").param("ate", "2026-10-31");
    }

    private long clienteId(Usuario cliente) {
        return jdbc.queryForObject("select id from cliente where usuario_id = ?", Long.class, cliente.getId());
    }
}
