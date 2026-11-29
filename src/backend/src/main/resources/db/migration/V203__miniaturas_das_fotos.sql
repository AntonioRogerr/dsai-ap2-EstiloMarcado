-- Miniatura de ate 400 px no lado maior, gravada no envio. Fotos pequenas
-- nao ganham copia: os tres campos ficam nulos e a miniatura e a original.
ALTER TABLE foto_variacao ADD COLUMN arquivo_miniatura VARCHAR(64);
ALTER TABLE foto_variacao ADD COLUMN largura_miniatura INTEGER;
ALTER TABLE foto_variacao ADD COLUMN altura_miniatura INTEGER;

ALTER TABLE foto_variacao ADD CONSTRAINT uk_foto_variacao_arquivo_miniatura UNIQUE (arquivo_miniatura);

ALTER TABLE foto_variacao ADD CONSTRAINT ck_foto_variacao_miniatura CHECK (
    (arquivo_miniatura IS NULL AND largura_miniatura IS NULL AND altura_miniatura IS NULL)
    -- Os IS NOT NULL sao necessarios: um CHECK que da NULL passa, e
    -- "NULL BETWEEN 1 AND 400" da NULL.
    OR (arquivo_miniatura IS NOT NULL AND largura_miniatura IS NOT NULL AND altura_miniatura IS NOT NULL
        AND largura_miniatura BETWEEN 1 AND 400 AND altura_miniatura BETWEEN 1 AND 400
        AND largura_miniatura <= largura AND altura_miniatura <= altura)
);
