package br.ufpa.dsai.estilomarcado.fidelidade;

import static br.ufpa.dsai.estilomarcado.fidelidade.carteira.LancamentoDePontos.Tipo.CREDITO;
import static br.ufpa.dsai.estilomarcado.fidelidade.carteira.LancamentoDePontos.Tipo.DEBITO;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Instant;
import java.time.LocalDate;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.ResultActions;

import br.ufpa.dsai.estilomarcado.autenticacao.model.Usuario;

/**
 * Painel de pontos do Centro. A Joana tem o Corte de segunda, 05/10, as 10:00
 * registrado como realizado as 11:00 (20 pontos da regra do Centro).
 */
class PainelDePontosApiTest extends CenarioDeCarteira {

    static final String PAINEL = BASE + "/painel";
    static final LocalDate DOMINGO = SEGUNDA.minusDays(1);
    static final LocalDate TERCA = SEGUNDA.plusDays(1);

    long atendimento;
    long joana;

    @BeforeEach
    void montar() throws Exception {
        montarEstabelecimentos();
        publicarRegraDoCentro();
        atendimento = reserva(cliente("Joana"), SEGUNDA.atTime(10, 0));
        joana = clienteDo(atendimento);
        chegarEm(SEGUNDA.atTime(11, 0));
        registrar(atendimento, "REALIZADO");
    }

    @Test
    void movimentoDoPeriodoPorTipoEPorDia() throws Exception {
        long lia = clienteAvulso("Lia");
        ajustar(lia, centro, CREDITO, 5);
        ajustar(joana, centro, DEBITO, 3);
        painel(centro.recepcao(), DOMINGO, TERCA).andExpect(status().isOk())
                .andExpect(jsonPath("$.de").value("2026-10-04"))
                .andExpect(jsonPath("$.ate").value("2026-10-06"))
                .andExpect(jsonPath("$.fusoHorario").value("America/Sao_Paulo"))
                .andExpect(jsonPath("$.total.creditados").value(25))
                .andExpect(jsonPath("$.total.creditadosPorAtendimento").value(20))
                .andExpect(jsonPath("$.total.creditadosPorAjuste").value(5))
                .andExpect(jsonPath("$.total.debitados").value(3))
                .andExpect(jsonPath("$.total.liquido").value(22))
                .andExpect(jsonPath("$.total.lancamentos").value(3))
                .andExpect(jsonPath("$.total.atendimentosCreditados").value(1))
                .andExpect(jsonPath("$.porDia.length()").value(3))
                .andExpect(jsonPath("$.porDia[0].data").value("2026-10-04"))
                .andExpect(jsonPath("$.porDia[0].movimento.lancamentos").value(0))
                .andExpect(jsonPath("$.porDia[1].movimento.creditados").value(25))
                .andExpect(jsonPath("$.porDia[2].movimento.lancamentos").value(0));
    }

    @Test
    void estornoEntraNoDiaDaCorrecao() throws Exception {
        chegarEm(TERCA.atTime(9, 0));
        corrigir(atendimento, "NAO_COMPARECEU");
        painel(centro.admin(), SEGUNDA, TERCA)
                .andExpect(jsonPath("$.total.estornados").value(20))
                .andExpect(jsonPath("$.total.liquido").value(0))
                .andExpect(jsonPath("$.porDia[0].movimento.creditados").value(20))
                .andExpect(jsonPath("$.porDia[1].movimento.estornados").value(20));
    }

    @Test
    void lancamentoDaNoiteContaNoDiaLocal() throws Exception {
        RELOGIO.irPara(Instant.parse("2026-10-06T02:30:00Z"));
        ajustar(joana, centro, CREDITO, 7);
        painel(centro.admin(), SEGUNDA, SEGUNDA)
                .andExpect(jsonPath("$.total.creditadosPorAjuste").value(7))
                .andExpect(jsonPath("$.porDia.length()").value(1));
        painel(centro.admin(), TERCA, TERCA).andExpect(jsonPath("$.total.lancamentos").value(0));
    }

    @Test
    void oDiaSegueOFusoDaFilialPrincipal() throws Exception {
        jdbc.update("update unidade set fuso_horario = 'Pacific/Kiritimati' where id = ?", centro.unidade().getId());
        painel(centro.admin(), SEGUNDA, SEGUNDA)
                .andExpect(jsonPath("$.fusoHorario").value("Pacific/Kiritimati"))
                .andExpect(jsonPath("$.total.lancamentos").value(0));
        painel(centro.admin(), TERCA, TERCA).andExpect(jsonPath("$.total.creditados").value(20));
    }

    @Test
    void situacaoDeAgoraNaoDependeDoPeriodo() throws Exception {
        ajustar(joana, centro, DEBITO, 15);
        corrigir(atendimento, "NAO_COMPARECEU");
        validade(centro, 10);
        long rita = clienteAvulso("Rita");
        ajustar(rita, centro, CREDITO, 30);
        validade(centro, 60);
        long lia = clienteAvulso("Lia");
        ajustar(lia, centro, CREDITO, 5);
        ajustar(clienteAvulso("Bia"), norte, CREDITO, 99);
        painel(centro.admin(), HOJE.minusDays(60), HOJE.minusDays(50))
                .andExpect(jsonPath("$.total.lancamentos").value(0))
                .andExpect(jsonPath("$.agora.emCirculacao").value(35))
                .andExpect(jsonPath("$.agora.saldoNegativo").value(-15))
                .andExpect(jsonPath("$.agora.carteiras").value(3))
                .andExpect(jsonPath("$.agora.carteirasComSaldo").value(2))
                .andExpect(jsonPath("$.agora.vencendo").value(30))
                .andExpect(jsonPath("$.agora.maioresSaldos.length()").value(2))
                .andExpect(jsonPath("$.agora.maioresSaldos[0].clienteNome").value("Rita"))
                .andExpect(jsonPath("$.agora.maioresSaldos[0].saldo").value(30))
                .andExpect(jsonPath("$.agora.maioresSaldos[1].clienteId").value(lia));
    }

    @Test
    void maioresSaldosSaoOsCincoMaiores() throws Exception {
        for (int i = 1; i <= 6; i++) {
            ajustar(clienteAvulso("Cliente " + i), centro, CREDITO, i * 10L);
        }
        painel(centro.admin(), SEGUNDA, SEGUNDA)
                .andExpect(jsonPath("$.agora.maioresSaldos.length()").value(5))
                .andExpect(jsonPath("$.agora.maioresSaldos[0].saldo").value(60))
                .andExpect(jsonPath("$.agora.maioresSaldos[4].saldo").value(20));
    }

    @Test
    void periodoInvalidoE400() throws Exception {
        painel(centro.admin(), TERCA, SEGUNDA).andExpect(status().isBadRequest());
        painel(centro.admin(), SEGUNDA, SEGUNDA.plusDays(92)).andExpect(status().isBadRequest());
        painel(centro.admin(), SEGUNDA, SEGUNDA.plusDays(91)).andExpect(status().isOk());
        como(centro.admin(), get(PAINEL, estabelecimento(centro))).andExpect(status().isBadRequest());
    }

    @Test
    void soAEquipeDoEstabelecimentoVe() throws Exception {
        painel(recepcaoDoCentroSul, SEGUNDA, SEGUNDA).andExpect(status().isOk());
        painel(adminDoCentroSul, SEGUNDA, SEGUNDA).andExpect(status().isOk());
        painel(centro.contaAna(), SEGUNDA, SEGUNDA).andExpect(status().isForbidden());
        painel(cliente("Lia"), SEGUNDA, SEGUNDA).andExpect(status().isForbidden());
        painel(norte.admin(), SEGUNDA, SEGUNDA).andExpect(status().isNotFound());
    }

    private ResultActions painel(Usuario quem, LocalDate de, LocalDate ate) throws Exception {
        return como(quem, get(PAINEL, estabelecimento(centro)).param("de", de.toString()).param("ate", ate.toString()));
    }
}
