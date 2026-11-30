package br.ufpa.dsai.estilomarcado.fidelidade;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.LocalDateTime;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import br.ufpa.dsai.estilomarcado.autenticacao.model.Usuario;

/**
 * Pontos previstos de um atendimento. A regra 1 (10 por atendimento, 1 a cada
 * R$ 10 e 5 de bonus no Corte) vale desde 01/10; a Joana reserva o Corte de
 * R$ 50,00 com a Ana para segunda, 05/10, as 10:00.
 */
class PontosPrevistosTest extends CenarioDeFidelidade {

    static final LocalDateTime INICIO = SEGUNDA.atTime(10, 0);
    static final LocalDateTime DEPOIS = SEGUNDA.atTime(11, 0);

    Usuario joana;
    long atendimento;

    @BeforeEach
    void montar() throws Exception {
        montarEstabelecimentos();
        joana = cliente("Joana");
        publicar(centro.admin(), centro, """
                {"pontosPorAtendimento": 10, "pontosPorFaixa": 1, "valorDaFaixa": 10,
                 "bonus": [{"servicoId": %d, "pontos": 5}]}""".formatted(centro.corte().getId()))
                .andExpect(status().isCreated());
        atendimento = reserva(joana, INICIO);
    }

    @Test
    void atendimentoRealizadoSomaAsLinhasDaVersaoVigente() throws Exception {
        chegarEm(DEPOIS);
        registrar(atendimento, "REALIZADO");
        previstos(joana, atendimento).andExpect(status().isOk())
                .andExpect(jsonPath("$.atendimentoId").value(atendimento))
                .andExpect(jsonPath("$.status").value("REALIZADO"))
                .andExpect(jsonPath("$.inicio").value("2026-10-05T13:00:00Z"))
                .andExpect(jsonPath("$.versao").value(1))
                .andExpect(jsonPath("$.motivo").value("PONTUADO"))
                .andExpect(jsonPath("$.total").value(20))
                .andExpect(jsonPath("$.tetoAplicado").value(false))
                .andExpect(jsonPath("$.linhas.length()").value(3))
                .andExpect(jsonPath("$.linhas[0].tipo").value("ATENDIMENTO"))
                .andExpect(jsonPath("$.linhas[1].tipo").value("VALOR"))
                .andExpect(jsonPath("$.linhas[1].quantidade").value(5))
                .andExpect(jsonPath("$.linhas[2].tipo").value("BONUS_SERVICO"));
    }

    @Test
    void atendimentoAindaAgendadoNaoPontuaMasMostraAVersao() throws Exception {
        previstos(joana, atendimento).andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("AGENDADO"))
                .andExpect(jsonPath("$.versao").value(1))
                .andExpect(jsonPath("$.motivo").value("NAO_REALIZADO"))
                .andExpect(jsonPath("$.total").value(0))
                .andExpect(jsonPath("$.linhas.length()").value(0));
    }

    @Test
    void faltaNaoPontua() throws Exception {
        chegarEm(DEPOIS);
        registrar(atendimento, "NAO_COMPARECEU");
        previstos(centro.recepcao(), atendimento)
                .andExpect(jsonPath("$.motivo").value("NAO_REALIZADO"))
                .andExpect(jsonPath("$.total").value(0));
    }

    @Test
    void cancelamentoNaoPontua() throws Exception {
        como(joana, post("/api/agendamentos/{id}/cancelamentos", atendimento)).andExpect(status().isOk());
        previstos(joana, atendimento)
                .andExpect(jsonPath("$.status").value("CANCELADO"))
                .andExpect(jsonPath("$.motivo").value("NAO_REALIZADO"));
    }

    @Test
    void estabelecimentoSemRegraNaoPontua() throws Exception {
        Usuario pedro = cliente("Pedro");
        long noNorte = id(reservar(pedro, norte, norte.ana(), INICIO).andExpect(status().isCreated()).andReturn());
        chegarEm(DEPOIS);
        como(norte.recepcao(), post("/api/agendamentos/{id}/comparecimento", noNorte),
                "{\"resultado\":\"REALIZADO\"}").andExpect(status().isOk());
        previstos(pedro, noNorte).andExpect(status().isOk())
                .andExpect(jsonPath("$.versao").doesNotExist())
                .andExpect(jsonPath("$.motivo").value("SEM_REGRA"));
    }

    @Test
    void usaOPrecoAcordadoMesmoQueOCatalogoMude() throws Exception {
        jdbc.update("update servico set preco = 200 where id = ?", centro.corte().getId());
        chegarEm(DEPOIS);
        registrar(atendimento, "REALIZADO");
        previstos(joana, atendimento)
                .andExpect(jsonPath("$.linhas[1].quantidade").value(5))
                .andExpect(jsonPath("$.total").value(20));
    }

    @Test
    void quemPodeVerOAtendimentoVeOsPontos() throws Exception {
        previstos(joana, atendimento).andExpect(status().isOk());
        previstos(centro.recepcao(), atendimento).andExpect(status().isOk());
        previstos(centro.admin(), atendimento).andExpect(status().isOk());
        previstos(cliente("Pedro"), atendimento).andExpect(status().isNotFound());
        previstos(norte.recepcao(), atendimento).andExpect(status().isNotFound());
        previstos(centro.contaAna(), atendimento).andExpect(status().isForbidden());
        previstos(joana, 999_999L).andExpect(status().isNotFound());
    }
}
