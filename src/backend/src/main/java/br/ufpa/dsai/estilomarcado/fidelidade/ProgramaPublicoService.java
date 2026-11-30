package br.ufpa.dsai.estilomarcado.fidelidade;

import java.time.Clock;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import br.ufpa.dsai.estilomarcado.catalogo.api.exception.RecursoNaoEncontradoException;
import br.ufpa.dsai.estilomarcado.catalogo.model.Estabelecimento;
import br.ufpa.dsai.estilomarcado.catalogo.model.Unidade;
import br.ufpa.dsai.estilomarcado.catalogo.repository.EstabelecimentoRepository;
import br.ufpa.dsai.estilomarcado.catalogo.repository.UnidadeRepository;

/** Regras de fidelidade que valem agora, para qualquer pessoa, sem sessao. */
@Service
public class ProgramaPublicoService {

    private final VersaoDeRegraRepository versoes;
    private final EstabelecimentoRepository estabelecimentos;
    private final UnidadeRepository unidades;
    private final Clock clock;

    public ProgramaPublicoService(VersaoDeRegraRepository versoes, EstabelecimentoRepository estabelecimentos,
                                  UnidadeRepository unidades, Clock clock) {
        this.versoes = versoes;
        this.estabelecimentos = estabelecimentos;
        this.unidades = unidades;
        this.clock = clock;
    }

    /** Estabelecimento sem nenhuma filial ativa responde como inexistente. */
    @Transactional(readOnly = true)
    public ProgramaPublicoResponse consultar(Long estabelecimentoId) {
        Estabelecimento estabelecimento = estabelecimentos.findById(estabelecimentoId)
                .filter(encontrado -> unidades.findByEstabelecimentoIdOrderByNomeAsc(estabelecimentoId).stream()
                        .anyMatch(Unidade::isAtiva))
                .orElseThrow(() -> new RecursoNaoEncontradoException("estabelecimento nao encontrado"));
        return versoes.vigenteEm(estabelecimentoId, clock.instant())
                .map(versao -> ProgramaPublicoResponse.de(estabelecimentoId, estabelecimento.getNome(), versao))
                .orElseGet(() -> ProgramaPublicoResponse.inativo(estabelecimentoId, estabelecimento.getNome()));
    }
}
