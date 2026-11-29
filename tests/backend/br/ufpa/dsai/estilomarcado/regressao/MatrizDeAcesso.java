package br.ufpa.dsai.estilomarcado.regressao;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import java.util.Map;

import org.junit.jupiter.api.BeforeEach;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import br.ufpa.dsai.estilomarcado.autenticacao.model.Usuario;

/**
 * Base das matrizes de permissao: duas filiais (Centro e Norte), um cliente
 * com reserva no Centro, outro cliente sem reserva e as contas internas de
 * cada filial. Os testes informam o ator pelo nome usado nas tabelas
 * {@code @CsvSource}.
 */
public abstract class MatrizDeAcesso extends CenarioDeAgenda {

    protected Equipe centro;
    protected Equipe norte;
    protected Usuario dono;
    protected long reservaDoDono;
    private Map<String, Usuario> atores;

    @BeforeEach
    void atores() throws Exception {
        centro = equipe("Centro");
        norte = equipe("Norte");
        dono = cliente("Joana");
        reservaDoDono = id(reservar(dono, centro, centro.ana(), SEGUNDA.atTime(10, 0))
                .andExpect(status().isCreated()).andReturn());
        atores = Map.of(
                "DONO", dono,
                "OUTRO_CLIENTE", cliente("Pedro"),
                "PROFISSIONAL", centro.contaAna(),
                "PROFISSIONAL_NORTE", norte.contaAna(),
                "RECEPCAO", centro.recepcao(),
                "ADMIN", centro.admin(),
                "RECEPCAO_NORTE", norte.recepcao(),
                "ADMIN_NORTE", norte.admin());
    }

    /** Executa a requisicao como o ator; {@code ANONIMO} vai sem sessao, mas com CSRF. */
    protected ResultActions como(String ator, MockHttpServletRequestBuilder requisicao) throws Exception {
        if ("ANONIMO".equals(ator)) {
            return mvc.perform(requisicao.with(csrf()));
        }
        Usuario usuario = atores.get(ator);
        if (usuario == null) {
            throw new IllegalArgumentException("ator desconhecido: " + ator);
        }
        return como(usuario, requisicao);
    }

    protected ResultActions como(String ator, MockHttpServletRequestBuilder requisicao, String json) throws Exception {
        return como(ator, requisicao.contentType(MediaType.APPLICATION_JSON).content(json));
    }

    protected int responde(String ator, MockHttpServletRequestBuilder requisicao) throws Exception {
        return como(ator, requisicao).andReturn().getResponse().getStatus();
    }

    protected int responde(String ator, MockHttpServletRequestBuilder requisicao, String json) throws Exception {
        return como(ator, requisicao, json).andReturn().getResponse().getStatus();
    }
}
