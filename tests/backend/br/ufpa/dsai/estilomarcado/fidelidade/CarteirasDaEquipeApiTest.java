package br.ufpa.dsai.estilomarcado.fidelidade;

import static br.ufpa.dsai.estilomarcado.fidelidade.carteira.LancamentoDePontos.Tipo.CREDITO;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Duration;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.ResultActions;

import br.ufpa.dsai.estilomarcado.autenticacao.model.Usuario;

/**
 * Carteiras do estabelecimento, extrato com autor e ajuste manual. A Joana
 * tem 20 pontos do Corte realizado de segunda; o Bruno atendeu a Lia, que
 * ainda nao tem pontos.
 */
class CarteirasDaEquipeApiTest extends CenarioDeCarteira {

    static final String CARTEIRAS = BASE + "/carteiras";
    static final String CARTEIRA = CARTEIRAS + "/{cliente}";
    static final String EXTRATO = CARTEIRA + "/extrato";
    static final String AJUSTES = CARTEIRA + "/ajustes";

    long joana;
    long lia;

    @BeforeEach
    void montar() throws Exception {
        montarEstabelecimentos();
        publicarRegraDoCentro();
        long daJoana = reserva(cliente("Joana"), SEGUNDA.atTime(10, 0));
        long daLia = id(reservar(cliente("Lia"), centro, centro.bruno(), SEGUNDA.atTime(10, 0))
                .andExpect(status().isCreated()).andReturn());
        joana = clienteDo(daJoana);
        lia = clienteDo(daLia);
        chegarEm(SEGUNDA.atTime(11, 0));
        registrar(daJoana, "REALIZADO");
    }

    @Test
    void listaAsCarteirasPeloNomeDoCliente() throws Exception {
        ajustar(lia, centro, CREDITO, 3);
        como(recepcaoDoCentroSul, get(CARTEIRAS, estabelecimento(centro))).andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(2))
                .andExpect(jsonPath("$.itens[0].clienteNome").value("Joana"))
                .andExpect(jsonPath("$.itens[0].saldo").value(20))
                .andExpect(jsonPath("$.itens[1].clienteNome").value("Lia"))
                .andExpect(jsonPath("$.itens[1].saldo").value(3));
    }

    @Test
    void buscaPorParteDoNomeSemCaixa() throws Exception {
        ajustar(lia, centro, CREDITO, 3);
        como(centro.recepcao(), get(CARTEIRAS, estabelecimento(centro)).param("busca", "  jOa "))
                .andExpect(jsonPath("$.total").value(1))
                .andExpect(jsonPath("$.itens[0].clienteId").value(joana));
        como(centro.recepcao(), get(CARTEIRAS, estabelecimento(centro)).param("busca", "x".repeat(121)))
                .andExpect(status().isBadRequest());
    }

    @Test
    void listaSoAsCarteirasDoEstabelecimento() throws Exception {
        ajustar(clienteAvulso("Rita"), norte, CREDITO, 9);
        como(centro.admin(), get(CARTEIRAS, estabelecimento(centro)))
                .andExpect(jsonPath("$.total").value(1));
        como(norte.admin(), get(CARTEIRAS, estabelecimento(norte)))
                .andExpect(jsonPath("$.itens[0].clienteNome").value("Rita"));
    }

    @Test
    void carteiraDeClienteAtendidoSemPontosVemZerada() throws Exception {
        como(centro.recepcao(), get(CARTEIRA, estabelecimento(centro), lia)).andExpect(status().isOk())
                .andExpect(jsonPath("$.clienteNome").value("Lia"))
                .andExpect(jsonPath("$.estabelecimentoNome").value("Centro"))
                .andExpect(jsonPath("$.saldo").value(0));
        como(centro.recepcao(), get(EXTRATO, estabelecimento(centro), lia))
                .andExpect(jsonPath("$.itens.length()").value(0));
    }

    @Test
    void clienteNuncaAtendidoNoEstabelecimentoE404() throws Exception {
        long rita = clienteAvulso("Rita");
        como(centro.recepcao(), get(CARTEIRA, estabelecimento(centro), rita)).andExpect(status().isNotFound());
        como(centro.recepcao(), get(EXTRATO, estabelecimento(centro), rita)).andExpect(status().isNotFound());
        ajustar(centro.admin(), centro, rita, "CREDITO", 5, "cortesia").andExpect(status().isNotFound());
        como(norte.recepcao(), get(CARTEIRA, estabelecimento(norte), joana)).andExpect(status().isNotFound());
        como(centro.recepcao(), get(CARTEIRA, estabelecimento(centro), 999_999)).andExpect(status().isNotFound());
    }

    @Test
    void creditoManualEntraNoExtratoComOAutor() throws Exception {
        validade(centro, 30);
        ajustar(centro.admin(), centro, joana, "CREDITO", 15, "  aniversario  ").andExpect(status().isCreated())
                .andExpect(jsonPath("$.tipo").value("CREDITO"))
                .andExpect(jsonPath("$.origem").value("AJUSTE"))
                .andExpect(jsonPath("$.pontos").value(15))
                .andExpect(jsonPath("$.saldoApos").value(35))
                .andExpect(jsonPath("$.motivo").value("aniversario"))
                .andExpect(jsonPath("$.venceEm").value(RELOGIO.instant().plus(Duration.ofDays(30)).toString()))
                .andExpect(jsonPath("$.autorNome").value(centro.admin().getNome()));
        como(recepcaoDoCentroSul, get(EXTRATO, estabelecimento(centro), joana))
                .andExpect(jsonPath("$.carteira.saldo").value(35))
                .andExpect(jsonPath("$.itens[0].autorNome").value(centro.admin().getNome()))
                .andExpect(jsonPath("$.itens[1].autorNome").doesNotExist())
                .andExpect(jsonPath("$.itens[1].atendimento.servicoNome").value("Corte"));
    }

    @Test
    void debitoManualNaoPassaDoSaldo() throws Exception {
        ajustar(centro.admin(), centro, joana, "DEBITO", 21, "troca").andExpect(status().isConflict())
                .andExpect(jsonPath("$.codigo").value("SALDO_INSUFICIENTE"));
        ajustar(centro.admin(), centro, joana, "DEBITO", 20, "troca").andExpect(status().isCreated())
                .andExpect(jsonPath("$.pontos").value(-20))
                .andExpect(jsonPath("$.saldoApos").value(0))
                .andExpect(jsonPath("$.venceEm").doesNotExist());
        assertEquals(List.of(20L, -20L), pontosLancados(joana, centro));
    }

    @Test
    void ajustePrecisaDeTipoPontosEMotivoValidos() throws Exception {
        ajustar(centro.admin(), centro, joana, "ESTORNO", 5, "troca").andExpect(status().isBadRequest());
        ajustar(centro.admin(), centro, joana, "EXPIRACAO", 5, "troca").andExpect(status().isBadRequest());
        ajustar(centro.admin(), centro, joana, "CREDITO", 0, "troca").andExpect(status().isBadRequest());
        ajustar(centro.admin(), centro, joana, "CREDITO", 100_001, "troca").andExpect(status().isBadRequest());
        ajustar(centro.admin(), centro, joana, "CREDITO", 5, "  ab ").andExpect(status().isBadRequest());
        ajustar(centro.admin(), centro, joana, "CREDITO", 5, "x".repeat(501)).andExpect(status().isBadRequest());
        como(centro.admin(), post(AJUSTES, estabelecimento(centro), joana), "{\"pontos\": 5, \"motivo\": \"abc\"}")
                .andExpect(status().isBadRequest());
        como(centro.admin(), post(AJUSTES, estabelecimento(centro), joana), "{\"tipo\": \"CREDITO\", \"motivo\": \"abc\"}")
                .andExpect(status().isBadRequest());
        assertEquals(List.of(20L), pontosLancados(joana, centro));
        ajustar(centro.admin(), centro, joana, "CREDITO", 100_000, "x".repeat(500)).andExpect(status().isCreated());
    }

    @Test
    void ajusteAbreCarteiraDeClienteAtendidoSemPontos() throws Exception {
        ajustar(centro.admin(), centro, lia, "CREDITO", 4, "boas-vindas").andExpect(status().isCreated());
        assertEquals(4, saldo(lia, centro));
    }

    private ResultActions ajustar(Usuario quem, Equipe equipe, long cliente, String tipo, long pontos,
                                  String motivo) throws Exception {
        return como(quem, post(AJUSTES, estabelecimento(equipe), cliente),
                "{\"tipo\": \"%s\", \"pontos\": %d, \"motivo\": \"%s\"}".formatted(tipo, pontos, motivo));
    }
}
