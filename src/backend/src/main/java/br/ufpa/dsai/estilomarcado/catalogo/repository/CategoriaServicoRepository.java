package br.ufpa.dsai.estilomarcado.catalogo.repository;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

import br.ufpa.dsai.estilomarcado.catalogo.model.CategoriaServico;

/**
 * Os nomes chegam aparados pelo servico, entao basta ignorar maiusculas; o
 * indice unico da V200 ainda protege contra cadastros simultaneos.
 */
public interface CategoriaServicoRepository extends JpaRepository<CategoriaServico, Long> {

    List<CategoriaServico> findByUnidadeIdOrderByOrdemAscNomeAscIdAsc(Long unidadeId);

    boolean existsByUnidadeIdAndNomeIgnoreCase(Long unidadeId, String nome);

    boolean existsByUnidadeIdAndNomeIgnoreCaseAndIdNot(Long unidadeId, String nome, Long id);
}
