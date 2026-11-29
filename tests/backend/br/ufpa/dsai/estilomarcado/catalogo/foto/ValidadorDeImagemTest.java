package br.ufpa.dsai.estilomarcado.catalogo.foto;

import static org.junit.jupiter.api.Assertions.*;

import java.awt.Color;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;

import javax.imageio.ImageIO;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class ValidadorDeImagemTest {

    @Test
    void aceitaJpegEPngDevolvendoTipoEDimensoesDaPropriaImagem() throws IOException {
        ImagemValidada jpeg = ValidadorDeImagem.validar(imagem("jpeg", 800, 600, BufferedImage.TYPE_INT_RGB));
        assertEquals("image/jpeg", jpeg.tipoConteudo());
        assertEquals(800, jpeg.largura());
        assertEquals(600, jpeg.altura());

        ImagemValidada png = ValidadorDeImagem.validar(imagem("png", 300, 450, BufferedImage.TYPE_INT_ARGB));
        assertEquals("image/png", png.tipoConteudo());
        assertEquals(300, png.largura());
        assertEquals(450, ImageIO.read(new ByteArrayInputStream(png.bytes())).getHeight());
    }

    @Test
    void regravarTiraOExifComLocalizacaoDoJpeg() throws IOException {
        byte[] original = imagem("jpeg", 400, 400, BufferedImage.TYPE_INT_RGB);
        byte[] comExif = inserirDepoisDoInicio(original, segmentoExif("GPS -1.4558 -48.5039"));
        assertTrue(contem(comExif, "GPS -1.4558"));

        byte[] gravada = ValidadorDeImagem.validar(comExif).bytes();

        assertFalse(contem(gravada, "Exif"));
        assertFalse(contem(gravada, "GPS -1.4558"));
    }

    @Test
    void regravarTiraBlocosDeTextoDoPng() throws IOException {
        byte[] original = imagem("png", 400, 400, BufferedImage.TYPE_INT_RGB);
        // Bloco tEXt logo depois do IHDR (8 de assinatura + 25 do IHDR).
        byte[] comTexto = inserir(original, 33, chunkTexto("Comment", "telefone 91 99999-0000"));
        assertNotNull(ImageIO.read(new ByteArrayInputStream(comTexto)));

        assertFalse(contem(ValidadorDeImagem.validar(comTexto).bytes(), "99999-0000"));
    }

    @Test
    void conteudoAnexadoDepoisDaImagemNaoEGravado() throws IOException {
        byte[] original = imagem("png", 400, 400, BufferedImage.TYPE_INT_RGB);
        byte[] poliglota = concatenar(original, "<script>alert(1)</script>".getBytes(StandardCharsets.UTF_8));

        assertFalse(contem(ValidadorDeImagem.validar(poliglota).bytes(), "<script>"));
    }

    @Test
    void recusaArquivoVazioOuAusente() {
        assertThrows(ImagemInvalidaException.class, () -> ValidadorDeImagem.validar(null));
        assertThrows(ImagemInvalidaException.class, () -> ValidadorDeImagem.validar(new byte[0]));
    }

    @Test
    void recusaArquivoAcimaDe2MbAntesDeDecodificar() {
        byte[] grande = Arrays.copyOf(new byte[] {(byte) 0x89, 'P', 'N', 'G', '\r', '\n', 0x1A, '\n'},
                ValidadorDeImagem.TAMANHO_MAXIMO + 1);

        ImagemInvalidaException erro = assertThrows(ImagemInvalidaException.class,
                () -> ValidadorDeImagem.validar(grande));
        assertTrue(erro.getMessage().contains("2 MB"));
    }

    @Test
    void recusaOutrosFormatosMesmoComNomeOuTipoDeImagem() throws IOException {
        assertThrows(ImagemInvalidaException.class, () -> ValidadorDeImagem.validar(imagem("gif", 400, 400,
                BufferedImage.TYPE_INT_RGB)));
        assertThrows(ImagemInvalidaException.class, () -> ValidadorDeImagem.validar(imagem("bmp", 400, 400,
                BufferedImage.TYPE_INT_RGB)));
        assertThrows(ImagemInvalidaException.class, () -> ValidadorDeImagem.validar(
                "<html><body>foto.jpg</body></html>".getBytes(StandardCharsets.UTF_8)));
    }

    @Test
    void recusaCabecalhoDeImagemSemImagemValidaDepois() {
        byte[] falsoPng = concatenar(new byte[] {(byte) 0x89, 'P', 'N', 'G', '\r', '\n', 0x1A, '\n'},
                "nao sou uma imagem".getBytes(StandardCharsets.UTF_8));
        byte[] falsoJpeg = new byte[] {(byte) 0xFF, (byte) 0xD8, (byte) 0xFF, 0, 1, 2, 3};

        assertThrows(ImagemInvalidaException.class, () -> ValidadorDeImagem.validar(falsoPng));
        assertThrows(ImagemInvalidaException.class, () -> ValidadorDeImagem.validar(falsoJpeg));
    }

    @ParameterizedTest
    @CsvSource({"199, 400", "400, 199", "4001, 200", "200, 4001"})
    void recusaDimensoesForaDe200a4000(int largura, int altura) throws IOException {
        byte[] bytes = imagem("png", largura, altura, BufferedImage.TYPE_BYTE_GRAY);

        ImagemInvalidaException erro = assertThrows(ImagemInvalidaException.class,
                () -> ValidadorDeImagem.validar(bytes));
        assertTrue(erro.getMessage().contains("pixels"));
    }

    @Test
    void aceitaExatamenteOsLimitesDeDimensao() throws IOException {
        assertEquals(200, ValidadorDeImagem.validar(imagem("png", 200, 200, BufferedImage.TYPE_BYTE_GRAY)).largura());
        assertEquals(4000, ValidadorDeImagem.validar(imagem("png", 4000, 200, BufferedImage.TYPE_BYTE_GRAY))
                .largura());
    }

    private static byte[] imagem(String formato, int largura, int altura, int tipo) throws IOException {
        BufferedImage imagem = new BufferedImage(largura, altura, tipo);
        var pincel = imagem.createGraphics();
        pincel.setColor(new Color(120, 60, 80));
        pincel.fillRect(0, 0, largura / 2, altura / 2);
        pincel.dispose();
        ByteArrayOutputStream saida = new ByteArrayOutputStream();
        assertTrue(ImageIO.write(imagem, formato, saida), "sem escritor para " + formato);
        return saida.toByteArray();
    }

    /** Segmento APP1 com cabecalho Exif e um texto qualquer como conteudo. */
    private static byte[] segmentoExif(String conteudo) {
        byte[] dados = concatenar("Exif\0\0".getBytes(StandardCharsets.ISO_8859_1),
                conteudo.getBytes(StandardCharsets.ISO_8859_1));
        int tamanho = dados.length + 2;
        return concatenar(new byte[] {(byte) 0xFF, (byte) 0xE1, (byte) (tamanho >> 8), (byte) tamanho}, dados);
    }

    private static byte[] chunkTexto(String chave, String valor) {
        byte[] dados = concatenar((chave + "\0").getBytes(StandardCharsets.ISO_8859_1),
                valor.getBytes(StandardCharsets.ISO_8859_1));
        byte[] tipoEDados = concatenar("tEXt".getBytes(StandardCharsets.ISO_8859_1), dados);
        java.util.zip.CRC32 crc = new java.util.zip.CRC32();
        crc.update(tipoEDados);
        long valorCrc = crc.getValue();
        int tamanho = dados.length;
        return concatenar(concatenar(new byte[] {(byte) (tamanho >> 24), (byte) (tamanho >> 16),
                (byte) (tamanho >> 8), (byte) tamanho}, tipoEDados), new byte[] {(byte) (valorCrc >> 24),
                (byte) (valorCrc >> 16), (byte) (valorCrc >> 8), (byte) valorCrc});
    }

    private static byte[] inserirDepoisDoInicio(byte[] jpeg, byte[] segmento) {
        return inserir(jpeg, 2, segmento);
    }

    private static byte[] inserir(byte[] base, int posicao, byte[] trecho) {
        return concatenar(concatenar(Arrays.copyOf(base, posicao), trecho),
                Arrays.copyOfRange(base, posicao, base.length));
    }

    private static byte[] concatenar(byte[] a, byte[] b) {
        byte[] junto = Arrays.copyOf(a, a.length + b.length);
        System.arraycopy(b, 0, junto, a.length, b.length);
        return junto;
    }

    private static boolean contem(byte[] bytes, String texto) {
        return new String(bytes, StandardCharsets.ISO_8859_1).contains(texto);
    }
}
