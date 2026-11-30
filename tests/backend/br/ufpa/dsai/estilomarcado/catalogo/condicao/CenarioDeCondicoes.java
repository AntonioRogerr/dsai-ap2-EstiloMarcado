package br.ufpa.dsai.estilomarcado.catalogo.condicao;

import java.math.BigDecimal;

import org.junit.jupiter.api.BeforeEach;

import br.ufpa.dsai.estilomarcado.catalogo.model.Profissional;
import br.ufpa.dsai.estilomarcado.regressao.CenarioDeAgenda;

/**
 * Filial Centro do cenario da agenda (Ana e Bruno, Corte de 30 min por
 * R$ 50,00) e um atalho para gravar condicoes proprias de um profissional.
 */
abstract class CenarioDeCondicoes extends CenarioDeAgenda {

    Equipe centro;

    @BeforeEach
    void filialCentro() {
        centro = equipe("Centro");
    }

    void condicao(Profissional profissional, BigDecimal preco, Integer duracao, Integer intervalo) {
        jdbc.update("insert into condicao_profissional_servico(servico_id, profissional_id, preco, duracao_minutos,"
                        + " intervalo_minutos) values (?, ?, ?, ?, ?)",
                centro.corte().getId(), profissional.getId(), preco, duracao, intervalo);
    }
}
