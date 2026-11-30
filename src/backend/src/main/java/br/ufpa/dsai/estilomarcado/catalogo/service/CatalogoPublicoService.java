package br.ufpa.dsai.estilomarcado.catalogo.service;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import br.ufpa.dsai.estilomarcado.catalogo.api.dto.CapaResponse;
import br.ufpa.dsai.estilomarcado.catalogo.api.dto.CatalogoPublicoResponse;
import br.ufpa.dsai.estilomarcado.catalogo.api.dto.CatalogoPublicoResponse.Categoria;
import br.ufpa.dsai.estilomarcado.catalogo.api.dto.CatalogoPublicoResponse.Servico;
import br.ufpa.dsai.estilomarcado.catalogo.api.dto.CatalogoPublicoResponse.Variacao;
import br.ufpa.dsai.estilomarcado.catalogo.api.exception.RecursoNaoEncontradoException;
import br.ufpa.dsai.estilomarcado.catalogo.repository.CatalogoPublicoRepository;
import br.ufpa.dsai.estilomarcado.catalogo.repository.CatalogoPublicoRepository.Linha;
import br.ufpa.dsai.estilomarcado.catalogo.repository.UnidadeRepository;
import br.ufpa.dsai.estilomarcado.estabelecimento.service.TermoDeBusca;

/**
 * Catalogo publico de uma filial, com busca por categoria, servico ou
 * variacao. A ordem das linhas vem do banco; aqui elas so sao agrupadas.
 */
@Service
public class CatalogoPublicoService {

    private final CatalogoPublicoRepository catalogo;
    private final UnidadeRepository unidades;

    public CatalogoPublicoService(CatalogoPublicoRepository catalogo, UnidadeRepository unidades) {
        this.catalogo = catalogo;
        this.unidades = unidades;
    }

    @Transactional(readOnly = true)
    public CatalogoPublicoResponse consultar(Long unidadeId, String busca) {
        String termo = TermoDeBusca.normalizar(busca);
        unidades.findById(unidadeId)
                .filter(unidade -> unidade.isAtiva())
                .orElseThrow(() -> new RecursoNaoEncontradoException("filial nao encontrada"));
        return agrupar(unidadeId, catalogo.consultar(unidadeId, termo));
    }

    /** Agrupa as linhas (uma por variacao) em servicos e os servicos em categorias. */
    static CatalogoPublicoResponse agrupar(Long unidadeId, List<Linha> linhas) {
        Map<Long, List<Linha>> porServico = new LinkedHashMap<>();
        for (Linha linha : linhas) {
            porServico.computeIfAbsent(linha.servicoId(), id -> new ArrayList<>()).add(linha);
        }

        Map<Long, Categoria> categorias = new LinkedHashMap<>();
        List<Servico> semCategoria = new ArrayList<>();
        for (List<Linha> doServico : porServico.values()) {
            Linha primeira = doServico.get(0);
            Servico servico = new Servico(primeira.servicoId(), primeira.servicoNome(), primeira.servicoDescricao(),
                    primeira.servicoPreco(), primeira.servicoPrecoMinimo(), primeira.servicoPrecoMaximo(),
                    primeira.servicoDuracao(), doServico.stream()
                    .filter(linha -> linha.variacaoId() != null)
                    .map(CatalogoPublicoService::variacao)
                    .toList());
            if (primeira.categoriaId() == null) {
                semCategoria.add(servico);
            } else {
                categorias.computeIfAbsent(primeira.categoriaId(), id -> new Categoria(id, primeira.categoriaNome(),
                        primeira.categoriaDescricao(), new ArrayList<>())).servicos().add(servico);
            }
        }
        return new CatalogoPublicoResponse(unidadeId, List.copyOf(categorias.values()), semCategoria);
    }

    private static Variacao variacao(Linha linha) {
        CapaResponse capa = linha.capaId() == null ? null
                : CapaResponse.daFoto(linha.capaId(), linha.capaTextoAlternativo());
        return new Variacao(linha.variacaoId(), linha.variacaoNome(), linha.variacaoDescricao(),
                linha.variacaoPreco(), linha.variacaoDuracao(), linha.variacaoIndicadoPara(),
                linha.variacaoManutencao(), capa);
    }
}
