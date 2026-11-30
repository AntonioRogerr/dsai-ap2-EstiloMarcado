package br.ufpa.dsai.estilomarcado.catalogo.condicao;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

public interface CondicaoProfissionalServicoRepository
        extends JpaRepository<CondicaoProfissionalServico, CondicaoProfissionalServico.Chave> {

    /** Condicoes de todos os profissionais de um servico, para o motor calcular o dia numa consulta. */
    List<CondicaoProfissionalServico> findByChaveServicoId(Long servicoId);
}
