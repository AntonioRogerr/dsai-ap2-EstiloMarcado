-- Categoria agrupa servicos de uma filial (ex.: Cabelo, Barba). E apenas
-- agrupamento: nao participa da agenda nem do motor de disponibilidade.
CREATE TABLE categoria_servico (
    id BIGSERIAL PRIMARY KEY,
    unidade_id BIGINT NOT NULL,
    nome VARCHAR(80) NOT NULL,
    descricao VARCHAR(500),
    ordem INTEGER NOT NULL DEFAULT 0,
    ativa BOOLEAN NOT NULL DEFAULT TRUE,
    CONSTRAINT fk_categoria_servico_unidade
        FOREIGN KEY (unidade_id) REFERENCES unidade (id),
    CONSTRAINT ck_categoria_servico_nome
        CHECK (char_length(btrim(nome)) BETWEEN 2 AND 80),
    CONSTRAINT ck_categoria_servico_ordem
        CHECK (ordem BETWEEN 0 AND 999)
);

-- Mesma regra de nome do servico (V14): unico na filial sem diferenciar
-- maiusculas, inclusive entre categorias inativas.
CREATE UNIQUE INDEX uk_categoria_servico_unidade_nome_normalizado
    ON categoria_servico (unidade_id, lower(btrim(nome)));

-- Servicos existentes ficam sem categoria; nenhuma coluna existente muda.
ALTER TABLE servico ADD COLUMN categoria_id BIGINT;
ALTER TABLE servico ADD CONSTRAINT fk_servico_categoria
    FOREIGN KEY (categoria_id) REFERENCES categoria_servico (id);
CREATE INDEX ix_servico_categoria ON servico (categoria_id);
