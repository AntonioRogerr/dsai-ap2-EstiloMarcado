package br.ufpa.dsai.estilomarcado.catalogo.foto;

import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.Arrays;
import java.util.Iterator;

import javax.imageio.IIOImage;
import javax.imageio.ImageIO;
import javax.imageio.ImageReader;
import javax.imageio.ImageWriteParam;
import javax.imageio.ImageWriter;
import javax.imageio.stream.ImageInputStream;
import javax.imageio.stream.ImageOutputStream;

/**
 * Aceita so JPEG e PNG reconhecidos pelos primeiros bytes, confere tamanho e
 * dimensoes antes de decodificar e grava a imagem de novo no mesmo formato.
 *
 * <p>Regravar descarta metadados (EXIF, inclusive localizacao GPS, e blocos de
 * texto do PNG) e qualquer conteudo anexado ao arquivo que nao seja a
 * imagem.</p>
 */
public final class ValidadorDeImagem {

    public static final int TAMANHO_MAXIMO = 2 * 1024 * 1024;
    public static final int DIMENSAO_MINIMA = 200;
    public static final int DIMENSAO_MAXIMA = 4000;

    private static final byte[] ASSINATURA_PNG = {(byte) 0x89, 'P', 'N', 'G', '\r', '\n', 0x1A, '\n'};
    private static final float QUALIDADE_JPEG = 0.9f;

    private ValidadorDeImagem() {
    }

    public static ImagemValidada validar(byte[] enviado) {
        if (enviado == null || enviado.length == 0) {
            throw new ImagemInvalidaException("envie um arquivo de imagem");
        }
        if (enviado.length > TAMANHO_MAXIMO) {
            throw new ImagemInvalidaException("a imagem deve ter no maximo 2 MB");
        }
        Formato formato = Formato.dos(enviado);
        BufferedImage imagem = decodificar(enviado, formato);
        byte[] regravada = regravar(imagem, formato);
        if (regravada.length > TAMANHO_MAXIMO) {
            throw new ImagemInvalidaException("a imagem deve ter no maximo 2 MB");
        }
        return new ImagemValidada(regravada, formato.tipoConteudo, imagem.getWidth(), imagem.getHeight());
    }

    /** Le largura e altura do cabecalho e so decodifica se estiverem no intervalo. */
    private static BufferedImage decodificar(byte[] bytes, Formato formato) {
        try (ImageInputStream entrada = ImageIO.createImageInputStream(new ByteArrayInputStream(bytes))) {
            Iterator<ImageReader> leitores = ImageIO.getImageReadersByFormatName(formato.nomeImageIo);
            ImageReader leitor = leitores.next();
            try {
                leitor.setInput(entrada, true, true);
                exigirDimensoes(leitor.getWidth(0), leitor.getHeight(0));
                return leitor.read(0);
            } finally {
                leitor.dispose();
            }
        } catch (IOException | RuntimeException ex) {
            if (ex instanceof ImagemInvalidaException invalida) {
                throw invalida;
            }
            throw new ImagemInvalidaException("o arquivo nao e uma imagem " + formato.nomeImageIo.toUpperCase()
                    + " valida");
        }
    }

    private static void exigirDimensoes(int largura, int altura) {
        if (largura < DIMENSAO_MINIMA || altura < DIMENSAO_MINIMA
                || largura > DIMENSAO_MAXIMA || altura > DIMENSAO_MAXIMA) {
            throw new ImagemInvalidaException("a imagem deve ter de " + DIMENSAO_MINIMA + " a " + DIMENSAO_MAXIMA
                    + " pixels de largura e de altura");
        }
    }

    /** Grava a imagem no formato do tipo informado ({@code image/jpeg} ou {@code image/png}). */
    static byte[] gravar(BufferedImage imagem, String tipoConteudo) {
        return regravar(imagem, Formato.doTipo(tipoConteudo));
    }

    private static byte[] regravar(BufferedImage imagem, Formato formato) {
        ByteArrayOutputStream saida = new ByteArrayOutputStream();
        ImageWriter escritor = ImageIO.getImageWritersByFormatName(formato.nomeImageIo).next();
        try (ImageOutputStream destino = ImageIO.createImageOutputStream(saida)) {
            escritor.setOutput(destino);
            ImageWriteParam parametros = escritor.getDefaultWriteParam();
            if (formato == Formato.JPEG) {
                parametros.setCompressionMode(ImageWriteParam.MODE_EXPLICIT);
                parametros.setCompressionQuality(QUALIDADE_JPEG);
            }
            escritor.write(null, new IIOImage(semTransparenciaSeJpeg(imagem, formato), null, null), parametros);
        } catch (IOException ex) {
            throw new ImagemInvalidaException("nao foi possivel processar a imagem");
        } finally {
            escritor.dispose();
        }
        return saida.toByteArray();
    }

    /** O JPEG nao tem canal alfa; uma imagem com alfa e copiada para RGB antes de gravar. */
    private static BufferedImage semTransparenciaSeJpeg(BufferedImage imagem, Formato formato) {
        if (formato != Formato.JPEG || !imagem.getColorModel().hasAlpha()) {
            return imagem;
        }
        BufferedImage rgb = new BufferedImage(imagem.getWidth(), imagem.getHeight(), BufferedImage.TYPE_INT_RGB);
        rgb.createGraphics().drawImage(imagem, 0, 0, java.awt.Color.WHITE, null);
        return rgb;
    }

    private enum Formato {
        JPEG("jpeg", "image/jpeg"),
        PNG("png", "image/png");

        final String nomeImageIo;
        final String tipoConteudo;

        Formato(String nomeImageIo, String tipoConteudo) {
            this.nomeImageIo = nomeImageIo;
            this.tipoConteudo = tipoConteudo;
        }

        static Formato doTipo(String tipoConteudo) {
            for (Formato formato : values()) {
                if (formato.tipoConteudo.equals(tipoConteudo)) {
                    return formato;
                }
            }
            throw new IllegalArgumentException("tipo de imagem nao suportado: " + tipoConteudo);
        }

        static Formato dos(byte[] bytes) {
            if (bytes.length >= 3 && (bytes[0] & 0xFF) == 0xFF && (bytes[1] & 0xFF) == 0xD8
                    && (bytes[2] & 0xFF) == 0xFF) {
                return JPEG;
            }
            if (bytes.length >= ASSINATURA_PNG.length
                    && Arrays.equals(Arrays.copyOf(bytes, ASSINATURA_PNG.length), ASSINATURA_PNG)) {
                return PNG;
            }
            throw new ImagemInvalidaException("envie uma imagem JPEG ou PNG");
        }
    }
}
