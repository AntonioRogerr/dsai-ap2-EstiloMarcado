package br.ufpa.dsai.estilomarcado.fidelidade;

import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.LocalDateTime;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import br.ufpa.dsai.estilomarcado.autenticacao.model.Usuario;

/**
 * Credito ao registrar o atendimento como realizado e estorno quando o
 * registro e corrigido. A regra do Centro da 20 pontos ao Corte de R$ 50,00;
 * a Joana reserva o Corte com a Ana para segunda, 05/10, as 10:00.
 */
class CreditoAoComparecimentoTest extends CenarioDeCarteira {

    static final LocalDateTime INICIO = SEGUNDA.atTime(10, 0);
    static final LocalDateTime DEPOIS = SEGUNDA.atTime(11, 0);

    Usuario joana;
    long atendimento;
    long cliente;

    @BeforeEach
    void montar() throws Exception {
        montarEstabelecimentos();
        publicarRegraDoCentro();
        joana = cliente("Joana");
        atendimento = reserva(joana, INICIO);
        cliente = clienteDo(atendimento);
        chegarEm(DEPOIS);
    }

    @Test
    void realizadoCreditaOsPontosDaVersaoVigenteNoInicio() throws Exception {
        registrar(atendimento, "REALIZADO");
        assertEquals(20, saldo(cliente, centro));
        assertEquals(List.of("CREDITO"), tiposLancados(cliente, centro));
        assertEquals(atendimento, jdbc.queryForObject("select atendimento_id from lancamento_pontos", Long.class));
        assertEquals(1, contar("""
                select v.numero from lancamento_pontos l join regra_fidelidade_versao v on v.id = l.versao_regra_id"""));
        assertEquals("ATENDIMENTO", jdbc.queryForObject("select origem from lancamento_pontos", String.class));
    }

    @Test
    void creditoGuardaOEventoDoRegistro() throws Exception {
        registrar(atendimento, "REALIZADO");
        long evento = jdbc.queryForObject("""
                select id from agendamento_evento where atendimento_id = ? order by id desc limit 1""", Long.class,
                atendimento);
        assertEquals(evento, jdbc.queryForObject("select evento_id from lancamento_pontos", Long.class));
    }

    @Test
    void faltaNaoCreditaNemCriaCarteira() throws Exception {
        registrar(atendimento, "NAO_COMPARECEU");
        assertEquals(0, contar("select count(*) from carteira_pontos"));
        assertEquals(0, contar("select count(*) from lancamento_pontos"));
    }

    @Test
    void correcaoParaFaltaEstornaOCredito() throws Exception {
        registrar(atendimento, "REALIZADO");
        corrigir(atendimento, "NAO_COMPARECEU");
        assertEquals(0, saldo(cliente, centro));
        assertEquals(List.of(20L, -20L), pontosLancados(cliente, centro));
        assertEquals(List.of("CREDITO", "ESTORNO"), tiposLancados(cliente, centro));
        long credito = jdbc.queryForObject("select id from lancamento_pontos where tipo = 'CREDITO'", Long.class);
        assertEquals(credito, jdbc.queryForObject("select estorna_id from lancamento_pontos where tipo = 'ESTORNO'",
                Long.class));
        assertEquals(List.of(0L), restantes(cliente, centro));
    }

    @Test
    void voltarParaRealizadoCreditaDeNovoPelaMesmaVersao() throws Exception {
        registrar(atendimento, "REALIZADO");
        corrigir(atendimento, "NAO_COMPARECEU");
        corrigir(atendimento, "REALIZADO");
        assertEquals(20, saldo(cliente, centro));
        assertEquals(List.of("CREDITO", "ESTORNO", "CREDITO"), tiposLancados(cliente, centro));
        assertEquals(1, contar("select count(distinct versao_regra_id) from lancamento_pontos"));
        assertLotesBatemComOSaldo(cliente, centro);
    }

    @Test
    void faltaCorrigidaParaRealizadoCredita() throws Exception {
        registrar(atendimento, "NAO_COMPARECEU");
        corrigir(atendimento, "REALIZADO");
        assertEquals(20, saldo(cliente, centro));
        assertEquals(List.of("CREDITO"), tiposLancados(cliente, centro));
    }

    @Test
    void atendimentoSemRegraNaoGeraLancamento() throws Exception {
        chegarEm(SEGUNDA.atTime(9, 0));
        long doNorte = id(reservar(cliente("Lia"), norte, norte.ana(), INICIO).andExpect(status().isCreated())
                .andReturn());
        chegarEm(DEPOIS);
        como(norte.recepcao(), org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post(
                "/api/agendamentos/{id}/comparecimento", doNorte), "{\"resultado\":\"REALIZADO\"}")
                .andExpect(status().isOk());
        assertEquals(0, contar("select count(*) from lancamento_pontos"));
        assertEquals(0, contar("select count(*) from carteira_pontos"));
    }

    @Test
    void clienteAvulsoDaRecepcaoTambemAcumula() throws Exception {
        chegarEm(SEGUNDA.atTime(9, 0));
        long avulso = id(reservar(centro.recepcao(), centro, centro.bruno(), INICIO).andExpect(status().isCreated())
                .andReturn());
        chegarEm(DEPOIS);
        registrar(avulso, "REALIZADO");
        assertEquals(20, saldo(clienteDo(avulso), centro));
    }

    @Test
    void estornoDePontosGastosDeixaSaldoNegativoEOProximoCreditoCobre() throws Exception {
        long segundo = reservaDaJoanaAmanha();
        registrar(atendimento, "REALIZADO");
        ajustar(cliente, centro, br.ufpa.dsai.estilomarcado.fidelidade.carteira.LancamentoDePontos.Tipo.DEBITO, 15);
        corrigir(atendimento, "NAO_COMPARECEU");
        assertEquals(-15, saldo(cliente, centro));
        assertLotesBatemComOSaldo(cliente, centro);

        chegarEm(SEGUNDA.plusDays(1).atTime(11, 0));
        registrar(segundo, "REALIZADO");
        assertEquals(5, saldo(cliente, centro));
        assertEquals(List.of(0L, 5L), restantes(cliente, centro));
        assertEquals(5, contar("select pontos from lote_pontos order by id desc limit 1"));
    }

    @Test
    void creditoQueSoCobreODeficitNaoAbreLote() throws Exception {
        long outro = reservaDaJoanaAmanha();
        registrar(atendimento, "REALIZADO");
        ajustar(cliente, centro, br.ufpa.dsai.estilomarcado.fidelidade.carteira.LancamentoDePontos.Tipo.DEBITO, 20);
        corrigir(atendimento, "NAO_COMPARECEU");
        assertEquals(-20, saldo(cliente, centro));
        chegarEm(SEGUNDA.plusDays(1).atTime(11, 0));
        registrar(outro, "REALIZADO");
        assertEquals(0, saldo(cliente, centro));
        assertEquals(1, contar("select count(*) from lote_pontos"));
    }

    private long reservaDaJoanaAmanha() throws Exception {
        chegarEm(SEGUNDA.atTime(9, 0));
        long outro = reserva(joana, SEGUNDA.plusDays(1).atTime(10, 0));
        chegarEm(DEPOIS);
        return outro;
    }
}
