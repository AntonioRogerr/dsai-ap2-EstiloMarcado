-- Fotos das variacoes de servico. Os bytes ficam no armazenamento de arquivos;
-- aqui ficam os metadados ja validados pelo servidor.
CREATE TABLE foto_variacao (
    id BIGSERIAL PRIMARY KEY,
    variacao_id BIGINT NOT NULL,
    arquivo VARCHAR(64) NOT NULL,
    tipo_conteudo VARCHAR(20) NOT NULL,
    tamanho_bytes INTEGER NOT NULL,
    largura INTEGER NOT NULL,
    altura INTEGER NOT NULL,
    texto_alternativo VARCHAR(200) NOT NULL,
    ordem INTEGER NOT NULL DEFAULT 0,
    capa BOOLEAN NOT NULL DEFAULT FALSE,
    criada_em TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT fk_foto_variacao_variacao
        FOREIGN KEY (variacao_id) REFERENCES variacao_servico (id),
    CONSTRAINT uk_foto_variacao_arquivo UNIQUE (arquivo),
    CONSTRAINT ck_foto_variacao_tipo
        CHECK (tipo_conteudo IN ('image/jpeg', 'image/png')),
    CONSTRAINT ck_foto_variacao_tamanho
        CHECK (tamanho_bytes > 0 AND tamanho_bytes <= 2097152),
    CONSTRAINT ck_foto_variacao_dimensoes
        CHECK (largura BETWEEN 200 AND 4000 AND altura BETWEEN 200 AND 4000),
    CONSTRAINT ck_foto_variacao_texto_alternativo
        CHECK (char_length(btrim(texto_alternativo)) BETWEEN 3 AND 200),
    CONSTRAINT ck_foto_variacao_ordem
        CHECK (ordem BETWEEN 0 AND 999)
);

CREATE INDEX ix_foto_variacao_variacao ON foto_variacao (variacao_id, ordem, id);

-- No maximo uma capa por variacao, mesmo com duas trocas de capa simultaneas.
CREATE UNIQUE INDEX uk_foto_variacao_capa ON foto_variacao (variacao_id) WHERE capa;

-- Recomendacoes exibidas junto da variacao.
ALTER TABLE variacao_servico ADD COLUMN indicado_para VARCHAR(300);
ALTER TABLE variacao_servico ADD COLUMN manutencao VARCHAR(300);
