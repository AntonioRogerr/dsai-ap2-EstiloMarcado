package br.ufpa.dsai.estilomarcado.fidelidade;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.transaction.support.TransactionTemplate;

import br.ufpa.dsai.estilomarcado.autenticacao.model.Usuario;
import br.ufpa.dsai.estilomarcado.catalogo.api.exception.RecursoNaoEncontradoException;
import br.ufpa.dsai.estilomarcado.catalogo.model.Servico;

/** Quem gere e quem consulta o programa, e quais servicos e variacoes uma regra pode citar. */
class AcessoECatalogoDoProgramaTest extends CenarioDeFidelidade {

    @Autowired AcessoAoPrograma acesso;
    @Autowired CatalogoDoPrograma catalogo;
    @Autowired TransactionTemplate transacao;

    @BeforeEach
    void montar() {
        montarEstabelecimentos();
    }

    @Test
    void gestorEOAdministradorDaFilialPrincipal() {
        assertEquals(centro.admin().getId(),
                comSessao(centro.admin(), () -> acesso.exigirGestor(estabelecimento(centro))).id());
    }

    @Test
    void administradorDeOutraFilialDoMesmoEstabelecimentoNaoEGestor() {
        assertThrows(AccessDeniedException.class,
                () -> comSessao(adminDoCentroSul, () -> acesso.exigirGestor(estabelecimento(centro))));
    }

    @Test
    void filialPrincipalInativaNaoTemGestor() {
        jdbc.update("update unidade set ativa = false where id = ?", centro.unidade().getId());
        assertThrows(AccessDeniedException.class,
                () -> comSessao(centro.admin(), () -> acesso.exigirGestor(estabelecimento(centro))));
    }

    @Test
    void outrosPerfisNaoSaoGestores() {
        for (Usuario quem : new Usuario[] {centro.recepcao(), centro.contaAna(), cliente("Joana")}) {
            assertThrows(AccessDeniedException.class,
                    () -> comSessao(quem, () -> acesso.exigirGestor(estabelecimento(centro))), quem.getNome());
        }
    }

    @Test
    void administradorDeOutroEstabelecimentoNaoVeQueEleExiste() {
        assertThrows(RecursoNaoEncontradoException.class,
                () -> comSessao(norte.admin(), () -> acesso.exigirGestor(estabelecimento(centro))));
        assertThrows(RecursoNaoEncontradoException.class,
                () -> comSessao(norte.recepcao(), () -> acesso.exigirEquipe(estabelecimento(centro))));
    }

    @Test
    void equipeEAdministradorERecepcaoDeQualquerFilialDoEstabelecimento() {
        for (Usuario quem : new Usuario[] {centro.admin(), centro.recepcao(), adminDoCentroSul,
                recepcaoDoCentroSul}) {
            assertEquals(quem.getId(),
                    comSessao(quem, () -> acesso.exigirEquipe(estabelecimento(centro))).id());
        }
    }

    @Test
    void profissionalEClienteNaoSaoEquipeDoPrograma() {
        assertThrows(AccessDeniedException.class,
                () -> comSessao(centro.contaAna(), () -> acesso.exigirEquipe(estabelecimento(centro))));
        assertThrows(AccessDeniedException.class,
                () -> comSessao(cliente("Joana"), () -> acesso.exigirEquipe(estabelecimento(centro))));
    }

    @Test
    void servicoDeOutraFilialDoMesmoEstabelecimentoPodeSerCitado() {
        Servico escova = servico(centroSul, "Escova", 45, 0);
        CatalogoDoPrograma.Alvo alvo = transacao.execute(
                status -> catalogo.alvo(estabelecimento(centro), escova.getId(), null));
        assertEquals(new CatalogoDoPrograma.Alvo(escova.getId(), "Escova", null, null), alvo);
    }

    @Test
    void servicoInativoContinuaCitavel() {
        jdbc.update("update servico set ativo = false where id = ?", centro.corte().getId());
        assertEquals("Corte", transacao.execute(
                status -> catalogo.alvo(estabelecimento(centro), centro.corte().getId(), null)).servicoNome());
    }

    @Test
    void servicoDeOutroEstabelecimentoOuInexistenteERecusado() {
        IllegalArgumentException erro = assertThrows(IllegalArgumentException.class, () -> transacao.execute(
                status -> catalogo.alvo(estabelecimento(centro), norte.corte().getId(), null)));
        assertEquals("servico " + norte.corte().getId() + " nao pertence ao estabelecimento", erro.getMessage());
        assertThrows(IllegalArgumentException.class, () -> transacao.execute(
                status -> catalogo.alvo(estabelecimento(centro), 999_999L, null)));
    }

    @Test
    void variacaoDoServicoTrazOsDoisNomes() {
        long degrade = variacao(centro.corte().getId(), "Degrade");
        assertEquals(new CatalogoDoPrograma.Alvo(centro.corte().getId(), "Corte", degrade, "Degrade"),
                transacao.execute(status -> catalogo.alvo(estabelecimento(centro), centro.corte().getId(), degrade)));
    }

    @Test
    void variacaoDeOutroServicoOuInexistenteERecusada() {
        Servico barba = servico(centro.unidade(), "Barba", 30, 0);
        long degrade = variacao(centro.corte().getId(), "Degrade");
        IllegalArgumentException erro = assertThrows(IllegalArgumentException.class, () -> transacao.execute(
                status -> catalogo.alvo(estabelecimento(centro), barba.getId(), degrade)));
        assertEquals("variacao " + degrade + " nao pertence ao servico " + barba.getId(), erro.getMessage());
        assertThrows(IllegalArgumentException.class, () -> transacao.execute(
                status -> catalogo.alvo(estabelecimento(centro), centro.corte().getId(), 999_999L)));
    }
}
