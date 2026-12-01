package br.ufpa.dsai.estilomarcado.fidelidade.carteira;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

import org.springframework.data.domain.Limit;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface LoteDePontosRepository extends JpaRepository<LoteDePontos, Long> {

    /**
     * Lotes da carteira com pontos, na ordem de consumo: o que vence antes
     * primeiro, os sem vencimento por ultimo e, no empate, o mais antigo.
     */
    @Query("""
            select l from LoteDePontos l
             where l.carteira.id = :carteiraId and l.restante > 0
             order by l.venceEm asc nulls last, l.id asc
            """)
    List<LoteDePontos> naOrdemDeConsumo(@Param("carteiraId") Long carteiraId);

    Optional<LoteDePontos> findByCreditoId(Long creditoId);

    List<LoteDePontos> findByCreditoIdIn(List<Long> creditoIds);

    /** Lotes vencidos ate o instante que ainda tem pontos, do vencimento mais antigo. */
    @Query("""
            select l.id from LoteDePontos l
             where l.restante > 0 and l.venceEm <= :instante
             order by l.venceEm, l.id
            """)
    List<Long> vencidos(@Param("instante") Instant instante, Limit limite);

    @Query("select l.carteira.id from LoteDePontos l where l.id = :id")
    Optional<Long> carteiraDoLote(@Param("id") Long id);

    /** Pontos da carteira que vencem ate o instante. */
    @Query("""
            select coalesce(sum(l.restante), 0) from LoteDePontos l
             where l.carteira.id = :carteiraId and l.restante > 0 and l.venceEm <= :ate
            """)
    long vencendoAte(@Param("carteiraId") Long carteiraId, @Param("ate") Instant ate);

    /** Vencimento mais proximo entre os lotes da carteira com pontos. */
    @Query("""
            select min(l.venceEm) from LoteDePontos l
             where l.carteira.id = :carteiraId and l.restante > 0
            """)
    Optional<Instant> proximoVencimento(@Param("carteiraId") Long carteiraId);
}
