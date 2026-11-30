package br.ufpa.dsai.estilomarcado.relatorio;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;

/**
 * CSV pronto para abrir em planilha brasileira: UTF-8 com BOM, separador
 * {@code ;}, linhas em CRLF e escape RFC 4180. Texto que a planilha leria como
 * formula ganha um apostrofo na frente.
 */
public final class PlanilhaCsv {

    static final char SEPARADOR = ';';
    private static final String FIM_DE_LINHA = "\r\n";
    private static final byte[] BOM = {(byte) 0xEF, (byte) 0xBB, (byte) 0xBF};
    private static final DateTimeFormatter DATA = DateTimeFormatter.ofPattern("dd/MM/yyyy");
    private static final DateTimeFormatter DATA_HORA = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm");

    private final StringBuilder conteudo = new StringBuilder();
    private final int colunas;

    public PlanilhaCsv(String... cabecalho) {
        if (cabecalho.length == 0) {
            throw new IllegalArgumentException("a planilha precisa de cabecalho");
        }
        this.colunas = cabecalho.length;
        escrever((Object[]) cabecalho);
    }

    /** Acrescenta uma linha com o mesmo numero de colunas do cabecalho. */
    public PlanilhaCsv linha(Object... celulas) {
        if (celulas.length != colunas) {
            throw new IllegalArgumentException("linha com " + celulas.length + " colunas; esperado " + colunas);
        }
        escrever(celulas);
        return this;
    }

    /** Texto da planilha, sem o BOM. */
    public String texto() {
        return conteudo.toString();
    }

    /** Bytes do arquivo, com BOM para a planilha reconhecer o UTF-8. */
    public byte[] bytes() {
        byte[] texto = conteudo.toString().getBytes(StandardCharsets.UTF_8);
        byte[] arquivo = new byte[BOM.length + texto.length];
        System.arraycopy(BOM, 0, arquivo, 0, BOM.length);
        System.arraycopy(texto, 0, arquivo, BOM.length, texto.length);
        return arquivo;
    }

    /** Fracao de 0 a 1 em percentual com uma casa e virgula ("87,5"); nula vira vazio. */
    public static String percentual(BigDecimal fracao) {
        if (fracao == null) {
            return "";
        }
        return fracao.movePointRight(2).setScale(1, RoundingMode.HALF_UP).toPlainString().replace('.', ',');
    }

    private void escrever(Object... celulas) {
        for (int i = 0; i < celulas.length; i++) {
            if (i > 0) {
                conteudo.append(SEPARADOR);
            }
            conteudo.append(celula(celulas[i]));
        }
        conteudo.append(FIM_DE_LINHA);
    }

    static String celula(Object valor) {
        if (valor == null) {
            return "";
        }
        if (valor instanceof Number numero) {
            return numero.toString();
        }
        String texto = switch (valor) {
            case LocalDateTime dataHora -> dataHora.format(DATA_HORA);
            case LocalDate data -> data.format(DATA);
            default -> neutralizarFormula(valor.toString());
        };
        return precisaDeAspas(texto) ? '"' + texto.replace("\"", "\"\"") + '"' : texto;
    }

    private static String neutralizarFormula(String texto) {
        if (!texto.isEmpty() && "=+-@\t\r".indexOf(texto.charAt(0)) >= 0) {
            return "'" + texto;
        }
        return texto;
    }

    private static boolean precisaDeAspas(String texto) {
        return texto.indexOf(SEPARADOR) >= 0 || texto.indexOf('"') >= 0
                || texto.indexOf('\n') >= 0 || texto.indexOf('\r') >= 0;
    }
}
