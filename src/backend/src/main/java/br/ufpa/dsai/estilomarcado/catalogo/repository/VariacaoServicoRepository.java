package br.ufpa.dsai.estilomarcado.catalogo.repository;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

import br.ufpa.dsai.estilomarcado.catalogo.model.VariacaoServico;

public interface VariacaoServicoRepository extends JpaRepository<VariacaoServico, Long> {

    /** Todas as variacoes do servico, para o administrador. */
    List<VariacaoServico> findByServicoIdOrderByOrdemAscNomeAscIdAsc(Long servicoId);

    /** So as que o cliente pode escolher. */
    List<VariacaoServico> findByServicoIdAndAtivaTrueOrderByOrdemAscNomeAscIdAsc(Long servicoId);

    boolean existsByServicoIdAndNomeIgnoreCase(Long servicoId, String nome);

    boolean existsByServicoIdAndNomeIgnoreCaseAndIdNot(Long servicoId, String nome, Long id);
}
