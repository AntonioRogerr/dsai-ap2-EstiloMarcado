package br.ufpa.dsai.estilomarcado.fidelidade;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.function.Supplier;

import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.web.servlet.ResultActions;

import br.ufpa.dsai.estilomarcado.autenticacao.model.PerfilUsuario;
import br.ufpa.dsai.estilomarcado.autenticacao.model.Usuario;
import br.ufpa.dsai.estilomarcado.autenticacao.security.UsuarioPrincipal;
import br.ufpa.dsai.estilomarcado.catalogo.model.Unidade;
import br.ufpa.dsai.estilomarcado.regressao.CenarioDeAgenda;

/**
 * Base dos testes da fidelidade: o estabelecimento Centro (filial principal,
 * com Corte e a equipe padrao), uma segunda filial Centro Sul do mesmo
 * estabelecimento e o estabelecimento Norte, de outra equipe.
 */
abstract class CenarioDeFidelidade extends CenarioDeAgenda {

    static final String BASE = "/api/estabelecimentos/{id}/fidelidade";

    Equipe centro;
    Equipe norte;
    Unidade centroSul;
    Usuario adminDoCentroSul;
    Usuario recepcaoDoCentroSul;

    void montarEstabelecimentos() {
        centro = equipe("Centro");
        norte = equipe("Norte");
        long idDoCentroSul = jdbc.queryForObject("""
                insert into unidade(nome, estabelecimento_id, principal, nome_normalizado, ativa)
                values ('Centro Sul', ?, false, 'centro sul', true) returning id""", Long.class,
                estabelecimento(centro));
        centroSul = unidades.findById(idDoCentroSul).orElseThrow();
        adminDoCentroSul = conta(PerfilUsuario.ADMINISTRADOR, centroSul, null);
        recepcaoDoCentroSul = conta(PerfilUsuario.RECEPCAO, centroSul, null);
    }

    long estabelecimento(Equipe equipe) {
        return equipe.unidade().getEstabelecimento().getId();
    }

    long variacao(long servicoId, String nome) {
        return jdbc.queryForObject("""
                insert into variacao_servico(servico_id, nome, preco, duracao_minutos)
                values (?, ?, 60, 40) returning id""", Long.class, servicoId, nome);
    }

    ResultActions publicar(Usuario quem, Equipe equipe, String json) throws Exception {
        return como(quem, post(BASE + "/regras", estabelecimento(equipe)), json);
    }

    ResultActions historico(Usuario quem, Equipe equipe) throws Exception {
        return como(quem, get(BASE + "/regras", estabelecimento(equipe)));
    }

    /** Reserva do cliente com o Corte da Ana no Centro, pela API. */
    long reserva(Usuario cliente, LocalDateTime inicio) throws Exception {
        return id(reservar(cliente, centro, centro.ana(), inicio).andExpect(status().isCreated()).andReturn());
    }

    /** A recepcao do Centro registra o resultado do atendimento. */
    void registrar(long atendimento, String resultado) throws Exception {
        como(centro.recepcao(), post("/api/agendamentos/{id}/comparecimento", atendimento),
                "{\"resultado\":\"" + resultado + "\"}").andExpect(status().isOk());
    }

    ResultActions previstos(Usuario quem, long atendimento) throws Exception {
        return como(quem, get("/api/agendamentos/{id}/pontos-previstos", atendimento));
    }

    /** Move o relogio para a data e hora locais de Sao Paulo. */
    void chegarEm(LocalDateTime local) {
        RELOGIO.irPara(local.atZone(ZoneId.of("America/Sao_Paulo")).toInstant());
    }

    /** Executa com o principal da conta na sessao, para chamar servicos sem passar pela API. */
    static <T> T comSessao(Usuario quem, Supplier<T> acao) {
        UsuarioPrincipal principal = UsuarioPrincipal.from(quem);
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(principal, null, principal.getAuthorities()));
        try {
            return acao.get();
        } finally {
            SecurityContextHolder.clearContext();
        }
    }
}
