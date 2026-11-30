package br.ufpa.dsai.estilomarcado.catalogo.condicao;

import static org.hamcrest.Matchers.contains;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import java.math.BigDecimal;

import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.ResultActions;

/**
 * Faixa de preco do servico no catalogo publico e na descoberta de filiais:
 * do menor ao maior preco efetivo entre os profissionais ativos. O Corte custa
 * R$ 50,00 no catalogo.
 */
class FaixaDePrecoTest extends CenarioDeCondicoes {

    @Test
    void semPrecosPropriosAFaixaEOPrecoDoServico() throws Exception {
        catalogo()
                .andExpect(jsonPath("$.semCategoria[0].precoMinimo").value(50.0))
                .andExpect(jsonPath("$.semCategoria[0].precoMaximo").value(50.0));
        descoberta()
                .andExpect(jsonPath(filial() + ".precoMinimo", contains(50.0)))
                .andExpect(jsonPath(filial() + ".precoMaximo", contains(50.0)));
    }

    @Test
    void profissionalMaisCaroAbreAFaixaParaCima() throws Exception {
        condicao(centro.bruno(), new BigDecimal("80.00"), null, null);

        catalogo()
                .andExpect(jsonPath("$.semCategoria[0].preco").value(50.0))
                .andExpect(jsonPath("$.semCategoria[0].precoMinimo").value(50.0))
                .andExpect(jsonPath("$.semCategoria[0].precoMaximo").value(80.0));
        descoberta()
                .andExpect(jsonPath(filial() + ".precoMinimo", contains(50.0)))
                .andExpect(jsonPath(filial() + ".precoMaximo", contains(80.0)))
                .andExpect(jsonPath(filial() + ".servicos[0].precoMinimo", contains(50.0)));
    }

    @Test
    void profissionalMaisBaratoBaixaOAPartirDe() throws Exception {
        condicao(centro.ana(), new BigDecimal("35.00"), null, null);
        condicao(centro.bruno(), new BigDecimal("90.00"), null, null);

        catalogo()
                .andExpect(jsonPath("$.semCategoria[0].precoMinimo").value(35.0))
                .andExpect(jsonPath("$.semCategoria[0].precoMaximo").value(90.0));
        descoberta()
                .andExpect(jsonPath(filial() + ".precoMinimo", contains(35.0)))
                .andExpect(jsonPath(filial() + ".servicos[0].precoMinimo", contains(35.0)));
    }

    @Test
    void profissionalInativoNaoEntraNaFaixa() throws Exception {
        condicao(centro.bruno(), new BigDecimal("20.00"), null, null);
        jdbc.update("update profissional set ativo = false where id = ?", centro.bruno().getId());

        catalogo()
                .andExpect(jsonPath("$.semCategoria[0].precoMinimo").value(50.0))
                .andExpect(jsonPath("$.semCategoria[0].precoMaximo").value(50.0));
        descoberta().andExpect(jsonPath(filial() + ".precoMinimo", contains(50.0)));
    }

    @Test
    void faixaDaFilialJuntaOsServicosDela() throws Exception {
        var barba = servico(centro.unidade(), "Barba", 20, 0, centro.ana(), centro.bruno());
        jdbc.update("insert into condicao_profissional_servico(servico_id, profissional_id, preco) values (?, ?, 120)",
                barba.getId(), centro.bruno().getId());
        condicao(centro.ana(), new BigDecimal("30.00"), null, null);

        descoberta()
                .andExpect(jsonPath(filial() + ".precoMinimo", contains(30.0)))
                .andExpect(jsonPath(filial() + ".precoMaximo", contains(120.0)));
    }

    private ResultActions catalogo() throws Exception {
        return mvc.perform(get("/api/unidades/{id}/catalogo", centro.unidade().getId())).andExpect(status().isOk());
    }

    private ResultActions descoberta() throws Exception {
        return mvc.perform(get("/api/filiais/publicas")).andExpect(status().isOk());
    }

    private String filial() {
        return "$.itens[?(@.id == " + centro.unidade().getId() + ")]";
    }
}
