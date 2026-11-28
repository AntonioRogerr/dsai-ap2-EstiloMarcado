package br.ufpa.dsai.estilomarcado.estabelecimento.service;

import java.text.Normalizer;
import java.util.Locale;

/**
 * Termo das buscas publicas (filiais e catalogo de uma filial): opcional; com
 * valor, de 2 a 80 caracteres sem caracteres de controle. Sai sem acentos e
 * em minusculas, para comparar com {@code unaccent(lower(...))} no banco.
 */
public final class TermoDeBusca {

    private TermoDeBusca() {
    }

    /** Devolve {@code ""} quando nao ha termo. */
    public static String normalizar(String busca) {
        String limpa = busca == null ? "" : busca.trim();
        if (!limpa.isEmpty() && (limpa.length() < 2 || limpa.length() > 80
                || limpa.codePoints().anyMatch(Character::isISOControl))) {
            throw new ConsultaFiliaisInvalidaException("busca", "informe de 2 a 80 caracteres");
        }
        return Normalizer.normalize(limpa, Normalizer.Form.NFD)
                .replaceAll("\\p{M}+", "").toLowerCase(Locale.ROOT);
    }
}
