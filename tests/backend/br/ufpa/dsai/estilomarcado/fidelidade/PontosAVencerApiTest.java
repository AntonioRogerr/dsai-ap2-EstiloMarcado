package br.ufpa.dsai.estilomarcado.fidelidade;

import static br.ufpa.dsai.estilomarcado.fidelidade.carteira.LancamentoDePontos.Tipo.CREDITO;
import static br.ufpa.dsai.estilomarcado.fidelidade.carteira.LancamentoDePontos.Tipo.DEBITO;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Duration;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.ResultActions;

import br.ufpa.dsai.estilomarcado.autenticacao.model.Usuario;

/** Clientes do Centro com pontos que vencem nos proximos dias. */
class PontosAVencerApiTest extends CenarioDeCarteira {

    static final String VENCIMENTOS = BASE + "/vencimentos";

    long joana;
    long lia;

    @BeforeEach
    void montar() {
        montarEstabelecimentos();
        joana = clienteAvulso("Joana");
        lia = clienteAvulso("Lia");
        jdbc.update("update cliente set telefone_contato = '91999990000' where id = ?", lia);
    }

    @Test
    void listaOsClientesPeloPrimeiroVencimento() throws Exception {
        validade(centro, 20);
        ajustar(joana, centro, CREDITO, 30);
        validade(centro, 10);
        ajustar(lia, centro, CREDITO, 8);
        vencimentos(centro.recepcao(), null).andExpect(status().isOk())
                .andExpect(jsonPath("$.dias").value(30))
                .andExpect(jsonPath("$.ate").value(AGORA.plus(Duration.ofDays(30)).toString()))
                .andExpect(jsonPath("$.total").value(2))
                .andExpect(jsonPath("$.pontos").value(38))
                .andExpect(jsonPath("$.itens[0].clienteNome").value("Lia"))
                .andExpect(jsonPath("$.itens[0].telefoneContato").value("91999990000"))
                .andExpect(jsonPath("$.itens[0].pontos").value(8))
                .andExpect(jsonPath("$.itens[0].primeiroVencimento").value(AGORA.plus(Duration.ofDays(10)).toString()))
                .andExpect(jsonPath("$.itens[1].clienteId").value(joana))
                .andExpect(jsonPath("$.itens[1].telefoneContato").doesNotExist())
                .andExpect(jsonPath("$.itens[1].saldo").value(30));
    }

    @Test
    void soEntramOsPontosDentroDoPrazo() throws Exception {
        validade(centro, 10);
        ajustar(joana, centro, CREDITO, 30);
        validade(centro, 60);
        ajustar(joana, centro, CREDITO, 20);
        validade(centro, null);
        ajustar(joana, centro, CREDITO, 5);
        vencimentos(centro.admin(), 30)
                .andExpect(jsonPath("$.itens[0].pontos").value(30))
                .andExpect(jsonPath("$.itens[0].saldo").value(55));
        vencimentos(centro.admin(), 60).andExpect(jsonPath("$.itens[0].pontos").value(50));
        vencimentos(centro.admin(), 9).andExpect(jsonPath("$.total").value(0))
                .andExpect(jsonPath("$.pontos").value(0))
                .andExpect(jsonPath("$.itens.length()").value(0));
    }

    @Test
    void pontosJaGastosNaoEntram() throws Exception {
        validade(centro, 10);
        ajustar(joana, centro, CREDITO, 30);
        ajustar(joana, centro, DEBITO, 25);
        vencimentos(centro.admin(), 30).andExpect(jsonPath("$.itens[0].pontos").value(5));
        ajustar(joana, centro, DEBITO, 5);
        vencimentos(centro.admin(), 30).andExpect(jsonPath("$.total").value(0));
    }

    @Test
    void loteVencidoAindaNaoExpiradoEntra() throws Exception {
        validade(centro, 1);
        ajustar(joana, centro, CREDITO, 12);
        RELOGIO.irPara(AGORA.plus(Duration.ofDays(3)));
        vencimentos(centro.admin(), 1).andExpect(jsonPath("$.itens[0].pontos").value(12));
    }

    @Test
    void soOsClientesDoEstabelecimento() throws Exception {
        validade(centro, 10);
        validade(norte, 10);
        ajustar(joana, norte, CREDITO, 9);
        vencimentos(centro.admin(), 30).andExpect(jsonPath("$.total").value(0));
    }

    @Test
    void paginaPeloTamanhoPedido() throws Exception {
        validade(centro, 10);
        for (int i = 1; i <= 3; i++) {
            ajustar(clienteAvulso("Cliente " + i), centro, CREDITO, i);
        }
        como(centro.admin(), get(VENCIMENTOS, estabelecimento(centro)).param("tamanho", "2").param("pagina", "1"))
                .andExpect(jsonPath("$.total").value(3))
                .andExpect(jsonPath("$.totalPaginas").value(2))
                .andExpect(jsonPath("$.pontos").value(6))
                .andExpect(jsonPath("$.itens.length()").value(1))
                .andExpect(jsonPath("$.itens[0].clienteNome").value("Cliente 3"));
    }

    @Test
    void prazoDeUmA365Dias() throws Exception {
        vencimentos(centro.admin(), 0).andExpect(status().isBadRequest());
        vencimentos(centro.admin(), 366).andExpect(status().isBadRequest());
        vencimentos(centro.admin(), 365).andExpect(status().isOk());
        vencimentos(centro.admin(), 1).andExpect(status().isOk());
    }

    @Test
    void soAEquipeDoEstabelecimentoVe() throws Exception {
        vencimentos(recepcaoDoCentroSul, null).andExpect(status().isOk());
        vencimentos(centro.contaAna(), null).andExpect(status().isForbidden());
        vencimentos(cliente("Rita"), null).andExpect(status().isForbidden());
        vencimentos(norte.recepcao(), null).andExpect(status().isNotFound());
    }

    private ResultActions vencimentos(Usuario quem, Integer dias) throws Exception {
        var pedido = get(VENCIMENTOS, estabelecimento(centro));
        if (dias != null) {
            pedido.param("dias", dias.toString());
        }
        return como(quem, pedido);
    }
}
