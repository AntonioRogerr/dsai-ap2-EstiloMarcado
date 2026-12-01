package br.ufpa.dsai.estilomarcado.fidelidade.carteira;

import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import br.ufpa.dsai.estilomarcado.fidelidade.carteira.LancamentoDePontos.Origem;
import br.ufpa.dsai.estilomarcado.fidelidade.carteira.LancamentoDePontos.Tipo;

/**
 * Lancamentos em CSV para planilhas em portugues: separador ponto e virgula,
 * UTF-8 com BOM, datas na hora local e texto protegido contra formulas.
 */
public final class CsvDeLancamentos {

    static final String BOM = "﻿";
    static final String FIM_DE_LINHA = "\r\n";
    static final List<String> CABECALHO = List.of("Data", "Cliente", "Tipo", "Origem", "Pontos", "Saldo depois",
            "Serviço", "Início do atendimento", "Versão da regra", "Vencimento", "Autor", "Motivo");

    private static final DateTimeFormatter DATA_HORA = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm");
    private static final Map<Tipo, String> TIPOS = Map.of(Tipo.CREDITO, "Crédito", Tipo.DEBITO, "Débito",
            Tipo.ESTORNO, "Estorno", Tipo.EXPIRACAO, "Expiração");
    private static final Map<Origem, String> ORIGENS = Map.of(Origem.ATENDIMENTO, "Atendimento",
            Origem.AJUSTE, "Ajuste", Origem.VALIDADE, "Validade");

    private CsvDeLancamentos() {
    }

    /** Um lancamento como linha da planilha; os campos opcionais podem ser nulos. */
    public record Linha(Instant ocorridoEm, String cliente, Tipo tipo, Origem origem, long pontos, long saldoApos,
                        String servico, Instant inicioDoAtendimento, Integer versao, Instant venceEm, String autor,
                        String motivo) {}

    /** O arquivo inteiro, com o cabecalho, no fuso informado. */
    public static String gerar(List<Linha> linhas, ZoneId fuso) {
        return BOM + Stream.concat(Stream.of(linha(CABECALHO)), linhas.stream().map(l -> linha(campos(l, fuso))))
                .collect(Collectors.joining(FIM_DE_LINHA, "", FIM_DE_LINHA));
    }

    static List<String> campos(Linha l, ZoneId fuso) {
        return List.of(data(l.ocorridoEm(), fuso), texto(l.cliente()), TIPOS.get(l.tipo()), ORIGENS.get(l.origem()),
                Long.toString(l.pontos()), Long.toString(l.saldoApos()), texto(l.servico()),
                data(l.inicioDoAtendimento(), fuso), l.versao() == null ? "" : l.versao().toString(),
                data(l.venceEm(), fuso), texto(l.autor()), texto(l.motivo()));
    }

    private static String linha(List<String> campos) {
        return campos.stream().map(CsvDeLancamentos::aspas).collect(Collectors.joining(";"));
    }

    /** Entre aspas quando tem separador, aspas ou quebra de linha; aspas internas dobradas. */
    static String aspas(String campo) {
        if (campo.contains(";") || campo.contains("\"") || campo.contains("\n") || campo.contains("\r")) {
            return '"' + campo.replace("\"", "\"\"") + '"';
        }
        return campo;
    }

    /** Texto livre: vazio quando nulo e com apostrofo quando a planilha o leria como formula. */
    static String texto(String valor) {
        if (valor == null || valor.isEmpty()) {
            return "";
        }
        char primeiro = valor.charAt(0);
        return primeiro == '=' || primeiro == '+' || primeiro == '-' || primeiro == '@' || primeiro == '\t'
                ? "'" + valor : valor;
    }

    static String data(Instant instante, ZoneId fuso) {
        return instante == null ? "" : DATA_HORA.format(instante.atZone(fuso));
    }
}
