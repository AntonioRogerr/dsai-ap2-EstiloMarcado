package br.ufpa.dsai.estilomarcado.catalogo.foto;

import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.Optional;

import javax.imageio.ImageIO;

/**
 * Reduz uma imagem ja validada para no maximo {@value #LADO_MAXIMO} px no
 * lado maior, mantendo a proporcao e o formato. A reducao e feita pela metade
 * enquanto a imagem tiver mais que o dobro do alvo, o que evita o serrilhado
 * de reduzir 4000 px para 400 px de uma vez.
 */
public final class GeradorDeMiniatura {

    public static final int LADO_MAXIMO = 400;

    private GeradorDeMiniatura() {
    }

    /** Vazio quando a imagem ja cabe na miniatura: nesse caso a miniatura e a propria original. */
    public static Optional<ImagemValidada> gerar(ImagemValidada original) {
        if (original.largura() <= LADO_MAXIMO && original.altura() <= LADO_MAXIMO) {
            return Optional.empty();
        }
        double escala = (double) LADO_MAXIMO / Math.max(original.largura(), original.altura());
        int largura = Math.max(1, (int) Math.round(original.largura() * escala));
        int altura = Math.max(1, (int) Math.round(original.altura() * escala));

        BufferedImage reduzida = reduzir(ler(original.bytes()), largura, altura);
        return Optional.of(new ImagemValidada(ValidadorDeImagem.gravar(reduzida, original.tipoConteudo()),
                original.tipoConteudo(), largura, altura));
    }

    private static BufferedImage reduzir(BufferedImage imagem, int largura, int altura) {
        BufferedImage atual = imagem;
        while (atual.getWidth() / 2 >= largura && atual.getHeight() / 2 >= altura) {
            atual = redimensionar(atual, atual.getWidth() / 2, atual.getHeight() / 2);
        }
        return redimensionar(atual, largura, altura);
    }

    private static BufferedImage redimensionar(BufferedImage imagem, int largura, int altura) {
        int tipo = imagem.getColorModel().hasAlpha() ? BufferedImage.TYPE_INT_ARGB : BufferedImage.TYPE_INT_RGB;
        BufferedImage destino = new BufferedImage(largura, altura, tipo);
        var pincel = destino.createGraphics();
        try {
            pincel.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
            pincel.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
            pincel.drawImage(imagem, 0, 0, largura, altura, null);
        } finally {
            pincel.dispose();
        }
        return destino;
    }

    private static BufferedImage ler(byte[] bytes) {
        try {
            BufferedImage imagem = ImageIO.read(new ByteArrayInputStream(bytes));
            if (imagem == null) {
                throw new IllegalArgumentException("imagem validada ilegivel");
            }
            return imagem;
        } catch (IOException ex) {
            throw new UncheckedIOException(ex);
        }
    }
}
