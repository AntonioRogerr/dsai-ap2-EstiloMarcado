package br.ufpa.dsai.estilomarcado.catalogo.foto;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

import java.math.BigDecimal;
import java.time.*;
import java.util.*;

import org.junit.jupiter.api.*;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.*;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.test.util.ReflectionTestUtils;

import br.ufpa.dsai.estilomarcado.catalogo.api.exception.*;
import br.ufpa.dsai.estilomarcado.catalogo.model.*;
import br.ufpa.dsai.estilomarcado.catalogo.repository.VariacaoServicoRepository;

@ExtendWith(MockitoExtension.class)
class FotoVariacaoServiceTest {

    static final Instant AGORA = Instant.parse("2026-11-29T15:00:00Z");

    @Mock FotoVariacaoRepository fotos;
    @Mock VariacaoServicoRepository variacoes;
    @Mock ArmazenamentoDeFotos armazenamento;
    @Mock Unidade filial;

    FotoVariacaoService service;
    Servico corte;
    VariacaoServico degrade;

    @BeforeEach
    void variacaoVisivel() {
        service = new FotoVariacaoService(fotos, variacoes, armazenamento, Clock.fixed(AGORA, ZoneOffset.UTC));
        lenient().when(filial.getId()).thenReturn(1L);
        lenient().when(filial.isAtiva()).thenReturn(true);
        corte = new Servico(filial, "Corte", 30, BigDecimal.TEN);
        corte.substituirProfissionais(Set.of(new Profissional("Ana", filial)));
        degrade = new VariacaoServico(corte, "Degrade", BigDecimal.TEN, 40);
        ReflectionTestUtils.setField(degrade, "id", 5L);
        lenient().when(variacoes.travar(5L)).thenReturn(Optional.of(degrade));
        lenient().when(variacoes.findById(5L)).thenReturn(Optional.of(degrade));
        lenient().when(fotos.save(any())).thenAnswer(chamada -> chamada.getArgument(0));
        lenient().when(fotos.maiorOrdem(5L)).thenReturn(-1);
    }

    @Test
    void primeiraFotoViraCapaNaOrdemZeroComOsDadosDaImagemRegravada() {
        FotoVariacaoResponse foto = service.enviar(5L, ImagensDeTeste.jpeg(640, 480), "  Degrade baixo, vista lateral ");

        assertTrue(foto.capa());
        assertEquals(0, foto.ordem());
        assertEquals("Degrade baixo, vista lateral", foto.textoAlternativo());
        assertEquals("image/jpeg", foto.tipoConteudo());
        assertEquals(640, foto.largura());
        assertEquals(480, foto.altura());

        ArgumentCaptor<FotoVariacao> salva = ArgumentCaptor.forClass(FotoVariacao.class);
        verify(fotos).save(salva.capture());
        assertEquals(AGORA, salva.getValue().getCriadaEm());
        verify(armazenamento).gravar(eq(salva.getValue().getArquivo()), any());
        assertTrue(ArmazenamentoDeFotos.nomeValido(salva.getValue().getArquivo()));
    }

    @Test
    void fotosSeguintesEntramDepoisDaUltimaSemTirarACapa() {
        when(fotos.countByVariacaoId(5L)).thenReturn(2L);
        when(fotos.maiorOrdem(5L)).thenReturn(7);

        FotoVariacaoResponse foto = service.enviar(5L, ImagensDeTeste.png(300, 300), "Vista de tras");

        assertFalse(foto.capa());
        assertEquals(8, foto.ordem());
    }

    @Test
    void oitavaFotoEntraANonaNao() {
        when(fotos.countByVariacaoId(5L)).thenReturn(7L);
        assertDoesNotThrow(() -> service.enviar(5L, ImagensDeTeste.png(300, 300), "Oitava foto"));

        when(fotos.countByVariacaoId(5L)).thenReturn(8L);
        assertThrows(RegraDeNegocioException.class,
                () -> service.enviar(5L, ImagensDeTeste.png(300, 300), "Nona foto"));
        verify(armazenamento, times(1)).gravar(anyString(), any());
    }

    @Test
    void imagemInvalidaNaoGravaNadaNoDiscoNemNoBanco() {
        assertThrows(ImagemInvalidaException.class,
                () -> service.enviar(5L, "nao e imagem".getBytes(), "Foto do corte"));
        verifyNoInteractions(armazenamento);
        verify(fotos, never()).save(any());
    }

    @Test
    void textoAlternativoEObrigatorioDe3a200CaracteresEConferidoAntesDeTravar() {
        for (String texto : new String[] {null, "", "  ab  ", "x".repeat(201)}) {
            assertThrows(IllegalArgumentException.class,
                    () -> service.enviar(5L, ImagensDeTeste.png(300, 300), texto), String.valueOf(texto));
        }
        verify(variacoes, never()).travar(any());
        assertEquals("x".repeat(200), FotoVariacaoService.textoAlternativo("x".repeat(200)));
    }

    @Test
    void variacaoInexistenteResponde404EFilialInativaNaoAceitaFoto() {
        when(variacoes.travar(9L)).thenReturn(Optional.empty());
        assertThrows(RecursoNaoEncontradoException.class,
                () -> service.enviar(9L, ImagensDeTeste.png(300, 300), "Foto do corte"));

        when(filial.isAtiva()).thenReturn(false);
        assertThrows(AccessDeniedException.class,
                () -> service.enviar(5L, ImagensDeTeste.png(300, 300), "Foto do corte"));
        verifyNoInteractions(armazenamento);
    }

    @Test
    void publicoSoVeFotosDeVariacaoAtivaDeServicoAgendavel() {
        when(fotos.findByVariacaoIdOrderByOrdemAscIdAsc(5L)).thenReturn(List.of());
        assertTrue(service.listarPublicas(5L).isEmpty());

        degrade.setAtiva(false);
        assertThrows(RecursoNaoEncontradoException.class, () -> service.listarPublicas(5L));
        degrade.setAtiva(true);
        corte.setAtivo(false);
        assertThrows(RecursoNaoEncontradoException.class, () -> service.listarPublicas(5L));
    }

    @Test
    void administradorVeFotosMesmoDeVariacaoInativa() {
        degrade.setAtiva(false);
        when(fotos.findByVariacaoIdOrderByOrdemAscIdAsc(5L)).thenReturn(List.of());

        assertTrue(service.listarTodas(5L).isEmpty());
        assertEquals(1L, service.unidadeDaVariacao(5L));
    }

    @Test
    void foraDeTransacaoAConfirmacaoRodaNaHora() {
        Runnable confirmar = mock(Runnable.class);
        Runnable desfazer = mock(Runnable.class);

        FotoVariacaoService.depoisDaTransacao(confirmar, desfazer);

        verify(confirmar).run();
        verifyNoInteractions(desfazer);
    }
    @Test
    void descreverTrocaTextoEOrdemDaFoto() {
        FotoVariacao foto = foto(10L, true, 0);

        FotoVariacaoResponse descrita = service.descrever(10L, "  Vista frontal ", 4);

        assertEquals("Vista frontal", descrita.textoAlternativo());
        assertEquals(4, descrita.ordem());
        assertTrue(foto.isCapa());
        verify(variacoes).travar(5L);
    }

    @Test
    void descreverRecusaOrdemForaDe0a999EFotoInexistente() {
        foto(10L, false, 0);
        for (Integer ordem : new Integer[] {null, -1, 1000}) {
            assertThrows(IllegalArgumentException.class, () -> service.descrever(10L, "Vista frontal", ordem));
        }
        when(fotos.variacaoDaFoto(99L)).thenReturn(Optional.empty());
        assertThrows(RecursoNaoEncontradoException.class, () -> service.descrever(99L, "Vista frontal", 1));
        verify(variacoes, never()).travar(any());
    }

    @Test
    void definirCapaTiraAMarcaDaAnteriorEMarcaAPedida() {
        FotoVariacao nova = foto(11L, false, 1);
        when(fotos.saveAndFlush(any())).thenAnswer(chamada -> chamada.getArgument(0));

        assertTrue(service.definirCapa(11L).capa());
        assertTrue(nova.isCapa());
        var ordemDasChamadas = inOrder(variacoes, fotos);
        ordemDasChamadas.verify(variacoes).travar(5L);
        ordemDasChamadas.verify(fotos).desmarcarCapa(5L);
        ordemDasChamadas.verify(fotos).saveAndFlush(nova);
    }

    @Test
    void definirCapaDeQuemJaECapaNaoMexeEmNada() {
        foto(10L, true, 0);

        assertTrue(service.definirCapa(10L).capa());
        verify(fotos, never()).desmarcarCapa(any());
    }

    @Test
    void apagarACapaPromoveAProximaEApagaOArquivo() {
        FotoVariacao capa = foto(10L, true, 0);
        FotoVariacao proxima = foto(12L, false, 2);
        when(fotos.findByVariacaoIdOrderByOrdemAscIdAsc(5L)).thenReturn(List.of(proxima));

        service.apagar(10L);

        verify(fotos).delete(capa);
        assertTrue(proxima.isCapa());
        verify(armazenamento).apagar(capa.getArquivo());
    }

    @Test
    void apagarFotoQueNaoECapaNaoMudaACapa() {
        FotoVariacao comum = foto(12L, false, 2);

        service.apagar(12L);

        verify(fotos, never()).findByVariacaoIdOrderByOrdemAscIdAsc(any());
        verify(armazenamento).apagar(comum.getArquivo());
    }

    @Test
    void organizarFotoDeFilialInativaEProibido() {
        foto(10L, true, 0);
        when(filial.isAtiva()).thenReturn(false);

        assertThrows(AccessDeniedException.class, () -> service.descrever(10L, "Vista frontal", 1));
        assertThrows(AccessDeniedException.class, () -> service.definirCapa(10L));
        assertThrows(AccessDeniedException.class, () -> service.apagar(10L));
        verify(fotos, never()).delete(any());
        verifyNoInteractions(armazenamento);
        assertEquals(1L, service.unidadeDaFoto(10L));
    }

    private FotoVariacao foto(Long id, boolean capa, int ordem) {
        ImagemValidada imagem = new ImagemValidada(new byte[] {1}, "image/png", 300, 300);
        FotoVariacao foto = new FotoVariacao(degrade, ArmazenamentoDeFotos.novoNome(), imagem, "Foto " + id, ordem,
                AGORA);
        foto.marcarCapa(capa);
        ReflectionTestUtils.setField(foto, "id", id);
        lenient().when(fotos.findById(id)).thenReturn(Optional.of(foto));
        lenient().when(fotos.variacaoDaFoto(id)).thenReturn(Optional.of(5L));
        return foto;
    }
    @Test
    void fotoGrandeGanhaMiniaturaGravadaComOutroNome() {
        service.enviar(5L, ImagensDeTeste.png(1200, 800), "Foto grande");

        ArgumentCaptor<FotoVariacao> salva = ArgumentCaptor.forClass(FotoVariacao.class);
        verify(fotos).save(salva.capture());
        FotoVariacao foto = salva.getValue();
        assertTrue(foto.temMiniaturaPropria());
        assertNotEquals(foto.getArquivo(), foto.getArquivoDaMiniatura());
        verify(armazenamento).gravar(eq(foto.getArquivo()), any());
        verify(armazenamento).gravar(eq(foto.getArquivoDaMiniatura()), any());
    }

    @Test
    void fotoPequenaUsaAPropriaOriginalComoMiniatura() {
        service.enviar(5L, ImagensDeTeste.png(400, 300), "Foto pequena");

        ArgumentCaptor<FotoVariacao> salva = ArgumentCaptor.forClass(FotoVariacao.class);
        verify(fotos).save(salva.capture());
        assertFalse(salva.getValue().temMiniaturaPropria());
        assertEquals(salva.getValue().getArquivo(), salva.getValue().getArquivoDaMiniatura());
        verify(armazenamento, times(1)).gravar(anyString(), any());
    }

    @Test
    void apagarRemoveAFotoEAMiniatura() {
        FotoVariacao comMiniatura = foto(13L, false, 3);
        comMiniatura.comMiniatura("a".repeat(32), new ImagemValidada(new byte[] {2}, "image/png", 400, 267));

        service.apagar(13L);

        verify(armazenamento).apagar(comMiniatura.getArquivo());
        verify(armazenamento).apagar("a".repeat(32));
    }

    @Test
    void miniaturaServeOArquivoReduzidoComETagProprio() {
        FotoVariacao comMiniatura = foto(14L, true, 0);
        comMiniatura.comMiniatura("b".repeat(32), new ImagemValidada(new byte[] {2}, "image/png", 400, 267));
        when(armazenamento.ler("b".repeat(32))).thenReturn(Optional.of(new byte[] {7, 7}));
        when(armazenamento.ler(comMiniatura.getArquivo())).thenReturn(Optional.of(new byte[] {9}));

        var miniatura = service.miniatura(14L, false);
        var original = service.conteudo(14L, false);

        assertArrayEquals(new byte[] {7, 7}, miniatura.bytes());
        assertArrayEquals(new byte[] {9}, original.bytes());
        assertNotEquals(miniatura.etag(), original.etag());
        assertTrue(miniatura.publica());
    }

    @Test
    void miniaturaDeVariacaoInvisivelSoParaQuemAdministra() {
        FotoVariacao semMiniatura = foto(15L, true, 0);
        when(armazenamento.ler(semMiniatura.getArquivo())).thenReturn(Optional.of(new byte[] {9}));
        degrade.setAtiva(false);

        assertThrows(RecursoNaoEncontradoException.class, () -> service.miniatura(15L, false));
        var paraOAdministrador = service.miniatura(15L, true);
        assertArrayEquals(new byte[] {9}, paraOAdministrador.bytes());
        assertFalse(paraOAdministrador.publica());
    }
    @Test
    void fotoApagadaPorOutraTransacaoEnquantoEsperavaATravaResponde404() {
        // A primeira consulta ainda acha a foto; depois da trava, ela ja foi apagada.
        when(fotos.variacaoDaFoto(16L)).thenReturn(Optional.of(5L));
        when(fotos.findById(16L)).thenReturn(Optional.empty());

        assertThrows(RecursoNaoEncontradoException.class, () -> service.apagar(16L));
        assertThrows(RecursoNaoEncontradoException.class, () -> service.definirCapa(16L));
        verify(fotos, never()).delete(any());
        verifyNoInteractions(armazenamento);
    }

    @Test
    void fotoSoELidaDepoisDeTravarAVariacao() {
        foto(17L, false, 1);

        service.apagar(17L);

        var ordem = inOrder(fotos, variacoes);
        ordem.verify(fotos).variacaoDaFoto(17L);
        ordem.verify(variacoes).travar(5L);
        ordem.verify(fotos).findById(17L);
        verify(fotos, times(1)).findById(17L);
    }
}
