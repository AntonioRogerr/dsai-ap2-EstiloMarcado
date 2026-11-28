package br.ufpa.dsai.estilomarcado.catalogo.repository;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import br.ufpa.dsai.estilomarcado.catalogo.model.CategoriaServico;

public interface CategoriaServicoRepository extends JpaRepository<CategoriaServico, Long> {

    List<CategoriaServico> findByUnidadeIdOrderByOrdemAscNomeAscIdAsc(Long unidadeId);

    @Query("""
            select count(c) > 0 from CategoriaServico c
            where c.unidade.id = :unidadeId and lower(trim(c.nome)) = lower(:nome)
              and (:idIgnorado is null or c.id <> :idIgnorado)
            """)
    boolean existeNomeEquivalente(@Param("unidadeId") Long unidadeId,
                                  @Param("nome") String nome,
                                  @Param("idIgnorado") Long idIgnorado);
}
