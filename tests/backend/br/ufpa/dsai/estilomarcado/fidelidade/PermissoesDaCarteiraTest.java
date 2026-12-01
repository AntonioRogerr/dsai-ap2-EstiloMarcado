package br.ufpa.dsai.estilomarcado.fidelidade;

import static br.ufpa.dsai.estilomarcado.fidelidade.carteira.LancamentoDePontos.Tipo.CREDITO;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.ResultMatcher;

import br.ufpa.dsai.estilomarcado.autenticacao.model.Usuario;

/**
 * Quem acessa as carteiras do estabelecimento: consulta pela equipe de
 * qualquer filial, ajuste so pelo administrador da filial principal; outro
 * estabelecimento responde 404.
 */
class PermissoesDaCarteiraTest extends CenarioDeCarteira {

    static final String CARTEIRAS = BASE + "/carteiras";
    static final String EXTRATO = CARTEIRAS + "/{cliente}/extrato";
    static final String AJUSTES = CARTEIRAS + "/{cliente}/ajustes";

    long joana;

    @BeforeEach
    void montar() {
        montarEstabelecimentos();
        joana = clienteAvulso("Joana");
        ajustar(joana, centro, CREDITO, 10);
    }

    @Test
    void equipeDeQualquerFilialConsulta() throws Exception {
        for (Usuario quem : new Usuario[] {centro.admin(), centro.recepcao(), adminDoCentroSul,
                recepcaoDoCentroSul}) {
            consultar(quem, status().isOk());
        }
    }

    @Test
    void profissionalEClienteNaoConsultam() throws Exception {
        consultar(centro.contaAna(), status().isForbidden());
        consultar(cliente("Lia"), status().isForbidden());
    }

    @Test
    void equipeDeOutroEstabelecimentoNaoVeQueExiste() throws Exception {
        consultar(norte.admin(), status().isNotFound());
        consultar(norte.recepcao(), status().isNotFound());
        ajustar(norte.admin()).andExpect(status().isNotFound());
    }

    @Test
    void soOAdministradorDaFilialPrincipalAjusta() throws Exception {
        ajustar(centro.recepcao()).andExpect(status().isForbidden());
        ajustar(adminDoCentroSul).andExpect(status().isForbidden());
        ajustar(recepcaoDoCentroSul).andExpect(status().isForbidden());
        ajustar(centro.contaAna()).andExpect(status().isForbidden());
        ajustar(cliente("Lia")).andExpect(status().isForbidden());
        assertEquals(10, saldo(joana, centro));
        ajustar(centro.admin()).andExpect(status().isCreated());
        assertEquals(11, saldo(joana, centro));
    }

    @Test
    void filialPrincipalDesativadaNaoAjusta() throws Exception {
        jdbc.update("update unidade set ativa = false where id = ?", centro.unidade().getId());
        ajustar(centro.admin()).andExpect(status().isForbidden());
    }

    private void consultar(Usuario quem, ResultMatcher esperado) throws Exception {
        como(quem, get(CARTEIRAS, estabelecimento(centro))).andExpect(esperado);
        como(quem, get(CARTEIRAS + "/{cliente}", estabelecimento(centro), joana)).andExpect(esperado);
        como(quem, get(EXTRATO, estabelecimento(centro), joana)).andExpect(esperado);
    }

    private ResultActions ajustar(Usuario quem) throws Exception {
        return como(quem, post(AJUSTES, estabelecimento(centro), joana),
                "{\"tipo\": \"CREDITO\", \"pontos\": 1, \"motivo\": \"cortesia\"}");
    }
}
