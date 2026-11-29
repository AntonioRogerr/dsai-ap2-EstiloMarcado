package br.ufpa.dsai.estilomarcado.catalogo.foto;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.test.util.ReflectionTestUtils;

import br.ufpa.dsai.estilomarcado.catalogo.api.exception.RecursoNaoEncontradoException;
import br.ufpa.dsai.estilomarcado.catalogo.api.exception.RegraDeNegocioException;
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
        when(fotos.findById(99L)).thenReturn(Optional.empty());
        assertThrows(RecursoNaoEncontradoException.class, () -> service.descrever(99L, "Vista frontal", 1));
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
        return foto;
    }
}
