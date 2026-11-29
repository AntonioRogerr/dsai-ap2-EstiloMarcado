package br.ufpa.dsai.estilomarcado.catalogo.foto;

import java.awt.Color;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;

import javax.imageio.ImageIO;

/** Gera imagens pequenas em memoria para os testes de foto. */
public final class ImagensDeTeste {

    private ImagensDeTeste() {
    }

    public static byte[] png(int largura, int altura) {
        return imagem("png", largura, altura, BufferedImage.TYPE_INT_RGB);
    }

    public static byte[] jpeg(int largura, int altura) {
        return imagem("jpeg", largura, altura, BufferedImage.TYPE_INT_RGB);
    }

    /** Imagem com um quadrado colorido, no formato e tipo de pixel pedidos. */
    public static byte[] imagem(String formato, int largura, int altura, int tipo) {
        BufferedImage imagem = new BufferedImage(largura, altura, tipo);
        var pincel = imagem.createGraphics();
        pincel.setColor(new Color(120, 60, 80));
        pincel.fillRect(0, 0, largura / 2, altura / 2);
        pincel.dispose();
        ByteArrayOutputStream saida = new ByteArrayOutputStream();
        try {
            if (!ImageIO.write(imagem, formato, saida)) {
                throw new IllegalStateException("sem escritor para " + formato);
            }
        } catch (IOException ex) {
            throw new UncheckedIOException(ex);
        }
        return saida.toByteArray();
    }
}
