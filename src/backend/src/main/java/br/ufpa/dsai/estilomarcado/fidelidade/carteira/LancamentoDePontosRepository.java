package br.ufpa.dsai.estilomarcado.fidelidade.carteira;

import java.util.Optional;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface LancamentoDePontosRepository extends JpaRepository<LancamentoDePontos, Long> {

    /** O credito do atendimento que ainda nao foi estornado, se houver. */
    @Query("""
            select l from LancamentoDePontos l
             where l.atendimento.id = :atendimentoId
               and l.tipo = br.ufpa.dsai.estilomarcado.fidelidade.carteira.LancamentoDePontos.Tipo.CREDITO
               and not exists (select 1 from LancamentoDePontos e where e.estorna = l)
            """)
    Optional<LancamentoDePontos> creditoAtivo(@Param("atendimentoId") Long atendimentoId);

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
