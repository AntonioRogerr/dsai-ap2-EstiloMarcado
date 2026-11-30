package br.ufpa.dsai.estilomarcado.fidelidade;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.LocalDateTime;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataIntegrityViolationException;

import br.ufpa.dsai.estilomarcado.autenticacao.model.Usuario;
import br.ufpa.dsai.estilomarcado.catalogo.model.Servico;

/**
 * Bonus por categoria de ponta a ponta. No Centro, o Corte esta na categoria
 * Cabelo; a Barba nao tem categoria. O Norte tem a categoria Rosto.
 */
class CategoriaNaFidelidadeTest extends CenarioDeFidelidade {

    long cabelo;
    long rosto;
    long barba;
    Servico servicoBarba;

    @BeforeEach
    void montar() {
        montarEstabelecimentos();
        cabelo = categoria(centro, "Cabelo");
        rosto = categoria(norte, "Rosto");
        jdbc.update("update servico set categoria_id = ? where id = ?", cabelo, centro.corte().getId());
        servicoBarba = servico(centro.unidade(), "Barba", 30, 0, centro.ana());
        barba = servicoBarba.getId();
    }

    long categoria(Equipe equipe, String nome) {
        return jdbc.queryForObject("insert into categoria_servico(unidade_id, nome) values (?, ?) returning id",
                Long.class, equipe.unidade().getId(), nome);
    }

    String regraComCategoria(long categoria) {
        return "{\"pontosPorAtendimento\": 10, \"bonus\": [{\"categoriaId\": %d, \"pontos\": 4}]}".formatted(categoria);
    }

    @Test
    void publicaBonusDeCategoriaComONomeGravado() throws Exception {
        publicar(centro.admin(), centro, regraComCategoria(cabelo)).andExpect(status().isCreated())
                .andExpect(jsonPath("$.bonus[0].categoriaId").value(cabelo))
                .andExpect(jsonPath("$.bonus[0].categoriaNome").value("Cabelo"))
                .andExpect(jsonPath("$.bonus[0].servicoId").doesNotExist());
        jdbc.update("update categoria_servico set nome = 'Cabelos' where id = ?", cabelo);
        historico(centro.admin(), centro).andExpect(jsonPath("$[0].bonus[0].categoriaNome").value("Cabelo"));
    }

    @Test
    void resumoPublicoMostraOBonusDaCategoriaSemSessao() throws Exception {
        publicar(centro.admin(), centro, regraComCategoria(cabelo)).andExpect(status().isCreated());
        mvc.perform(get(BASE + "/publica", estabelecimento(centro))).andExpect(status().isOk())
                .andExpect(jsonPath("$.bonus[0].categoriaNome").value("Cabelo"))
                .andExpect(jsonPath("$.bonus[0].pontos").value(4))
                .andExpect(jsonPath("$.bonus[0].servicoNome").doesNotExist());
    }

    @Test
    void categoriaDeOutroEstabelecimentoERecusada() throws Exception {
        publicar(centro.admin(), centro, regraComCategoria(rosto)).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.mensagem").value("categoria " + rosto + " nao pertence ao estabelecimento"));
        publicar(centro.admin(), centro, regraComCategoria(999_999L)).andExpect(status().isBadRequest());
        assertEquals(0, contar("select count(*) from regra_fidelidade_versao"));
    }

    @Test
    void bonusComDoisAlvosOuCategoriaComVariacaoERecusado() throws Exception {
        publicar(centro.admin(), centro, "{\"bonus\": [{\"servicoId\": %d, \"categoriaId\": %d, \"pontos\": 4}]}"
                .formatted(barba, cabelo)).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.mensagem").value("o bonus vale para um servico ou para uma categoria, nao os dois"));
        publicar(centro.admin(), centro, "{\"bonus\": [{\"categoriaId\": %d, \"variacaoId\": 1, \"pontos\": 4}]}"
                .formatted(cabelo)).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.mensagem").value("bonus de categoria nao leva variacao"));
        publicar(centro.admin(), centro, "{\"bonus\": [{\"categoriaId\": %d, \"pontos\": 4}, {\"categoriaId\": %d, \"pontos\": 5}]}"
                .formatted(cabelo, cabelo)).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.mensagem").value("bonus repetido para a categoria " + cabelo));
    }

    @Test
    void atendimentoRealizadoDeServicoDaCategoriaRecebeOBonus() throws Exception {
        publicar(centro.admin(), centro, regraComCategoria(cabelo)).andExpect(status().isCreated());
        Usuario joana = cliente("Joana");
        long corte = reserva(joana, SEGUNDA.atTime(10, 0));
        long semCategoria = id(reservar(joana, centro, servicoBarba, centro.ana(), SEGUNDA.atTime(11, 0),
                UUID.randomUUID()).andExpect(status().isCreated()).andReturn());
        chegarEm(LocalDateTime.of(2026, 10, 5, 12, 0));
        registrar(corte, "REALIZADO");
        registrar(semCategoria, "REALIZADO");
        previstos(joana, corte).andExpect(jsonPath("$.total").value(14))
                .andExpect(jsonPath("$.linhas[1].tipo").value("BONUS_CATEGORIA"));
        previstos(joana, semCategoria).andExpect(jsonPath("$.total").value(10));
    }

    @Test
    void bonusDoServicoVenceODaCategoriaNaSimulacao() throws Exception {
        String pedido = """
                {"servicoId": %d, "preco": 50, "proposta": {"bonus": [{"categoriaId": %d, "pontos": 4},
                 {"servicoId": %d, "pontos": 9}]}}""".formatted(centro.corte().getId(), cabelo, centro.corte().getId());
        como(centro.admin(), post(BASE + "/simulacao", estabelecimento(centro)), pedido).andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(9))
                .andExpect(jsonPath("$.linhas[0].tipo").value("BONUS_SERVICO"));
        como(centro.admin(), post(BASE + "/simulacao", estabelecimento(centro)), """
                {"servicoId": %d, "preco": 50, "proposta": {"bonus": [{"categoriaId": %d, "pontos": 4}]}}"""
                .formatted(centro.corte().getId(), cabelo))
                .andExpect(jsonPath("$.linhas[0].tipo").value("BONUS_CATEGORIA"));
    }

    @Test
    void impactoUsaACategoriaDoServico() throws Exception {
        publicar(centro.admin(), centro, "{\"pontosPorAtendimento\": 10}").andExpect(status().isCreated());
        long corte = reserva(cliente("Joana"), SEGUNDA.atTime(10, 0));
        chegarEm(LocalDateTime.of(2026, 10, 5, 12, 0));
        registrar(corte, "REALIZADO");
        como(centro.admin(), post(BASE + "/impacto", estabelecimento(centro)), """
                {"de": "2026-10-05", "ate": "2026-10-05", "proposta": {"bonus": [{"categoriaId": %d, "pontos": 4}]}}"""
                .formatted(cabelo)).andExpect(status().isOk())
                .andExpect(jsonPath("$.total.atual").value(10))
                .andExpect(jsonPath("$.total.proposta").value(4));
    }

    @Test
    void bancoExigeUmAlvoPorBonus() {
        jdbc.update("""
                insert into regra_fidelidade_versao(estabelecimento_id, numero, programa_ativo, pontos_por_atendimento,
                    vigente_desde, criada_por) values (?, 1, true, 10, now(), ?)""",
                estabelecimento(centro), centro.admin().getId());
        long versao = jdbc.queryForObject("select id from regra_fidelidade_versao", Long.class);
        String bonus = """
                insert into regra_fidelidade_bonus(versao_id, servico_id, servico_nome, variacao_id, variacao_nome,
                    categoria_id, categoria_nome, pontos) values (?, ?, ?, ?, ?, ?, ?, 5)""";
        jdbc.update(bonus, versao, null, null, null, null, cabelo, "Cabelo");
        assertThrows(DataIntegrityViolationException.class,
                () -> jdbc.update(bonus, versao, null, null, null, null, cabelo, "Cabelo"));
        assertThrows(DataIntegrityViolationException.class,
                () -> jdbc.update(bonus, versao, null, null, null, null, null, null));
        assertThrows(DataIntegrityViolationException.class,
                () -> jdbc.update(bonus, versao, barba, "Barba", null, null, rosto, "Rosto"));
        assertThrows(DataIntegrityViolationException.class,
                () -> jdbc.update(bonus, versao, null, null, 7L, "Degrade", rosto, "Rosto"));
        assertThrows(DataIntegrityViolationException.class,
                () -> jdbc.update(bonus, versao, null, null, null, null, rosto, null));
    }
}
