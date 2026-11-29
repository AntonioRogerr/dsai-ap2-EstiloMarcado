package br.ufpa.dsai.estilomarcado.catalogo.repository;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import jakarta.persistence.LockModeType;

import br.ufpa.dsai.estilomarcado.catalogo.model.VariacaoServico;

public interface VariacaoServicoRepository extends JpaRepository<VariacaoServico, Long> {

    /** Trava a variacao: serializa as mudancas nas fotos dela (limite de fotos e capa). */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select v from VariacaoServico v where v.id = :id")
    Optional<VariacaoServico> travar(@Param("id") Long id);

    /** Todas as variacoes do servico, para o administrador. */
    List<VariacaoServico> findByServicoIdOrderByOrdemAscNomeAscIdAsc(Long servicoId);

    /** So as que o cliente pode escolher. */
    List<VariacaoServico> findByServicoIdAndAtivaTrueOrderByOrdemAscNomeAscIdAsc(Long servicoId);

    boolean existsByServicoIdAndNomeIgnoreCase(Long servicoId, String nome);

    boolean existsByServicoIdAndNomeIgnoreCaseAndIdNot(Long servicoId, String nome, Long id);
}
