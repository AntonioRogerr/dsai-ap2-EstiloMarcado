package br.ufpa.dsai.estilomarcado.fidelidade.carteira;

import java.util.Optional;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface LancamentoDePontosRepository extends JpaRepository<LancamentoDePontos, Long> {

    /** Creditos e estornos do atendimento, do mais antigo para o mais novo. */
    java.util.List<LancamentoDePontos> findByAtendimentoIdOrderByIdAsc(Long atendimentoId);

    /** O credito do atendimento que ainda nao foi estornado, se houver. */
    @Query("""
            select l from LancamentoDePontos l
             where l.atendimento.id = :atendimentoId
               and l.tipo = br.ufpa.dsai.estilomarcado.fidelidade.carteira.LancamentoDePontos.Tipo.CREDITO
               and not exists (select 1 from LancamentoDePontos e where e.estorna = l)
            """)
    Optional<LancamentoDePontos> creditoAtivo(@Param("atendimentoId") Long atendimentoId);

    /**
     * Atendimentos com comparecimento registrado desde o instante que estao
     * fora de sincronia com a carteira: realizados sem credito ativo ou nao
     * realizados com credito ativo. So entram estabelecimentos que tem alguma
     * versao de regra, porque sem regra nenhum atendimento pontua.
     */
    @Query(nativeQuery = true, value = """
            select a.id from atendimento a
              join profissional p on p.id = a.profissional_id
              join unidade u on u.id = p.unidade_id
             where a.registrado_em >= :desde
               and exists (select 1 from regra_fidelidade_versao v
                            where v.estabelecimento_id = u.estabelecimento_id and v.cancelada_em is null)
               and (a.status = 'REALIZADO') <> exists (
                    select 1 from lancamento_pontos c
                     where c.atendimento_id = a.id and c.tipo = 'CREDITO'
                       and not exists (select 1 from lancamento_pontos e where e.estorna_id = c.id))
             order by a.id
             limit :limite
            """)
    java.util.List<Long> foraDeSincronia(@Param("desde") java.time.Instant desde, @Param("limite") int limite);

    /** Extrato da carteira, do mais novo para o mais antigo; {@code tipo} nulo traz todos. */
    @Query(value = """
            select l from LancamentoDePontos l
             where l.carteira.id = :carteiraId and (:tipo is null or l.tipo = :tipo)
             order by l.id desc
            """, countQuery = """
            select count(l) from LancamentoDePontos l
             where l.carteira.id = :carteiraId and (:tipo is null or l.tipo = :tipo)
            """)
    Page<LancamentoDePontos> extrato(@Param("carteiraId") Long carteiraId,
                                     @Param("tipo") LancamentoDePontos.Tipo tipo, Pageable pagina);
}
