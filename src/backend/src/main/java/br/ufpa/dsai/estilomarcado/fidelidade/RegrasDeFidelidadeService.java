package br.ufpa.dsai.estilomarcado.fidelidade;

import java.time.Clock;
import java.time.Instant;
import java.util.List;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import br.ufpa.dsai.estilomarcado.autenticacao.repository.UsuarioRepository;
import br.ufpa.dsai.estilomarcado.autenticacao.security.UsuarioPrincipal;
import br.ufpa.dsai.estilomarcado.catalogo.api.exception.ConflitoException;
import br.ufpa.dsai.estilomarcado.catalogo.api.exception.RecursoNaoEncontradoException;
import br.ufpa.dsai.estilomarcado.catalogo.model.Estabelecimento;
import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;

/** Publicacao e historico das versoes de regra de fidelidade de um estabelecimento. */
@Service
public class RegrasDeFidelidadeService {

    private final VersaoDeRegraRepository versoes;
    private final AcessoAoPrograma acesso;
    private final CatalogoDoPrograma catalogo;
    private final UsuarioRepository usuarios;
    private final EntityManager entityManager;
    private final Clock clock;

    public RegrasDeFidelidadeService(VersaoDeRegraRepository versoes, AcessoAoPrograma acesso,
                                     CatalogoDoPrograma catalogo, UsuarioRepository usuarios,
                                     EntityManager entityManager, Clock clock) {
        this.versoes = versoes;
        this.acesso = acesso;
        this.catalogo = catalogo;
        this.usuarios = usuarios;
        this.entityManager = entityManager;
        this.clock = clock;
    }

    /**
     * Publica uma versao nova. A trava do estabelecimento serializa as
     * publicacoes, para o numero e o inicio nunca repetirem.
     */
    @Transactional
    public VersaoDeRegraResponse publicar(Long estabelecimentoId, PropostaDeRegra proposta) {
        UsuarioPrincipal sessao = acesso.exigirGestor(estabelecimentoId);
        RegraDeFidelidade regra = ValidacaoDaProposta.regra(proposta);
        Instant agora = clock.instant();
        Instant inicio = ValidacaoDaProposta.inicio(proposta.vigenteDesde(), agora);
        String motivo = ValidacaoDaProposta.motivo(proposta.motivo());
        List<CatalogoDoPrograma.Alvo> alvos = regra.bonus().stream()
                .map(bonus -> catalogo.alvo(estabelecimentoId, bonus))
                .toList();

        Estabelecimento estabelecimento = entityManager.find(Estabelecimento.class, estabelecimentoId,
                LockModeType.PESSIMISTIC_WRITE);
        if (versoes.existsByEstabelecimentoIdAndVigenteDesdeAndCanceladaEmIsNull(estabelecimentoId, inicio)) {
            throw new ConflitoException("ja existe uma versao que comeca em " + inicio);
        }
        VersaoDeRegra versao = new VersaoDeRegra(estabelecimento, versoes.ultimoNumero(estabelecimentoId) + 1,
                regra, inicio, motivo, usuarios.getReferenceById(sessao.id()), agora);
        for (int i = 0; i < alvos.size(); i++) {
            versao.adicionarBonus(alvos.get(i), regra.bonus().get(i).pontos());
        }
        versoes.saveAndFlush(versao);
        return resposta(estabelecimentoId, versao, agora);
    }

    /**
     * Cancela uma versao que ainda nao comecou. A anterior volta a valer ate a
     * proxima nao cancelada. Versao que ja comecou so e substituida por outra.
     */
    @Transactional
    public VersaoDeRegraResponse cancelar(Long estabelecimentoId, int numero) {
        UsuarioPrincipal sessao = acesso.exigirGestor(estabelecimentoId);
        entityManager.find(Estabelecimento.class, estabelecimentoId, LockModeType.PESSIMISTIC_WRITE);
        VersaoDeRegra versao = buscar(estabelecimentoId, numero);
        Instant agora = clock.instant();
        if (versao.isCancelada()) {
            throw new ConflitoException("versao " + numero + " ja cancelada");
        }
        if (!versao.getVigenteDesde().isAfter(agora)) {
            throw new ConflitoException("versao " + numero + " ja comecou; publique uma nova versao para mudar a regra");
        }
        versao.cancelar(usuarios.getReferenceById(sessao.id()), agora);
        versoes.saveAndFlush(versao);
        return resposta(estabelecimentoId, versao, agora);
    }

    /** Todas as versoes, da mais nova para a mais antiga, com a situacao de agora. */
    @Transactional(readOnly = true)
    public List<VersaoDeRegraResponse> historico(Long estabelecimentoId) {
        acesso.exigirEquipe(estabelecimentoId);
        List<VersaoDeRegra> todas = versoes.findByEstabelecimentoIdOrderByNumeroDesc(estabelecimentoId);
        LinhaDoTempo linha = new LinhaDoTempo(todas.stream().map(VersaoDeRegra::marco).toList());
        Instant agora = clock.instant();
        return todas.stream().map(versao -> VersaoDeRegraResponse.de(versao, linha, agora)).toList();
    }

    /** Uma versao pelo numero, para quem pode ver o historico. */
    @Transactional(readOnly = true)
    public VersaoDeRegraResponse versao(Long estabelecimentoId, int numero) {
        acesso.exigirEquipe(estabelecimentoId);
        return resposta(estabelecimentoId, buscar(estabelecimentoId, numero), clock.instant());
    }

    /** O que mudou da versao {@code de} para a versao {@code para}, para quem pode ver o historico. */
    @Transactional(readOnly = true)
    public ComparacaoDeVersoes.Comparacao comparar(Long estabelecimentoId, int de, int para) {
        acesso.exigirEquipe(estabelecimentoId);
        Instant agora = clock.instant();
        return ComparacaoDeVersoes.comparar(resposta(estabelecimentoId, buscar(estabelecimentoId, de), agora),
                resposta(estabelecimentoId, buscar(estabelecimentoId, para), agora));
    }

    /** Versao que valia (ou valera) no instante; agora quando omitido. */
    @Transactional(readOnly = true)
    public VersaoDeRegraResponse vigente(Long estabelecimentoId, Instant em) {
        acesso.exigirEquipe(estabelecimentoId);
        Instant agora = clock.instant();
        Instant instante = em == null ? agora : em;
        VersaoDeRegra versao = versoes.vigenteEm(estabelecimentoId, instante)
                .orElseThrow(() -> new RecursoNaoEncontradoException("nenhuma versao vigente em " + instante));
        return resposta(estabelecimentoId, versao, agora);
    }

    private VersaoDeRegra buscar(Long estabelecimentoId, int numero) {
        return versoes.findByEstabelecimentoIdAndNumero(estabelecimentoId, numero)
                .orElseThrow(() -> new RecursoNaoEncontradoException("versao " + numero + " nao encontrada"));
    }

    private VersaoDeRegraResponse resposta(Long estabelecimentoId, VersaoDeRegra versao, Instant agora) {
        LinhaDoTempo linha = new LinhaDoTempo(versoes.findByEstabelecimentoIdOrderByNumeroDesc(estabelecimentoId)
                .stream().map(VersaoDeRegra::marco).toList());
        return VersaoDeRegraResponse.de(versao, linha, agora);
    }
}
