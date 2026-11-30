package br.ufpa.dsai.estilomarcado.fidelidade;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface VersaoDeRegraRepository extends JpaRepository<VersaoDeRegra, Long> {

    /** Historico do estabelecimento, da versao mais nova para a mais antiga. */
    List<VersaoDeRegra> findByEstabelecimentoIdOrderByNumeroDesc(Long estabelecimentoId);

    Optional<VersaoDeRegra> findByEstabelecimentoIdAndNumero(Long estabelecimentoId, int numero);

    /** Versao nao cancelada de maior inicio ate o instante: a que vale nele. */
    @Query("""
            select v from VersaoDeRegra v
             where v.estabelecimento.id = :estabelecimentoId and v.canceladaEm is null
               and v.vigenteDesde <= :instante
             order by v.vigenteDesde desc limit 1
            """)
    Optional<VersaoDeRegra> vigenteEm(@Param("estabelecimentoId") Long estabelecimentoId,
                                      @Param("instante") Instant instante);

    /** Primeira versao nao cancelada que comeca depois do instante: marca o fim da vigente. */
    @Query("""
            select v from VersaoDeRegra v
             where v.estabelecimento.id = :estabelecimentoId and v.canceladaEm is null
               and v.vigenteDesde > :instante
             order by v.vigenteDesde asc limit 1
            """)
    Optional<VersaoDeRegra> proximaDepois(@Param("estabelecimentoId") Long estabelecimentoId,
                                          @Param("instante") Instant instante);

    boolean existsByEstabelecimentoIdAndVigenteDesdeAndCanceladaEmIsNull(Long estabelecimentoId, Instant vigenteDesde);

    @Query("select coalesce(max(v.numero), 0) from VersaoDeRegra v where v.estabelecimento.id = :estabelecimentoId")
    int ultimoNumero(@Param("estabelecimentoId") Long estabelecimentoId);
}
