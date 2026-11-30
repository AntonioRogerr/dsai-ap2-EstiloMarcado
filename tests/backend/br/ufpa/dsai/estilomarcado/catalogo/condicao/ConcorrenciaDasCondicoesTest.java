package br.ufpa.dsai.estilomarcado.catalogo.condicao;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

import br.ufpa.dsai.estilomarcado.regressao.Largada;

/**
 * Mudar as condicoes do Bruno e reservar com ele ao mesmo tempo. A reserva
 * grava as condicoes de antes (R$ 80,00 e 60 min) ou as de depois
 * (R$ 120,00 e 90 min), nunca preco de uma e duracao de outra.
 */
class ConcorrenciaDasCondicoesTest extends CenarioDeCondicoes {

    @Test
    void reservaSimultaneaAMudancaGravaAsCondicoesDeAntesOuDeDepois() throws Exception {
        for (int rodada = 0; rodada < 5; rodada++) {
            jdbc.update("delete from condicao_profissional_servico");
            condicao(centro.bruno(), new BigDecimal("80.00"), 60, null);
            LocalDateTime inicio = SEGUNDA.plusDays(rodada).atTime(9, 0);
            String nomeDoCliente = "Cliente " + rodada;

            List<Integer> respostas = Largada.disputar(2, i -> i == 0
                    ? como(centro.admin(), put("/api/servicos/{s}/profissionais/{p}/condicoes", centro.corte().getId(),
                            centro.bruno().getId()), "{\"preco\":120.00,\"duracaoMinutos\":90}")
                            .andReturn().getResponse().getStatus()
                    : reservar(cliente(nomeDoCliente), centro, centro.bruno(), inicio)
                            .andReturn().getResponse().getStatus());

            assertEquals(List.of(200, 201), respostas, "rodada " + rodada);
            Map<String, Object> gravado = jdbc.queryForMap(
                    "select preco_acordado, duracao_minutos from atendimento where inicio = ?", inicio);
            BigDecimal preco = (BigDecimal) gravado.get("preco_acordado");
            int duracao = ((Number) gravado.get("duracao_minutos")).intValue();
            boolean antes = preco.compareTo(new BigDecimal("80.00")) == 0 && duracao == 60;
            boolean depois = preco.compareTo(new BigDecimal("120.00")) == 0 && duracao == 90;
            assertTrue(antes || depois, "rodada " + rodada + ": R$ " + preco + " e " + duracao + " min");
        }
    }

    @Test
    void ocupacaoDaReservaSimultaneaUsaADuracaoQueElaGravou() throws Exception {
        condicao(centro.bruno(), new BigDecimal("80.00"), 60, null);
        LocalDateTime inicio = SEGUNDA.atTime(14, 0);

        Largada.disputar(2, i -> i == 0
                ? como(centro.admin(), put("/api/servicos/{s}/profissionais/{p}/condicoes", centro.corte().getId(),
                        centro.bruno().getId()), "{\"duracaoMinutos\":90}").andReturn().getResponse().getStatus()
                : reservar(cliente("Joana"), centro, centro.bruno(), inicio).andReturn().getResponse().getStatus());

        int duracaoGravada = jdbc.queryForObject("select duracao_minutos from atendimento where inicio = ?",
                Integer.class, inicio);
        int duracaoOcupada = jdbc.queryForObject("select o.duracao_minutos from agenda_ocupacao o"
                + " join atendimento a on a.id = o.origem_id and o.origem_tipo = 'ATENDIMENTO'"
                + " where a.inicio = ?", Integer.class, inicio);
        assertEquals(duracaoGravada, duracaoOcupada);
    }
}
