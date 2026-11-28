package br.ufpa.dsai.estilomarcado.catalogo.service;

/**
 * Regra comum aos nomes de categorias e variacoes: aparar espacos nas pontas
 * e exigir de 2 caracteres ate o limite da coluna.
 */
final class NomeDoCatalogo {

    static final int MINIMO = 2;
    static final int MAXIMO = 80;

    private NomeDoCatalogo() {
    }

    static String normalizar(String nome) {
        String aparado = nome == null ? "" : nome.trim();
        if (aparado.length() < MINIMO || aparado.length() > MAXIMO) {
            throw new IllegalArgumentException("nome deve ter entre " + MINIMO + " e " + MAXIMO + " caracteres");
        }
        return aparado;
    }

    /** Descricao vazia ou so com espacos e gravada como ausente. */
    static String descricao(String descricao) {
        return descricao == null || descricao.isBlank() ? null : descricao.trim();
    }

    static int ordem(Integer ordem) {
        return ordem == null ? 0 : ordem;
    }
}
