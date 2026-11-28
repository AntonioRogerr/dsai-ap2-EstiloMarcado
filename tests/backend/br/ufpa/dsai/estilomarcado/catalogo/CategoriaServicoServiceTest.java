package br.ufpa.dsai.estilomarcado.catalogo;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.access.AccessDeniedException;

import br.ufpa.dsai.estilomarcado.catalogo.api.dto.CategoriaServicoRequest;
import br.ufpa.dsai.estilomarcado.catalogo.api.dto.CategoriaServicoResponse;
import br.ufpa.dsai.estilomarcado.catalogo.api.exception.ConflitoException;
import br.ufpa.dsai.estilomarcado.catalogo.api.exception.RecursoNaoEncontradoException;
import br.ufpa.dsai.estilomarcado.catalogo.api.exception.RegraDeNegocioException;
import br.ufpa.dsai.estilomarcado.catalogo.model.CategoriaServico;
import br.ufpa.dsai.estilomarcado.catalogo.model.Unidade;
import br.ufpa.dsai.estilomarcado.catalogo.repository.CategoriaServicoRepository;
import br.ufpa.dsai.estilomarcado.catalogo.repository.UnidadeRepository;
import br.ufpa.dsai.estilomarcado.catalogo.service.CategoriaServicoService;

@ExtendWith(MockitoExtension.class)
class CategoriaServicoServiceTest {

    @Mock CategoriaServicoRepository categorias;
    @Mock UnidadeRepository unidades;
    @Mock Unidade centro;
    @Mock Unidade bairro;
    @InjectMocks CategoriaServicoService service;

    @BeforeEach
    void filiais() {
        lenient().when(centro.getId()).thenReturn(1L);
        lenient().when(centro.isAtiva()).thenReturn(true);
        lenient().when(bairro.getId()).thenReturn(2L);
        lenient().when(unidades.findById(1L)).thenReturn(Optional.of(centro));
        lenient().when(categorias.save(any())).thenAnswer(chamada -> chamada.getArgument(0));
    }

    @Test
    void criaComNomeAparadoDescricaoVaziaAusenteEOrdemPadraoZero() {
        CategoriaServicoResponse criada = service.criar(1L, new CategoriaServicoRequest("  Cabelo ", "   ", null));

        assertEquals("Cabelo", criada.nome());
        assertNull(criada.descricao());
        assertEquals(0, criada.ordem());
        assertEquals(1L, criada.unidadeId());
        verify(categorias).existsByUnidadeIdAndNomeIgnoreCase(1L, "Cabelo");
    }

    @Test
    void recusaNomeEquivalenteNaMesmaFilial() {
        when(categorias.existsByUnidadeIdAndNomeIgnoreCase(1L, "Barba")).thenReturn(true);

        assertThrows(ConflitoException.class,
                () -> service.criar(1L, new CategoriaServicoRequest("Barba", null, 3)));
        verify(categorias, never()).save(any());
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(strings = {"", " a ", "123456789012345678901234567890123456789012345678901234567890123456789012345678901"})
    void recusaNomeForaDe2a80CaracteresMesmoSemPassarPelaValidacaoDoCorpo(String nome) {
        assertThrows(IllegalArgumentException.class,
                () -> service.criar(1L, new CategoriaServicoRequest(nome, null, null)));
        verify(categorias, never()).save(any());
    }

    @Test
    void filialInexistenteResponde404EInativaNaoAceitaAlteracao() {
        when(unidades.findById(9L)).thenReturn(Optional.empty());
        assertThrows(RecursoNaoEncontradoException.class,
                () -> service.criar(9L, new CategoriaServicoRequest("Cabelo", null, null)));

        when(centro.isAtiva()).thenReturn(false);
        assertThrows(AccessDeniedException.class,
                () -> service.criar(1L, new CategoriaServicoRequest("Cabelo", null, null)));
        verify(categorias, never()).save(any());
    }

    @Test
    void atualizarIgnoraAPropriaCategoriaAoConferirONome() {
        CategoriaServico cabelo = new CategoriaServico(centro, "Cabelo");
        when(categorias.findById(5L)).thenReturn(Optional.of(cabelo));

        CategoriaServicoResponse editada = service.atualizar(5L, new CategoriaServicoRequest("cabelo", "Cortes", 2));

        verify(categorias).existsByUnidadeIdAndNomeIgnoreCaseAndIdNot(1L, "cabelo", 5L);
        assertEquals("cabelo", editada.nome());
        assertEquals("Cortes", editada.descricao());
        assertEquals(2, editada.ordem());
    }

    @Test
    void desativarEReativarMudaSoOFlag() {
        CategoriaServico cabelo = new CategoriaServico(centro, "Cabelo");
        cabelo.atualizar("Cabelo", null, 4);
        when(categorias.findById(5L)).thenReturn(Optional.of(cabelo));

        assertFalse(service.alterarAtiva(5L, false).ativa());
        CategoriaServicoResponse reativada = service.alterarAtiva(5L, true);
        assertEquals(true, reativada.ativa());
        assertEquals(4, reativada.ordem());
        assertEquals("Cabelo", reativada.nome());
    }

    @Test
    void categoriaInexistenteResponde404() {
        when(categorias.findById(anyLong())).thenReturn(Optional.empty());
        assertThrows(RecursoNaoEncontradoException.class, () -> service.alterarAtiva(7L, true));
        assertThrows(RecursoNaoEncontradoException.class, () -> service.unidadeDa(7L));
    }

    @Test
    void servicoSemCategoriaNaoConsultaORepositorio() {
        assertNull(service.paraServico(1L, null));
        verify(categorias, never()).findById(anyLong());
    }

    @Test
    void servicoSoUsaCategoriaDaPropriaFilial() {
        CategoriaServico daOutraFilial = new CategoriaServico(bairro, "Barba");
        CategoriaServico daFilial = new CategoriaServico(centro, "Cabelo");
        when(categorias.findById(20L)).thenReturn(Optional.of(daOutraFilial));
        when(categorias.findById(10L)).thenReturn(Optional.of(daFilial));

        assertThrows(RegraDeNegocioException.class, () -> service.paraServico(1L, 20L));
        assertSame(daFilial, service.paraServico(1L, 10L));
    }

    @Test
    void categoriaInativaAindaPodeReceberServicos() {
        CategoriaServico inativa = new CategoriaServico(centro, "Estetica");
        inativa.setAtiva(false);
        when(categorias.findById(11L)).thenReturn(Optional.of(inativa));

        assertSame(inativa, service.paraServico(1L, 11L));
    }

    @Test
    void listarExigeFilialExistente() {
        when(unidades.findById(9L)).thenReturn(Optional.empty());
        assertThrows(RecursoNaoEncontradoException.class, () -> service.listar(9L));
        verify(categorias, never()).findByUnidadeIdOrderByOrdemAscNomeAscIdAsc(eq(9L));
        verify(categorias, never()).existsByUnidadeIdAndNomeIgnoreCase(anyLong(), anyString());
    }
}
