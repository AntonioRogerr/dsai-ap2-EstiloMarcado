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

/**
 * Carteiras e extrato do cliente. A Joana tem o Corte de segunda, 05/10, as
 * 10:00 registrado como realizado: 20 pontos da regra do Centro.
 */
class CarteirasDoClienteApiTest extends CenarioDeCarteira {

    static final String CARTEIRAS = "/api/fidelidade/carteiras";
    static final String EXTRATO = CARTEIRAS + "/{id}/extrato";

    Usuario joana;
    long atendimento;
    long cliente;

    @BeforeEach
    void montar() throws Exception {
        montarEstabelecimentos();
        publicarRegraDoCentro();
        joana = cliente("Joana");
        atendimento = reserva(joana, SEGUNDA.atTime(10, 0));
        cliente = clienteDo(atendimento);
        chegarEm(SEGUNDA.atTime(11, 0));
    }

    @Test
    void clienteVeASuaCarteiraComOSaldo() throws Exception {
        registrar(atendimento, "REALIZADO");
        como(joana, get(CARTEIRAS)).andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].estabelecimentoId").value(estabelecimento(centro)))
                .andExpect(jsonPath("$[0].estabelecimentoNome").value("Centro"))
                .andExpect(jsonPath("$[0].clienteId").value(cliente))
                .andExpect(jsonPath("$[0].saldo").value(20))
                .andExpect(jsonPath("$[0].vencendo").value(0))
                .andExpect(jsonPath("$[0].proximoVencimento").doesNotExist());
    }

    @Test
    void clienteSemPontosRecebeListaVazia() throws Exception {
        como(joana, get(CARTEIRAS)).andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(0));
        como(cliente("Lia"), get(CARTEIRAS)).andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(0));
    }

    @Test
    void avisaOsPontosQueVencemNosProximosTrintaDias() throws Exception {
        validade(centro, 20);
        registrar(atendimento, "REALIZADO");
        validade(centro, 60);
        ajustar(cliente, centro, CREDITO, 7);
        String vence = RELOGIO.instant().plus(Duration.ofDays(20)).toString();
        como(joana, get(CARTEIRAS))
                .andExpect(jsonPath("$[0].saldo").value(27))
                .andExpect(jsonPath("$[0].vencendo").value(20))
                .andExpect(jsonPath("$[0].proximoVencimento").value(vence));
    }

    @Test
    void carteirasDeVariosEstabelecimentosPeloNome() throws Exception {
        registrar(atendimento, "REALIZADO");
        ajustar(cliente, norte, CREDITO, 3);
        como(joana, get(CARTEIRAS))
                .andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[0].estabelecimentoNome").value("Centro"))
                .andExpect(jsonPath("$[1].estabelecimentoNome").value("Norte"))
                .andExpect(jsonPath("$[1].saldo").value(3));
    }

    @Test
    void extratoVaiDoMaisNovoParaOMaisAntigoComOAtendimento() throws Exception {
        validade(centro, 90);
        registrar(atendimento, "REALIZADO");
        corrigir(atendimento, "NAO_COMPARECEU");
        extrato(joana, centro).andExpect(status().isOk())
                .andExpect(jsonPath("$.carteira.saldo").value(0))
                .andExpect(jsonPath("$.total").value(2))
                .andExpect(jsonPath("$.itens[0].tipo").value("ESTORNO"))
                .andExpect(jsonPath("$.itens[0].pontos").value(-20))
                .andExpect(jsonPath("$.itens[0].saldoApos").value(0))
                .andExpect(jsonPath("$.itens[0].venceEm").doesNotExist())
                .andExpect(jsonPath("$.itens[1].tipo").value("CREDITO"))
                .andExpect(jsonPath("$.itens[1].origem").value("ATENDIMENTO"))
                .andExpect(jsonPath("$.itens[1].pontos").value(20))
                .andExpect(jsonPath("$.itens[1].versao").value(1))
                .andExpect(jsonPath("$.itens[1].atendimento.id").value(atendimento))
                .andExpect(jsonPath("$.itens[1].atendimento.servicoNome").value("Corte"))
                .andExpect(jsonPath("$.itens[1].atendimento.inicio").value("2026-10-05T13:00:00Z"))
                .andExpect(jsonPath("$.itens[1].venceEm").value(
                        RELOGIO.instant().plus(Duration.ofDays(90)).toString()));
    }

    @Test
    void extratoDoClienteNaoMostraQuemFezOAjuste() throws Exception {
        ajustar(cliente, centro, CREDITO, 5);
        extrato(joana, centro)
                .andExpect(jsonPath("$.itens[0].origem").value("AJUSTE"))
                .andExpect(jsonPath("$.itens[0].motivo").value("ajuste de teste"))
                .andExpect(jsonPath("$.itens[0].autorNome").doesNotExist());
    }

    @Test
    void extratoPaginaEFiltraPorTipo() throws Exception {
        ajustar(cliente, centro, CREDITO, 5);
        ajustar(cliente, centro, CREDITO, 6);
        ajustar(cliente, centro, DEBITO, 4);
        como(joana, get(EXTRATO, estabelecimento(centro)).param("tamanho", "2"))
                .andExpect(jsonPath("$.itens.length()").value(2))
                .andExpect(jsonPath("$.total").value(3))
                .andExpect(jsonPath("$.totalPaginas").value(2))
                .andExpect(jsonPath("$.itens[0].pontos").value(-4));
        como(joana, get(EXTRATO, estabelecimento(centro)).param("tamanho", "2").param("pagina", "1"))
                .andExpect(jsonPath("$.pagina").value(1))
                .andExpect(jsonPath("$.itens.length()").value(1))
                .andExpect(jsonPath("$.itens[0].pontos").value(5));
        como(joana, get(EXTRATO, estabelecimento(centro)).param("tipo", "CREDITO"))
                .andExpect(jsonPath("$.total").value(2))
                .andExpect(jsonPath("$.carteira.saldo").value(7));
    }

    @Test
    void paginacaoForaDosLimitesE400() throws Exception {
        como(joana, get(EXTRATO, estabelecimento(centro)).param("tamanho", "0")).andExpect(status().isBadRequest());
        como(joana, get(EXTRATO, estabelecimento(centro)).param("tamanho", "101"))
                .andExpect(status().isBadRequest());
        como(joana, get(EXTRATO, estabelecimento(centro)).param("pagina", "-1")).andExpect(status().isBadRequest());
        como(joana, get(EXTRATO, estabelecimento(centro)).param("tipo", "BONUS")).andExpect(status().isBadRequest());
    }

    @Test
    void extratoSemCarteiraVemVazioComSaldoZero() throws Exception {
        extrato(joana, norte).andExpect(status().isOk())
                .andExpect(jsonPath("$.carteira.estabelecimentoNome").value("Norte"))
                .andExpect(jsonPath("$.carteira.saldo").value(0))
                .andExpect(jsonPath("$.itens.length()").value(0))
                .andExpect(jsonPath("$.total").value(0));
    }

    @Test
    void estabelecimentoInexistenteE404() throws Exception {
        como(joana, get(EXTRATO, 999_999)).andExpect(status().isNotFound());
    }

    @Test
    void clienteSoVeAPropriaCarteira() throws Exception {
        registrar(atendimento, "REALIZADO");
        Usuario lia = cliente("Lia");
        como(lia, get(CARTEIRAS)).andExpect(jsonPath("$.length()").value(0));
        extrato(lia, centro).andExpect(jsonPath("$.itens.length()").value(0))
                .andExpect(jsonPath("$.carteira.saldo").value(0));
    }

    @Test
    void equipeNaoUsaAsRotasDoCliente() throws Exception {
        como(centro.recepcao(), get(CARTEIRAS)).andExpect(status().isForbidden());
        como(centro.admin(), get(EXTRATO, estabelecimento(centro))).andExpect(status().isForbidden());
        como(centro.contaAna(), get(CARTEIRAS)).andExpect(status().isForbidden());
    }

    private ResultActions extrato(Usuario quem, Equipe equipe) throws Exception {
        return como(quem, get(EXTRATO, estabelecimento(equipe)));
    }
}
