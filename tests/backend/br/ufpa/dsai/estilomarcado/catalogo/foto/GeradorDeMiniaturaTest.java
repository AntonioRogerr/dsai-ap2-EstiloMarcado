package br.ufpa.dsai.estilomarcado.catalogo.foto;

import static org.junit.jupiter.api.Assertions.*;

import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.IOException;

import javax.imageio.ImageIO;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class GeradorDeMiniaturaTest {

    @ParameterizedTest
    @CsvSource({
            "png, 1200, 800, 400, 267",
            "jpeg, 800, 1600, 200, 400",
            "png, 4000, 200, 400, 20",
            "jpeg, 401, 200, 400, 200",
            "png, 4000, 4000, 400, 400"})
    void reduzOLadoMaiorPara400MantendoProporcaoEFormato(String formato, int largura, int altura,
                                                         int larguraEsperada, int alturaEsperada) throws IOException {
        ImagemValidada original = ValidadorDeImagem.validar(
                ImagensDeTeste.imagem(formato, largura, altura, BufferedImage.TYPE_INT_RGB));

        ImagemValidada miniatura = GeradorDeMiniatura.gerar(original).orElseThrow();

        assertEquals(original.tipoConteudo(), miniatura.tipoConteudo());
        assertEquals(larguraEsperada, miniatura.largura());
        assertEquals(alturaEsperada, miniatura.altura());
        BufferedImage lida = ImageIO.read(new ByteArrayInputStream(miniatura.bytes()));
        assertEquals(larguraEsperada, lida.getWidth());
        assertEquals(alturaEsperada, lida.getHeight());
    }

    @ParameterizedTest
    @CsvSource({"400, 400", "200, 400", "400, 250"})
    void imagemQueJaCabeNaoGanhaCopia(int largura, int altura) {
        ImagemValidada original = ValidadorDeImagem.validar(ImagensDeTeste.png(largura, altura));

        assertTrue(GeradorDeMiniatura.gerar(original).isEmpty());
    }

    @Test
    void miniaturaEMenorQueAOriginal() {
        ImagemValidada original = ValidadorDeImagem.validar(ImagensDeTeste.jpeg(2400, 1600));

        ImagemValidada miniatura = GeradorDeMiniatura.gerar(original).orElseThrow();

        assertTrue(miniatura.bytes().length < original.bytes().length);
    }

    @Test
    void preservaATransparenciaDoPng() throws IOException {
        ImagemValidada original = ValidadorDeImagem.validar(
                ImagensDeTeste.imagem("png", 800, 800, BufferedImage.TYPE_INT_ARGB));

        BufferedImage lida = ImageIO.read(new ByteArrayInputStream(GeradorDeMiniatura.gerar(original)
                .orElseThrow().bytes()));

        assertTrue(lida.getColorModel().hasAlpha());
    }
}
