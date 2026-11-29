package br.ufpa.dsai.estilomarcado.catalogo;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.test.util.ReflectionTestUtils;

import br.ufpa.dsai.estilomarcado.catalogo.api.dto.*;
import br.ufpa.dsai.estilomarcado.catalogo.api.exception.*;
import br.ufpa.dsai.estilomarcado.catalogo.model.*;
import br.ufpa.dsai.estilomarcado.catalogo.repository.*;
import br.ufpa.dsai.estilomarcado.catalogo.foto.*;
import br.ufpa.dsai.estilomarcado.catalogo.service.VariacaoServicoService;

@ExtendWith(MockitoExtension.class)
class VariacaoServicoServiceTest {

    @Mock VariacaoServicoRepository variacoes;
    @Mock ServicoRepository servicos;
    @Mock FotoVariacaoRepository fotos;
    @Mock Unidade filial;
    @InjectMocks VariacaoServicoService service;

    Servico corte;

    @BeforeEach
    void servicoAgendavel() {
        lenient().when(filial.getId()).thenReturn(1L);
        lenient().when(filial.isAtiva()).thenReturn(true);
        corte = new Servico(filial, "Corte", 30, new BigDecimal("40.00"));
        ReflectionTestUtils.setField(corte, "id", 7L);
        corte.substituirProfissionais(Set.of(new Profissional("Ana", filial)));
        lenient().when(servicos.findById(7L)).thenReturn(Optional.of(corte));
        lenient().when(variacoes.save(any())).thenAnswer(chamada -> chamada.getArgument(0));
    }

    @Test
    void criaComNomeAparadoIntervaloAusenteEOrdemPadrao() {
        VariacaoServicoResponse degrade = service.criar(7L, pedido(" Degrade ", "55.00", 45, null, null));

        assertEquals("Degrade", degrade.nome());
        assertEquals(0, new BigDecimal("55.00").compareTo(degrade.preco()));
        assertEquals(45, degrade.duracaoMinutos());
        assertNull(degrade.intervaloMinutos());
        assertEquals(0, degrade.ordem());
        assertTrue(degrade.ativa());
        verify(variacoes).existsByServicoIdAndNomeIgnoreCase(7L, "Degrade");
    }

    @Test
    void variacaoTemPrecoEDuracaoPropriosSemMudarOServico() {
        service.criar(7L, pedido("Tesoura", "80.00", 60, 10, 2));

        assertEquals(30, corte.getDuracaoMinutos());
        assertEquals(0, new BigDecimal("40.00").compareTo(corte.getPreco()));
    }

    @Test
    void recusaNomeRepetidoNoMesmoServico() {
        when(variacoes.existsByServicoIdAndNomeIgnoreCase(7L, "Social")).thenReturn(true);

        assertThrows(ConflitoException.class, () -> service.criar(7L, pedido("Social", "40.00", 30, null, null)));
        verify(variacoes, never()).save(any());
    }

    @Test
    void recusaNomeCurtoAntesDeConsultarORepositorio() {
        assertThrows(IllegalArgumentException.class, () -> service.criar(7L, pedido(" x ", "40.00", 30, null, null)));
        verifyNoInteractions(variacoes);
    }

    @Test
    void servicoInexistenteResponde404EFilialInativaNaoAceitaAlteracao() {
        when(servicos.findById(99L)).thenReturn(Optional.empty());
        assertThrows(RecursoNaoEncontradoException.class,
                () -> service.criar(99L, pedido("Social", "40.00", 30, null, null)));

        when(filial.isAtiva()).thenReturn(false);
        assertThrows(AccessDeniedException.class, () -> service.criar(7L, pedido("Social", "40.00", 30, null, null)));
        verify(variacoes, never()).save(any());
    }

    @Test
    void atualizarTrocaTodosOsDadosEIgnoraAPropriaVariacaoNoNome() {
        VariacaoServico social = new VariacaoServico(corte, "Social", new BigDecimal("40.00"), 30);
        when(variacoes.findById(3L)).thenReturn(Optional.of(social));

        VariacaoServicoResponse editada = service.atualizar(3L, pedido("social", "42.50", 35, 5, 4));

        verify(variacoes).existsByServicoIdAndNomeIgnoreCaseAndIdNot(7L, "social", 3L);
        assertEquals("social", editada.nome());
        assertEquals(0, new BigDecimal("42.50").compareTo(editada.preco()));
        assertEquals(35, editada.duracaoMinutos());
        assertEquals(5, editada.intervaloMinutos());
        assertEquals(4, editada.ordem());
    }

    @Test
    void desativarNaoApagaAVariacao() {
        VariacaoServico infantil = new VariacaoServico(corte, "Infantil", new BigDecimal("30.00"), 25);
        when(variacoes.findById(4L)).thenReturn(Optional.of(infantil));

        assertFalse(service.alterarAtiva(4L, false).ativa());
        verify(variacoes, never()).delete(any());
        assertEquals("Infantil", infantil.getNome());
    }

    @Test
    void publicoSoVeVariacoesDeServicoAgendavel() {
        VariacaoServico social = new VariacaoServico(corte, "Social", new BigDecimal("40.00"), 30);
        when(variacoes.findByServicoIdAndAtivaTrueOrderByOrdemAscNomeAscIdAsc(7L)).thenReturn(List.of(social));
        assertEquals(List.of("Social"), service.listarPublicas(7L).stream().map(VariacaoServicoResponse::nome).toList());

        corte.getProfissionais().forEach(profissional -> profissional.setAtivo(false));
        assertThrows(RecursoNaoEncontradoException.class, () -> service.listarPublicas(7L));
        corte.getProfissionais().forEach(profissional -> profissional.setAtivo(true));
        corte.setAtivo(false);
        assertThrows(RecursoNaoEncontradoException.class, () -> service.listarPublicas(7L));
    }

    @Test
    void administradorListaTodasDeServicoMesmoNaoAgendavel() {
        corte.setAtivo(false);
        when(variacoes.findByServicoIdOrderByOrdemAscNomeAscIdAsc(7L)).thenReturn(List.of());

        assertTrue(service.listarTodas(7L).isEmpty());
        verify(variacoes, never()).findByServicoIdAndAtivaTrueOrderByOrdemAscNomeAscIdAsc(any());
    }

    @Test
    void informaAFilialDoServicoEDaVariacaoParaConferirPermissao() {
        when(variacoes.findById(3L)).thenReturn(Optional.of(new VariacaoServico(corte, "Social", BigDecimal.TEN, 30)));

        assertEquals(1L, service.unidadeDoServico(7L));
        assertEquals(1L, service.unidadeDa(3L));
        when(variacoes.findById(5L)).thenReturn(Optional.empty());
        assertThrows(RecursoNaoEncontradoException.class, () -> service.unidadeDa(5L));
    }

    private static VariacaoServicoRequest pedido(String nome, String preco, int duracao, Integer intervalo,
                                                 Integer ordem) {
        return new VariacaoServicoRequest(nome, new BigDecimal(preco), duracao, intervalo, null, ordem, null, null);
    }
    @Test
    void recomendacoesSaoAparadasEVaziasViramAusentes() {
        VariacaoServicoResponse criada = service.criar(7L, new VariacaoServicoRequest("Degrade", BigDecimal.TEN, 40,
                null, null, null, "  cabelos lisos e ondulados ", "   "));

        assertEquals("cabelos lisos e ondulados", criada.indicadoPara());
        assertNull(criada.manutencao());
    }

    @Test
    void listaPublicaTrazACapaDeCadaVariacaoNumaConsultaSo() {
        VariacaoServico social = new VariacaoServico(corte, "Social", BigDecimal.TEN, 30);
        VariacaoServico tesoura = new VariacaoServico(corte, "Tesoura", BigDecimal.TEN, 30);
        ReflectionTestUtils.setField(social, "id", 21L);
        ReflectionTestUtils.setField(tesoura, "id", 22L);
        var capa = new FotoVariacao(social, "f".repeat(32),
                new ImagemValidada(new byte[] {1}, "image/png", 300, 300),
                "Corte social visto de lado", 0, Instant.EPOCH);
        ReflectionTestUtils.setField(capa, "id", 90L);
        when(variacoes.findByServicoIdAndAtivaTrueOrderByOrdemAscNomeAscIdAsc(7L)).thenReturn(List.of(social, tesoura));
        when(fotos.findByVariacaoIdInAndCapaTrue(List.of(21L, 22L))).thenReturn(List.of(capa));

        List<VariacaoServicoResponse> lista = service.listarPublicas(7L);

        assertEquals("/api/fotos/90/conteudo", lista.get(0).capa().url());
        assertEquals("Corte social visto de lado", lista.get(0).capa().textoAlternativo());
        assertNull(lista.get(1).capa());
        verify(fotos, times(1)).findByVariacaoIdInAndCapaTrue(any());
    }
}
