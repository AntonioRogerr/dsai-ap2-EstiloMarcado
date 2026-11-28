-- Variacao detalha um servico (ex.: Corte -> Degrade, Social, Infantil) com
-- descricao, preco, duracao e intervalo proprios. O servico continua sendo
-- o que a agenda reserva; nenhuma coluna de servico ou atendimento muda.
CREATE TABLE variacao_servico (
    id BIGSERIAL PRIMARY KEY,
    servico_id BIGINT NOT NULL,
    nome VARCHAR(80) NOT NULL,
    descricao VARCHAR(1000),
    preco NUMERIC(12, 2) NOT NULL,
    duracao_minutos INTEGER NOT NULL,
    intervalo_minutos INTEGER,
    ordem INTEGER NOT NULL DEFAULT 0,
    ativa BOOLEAN NOT NULL DEFAULT TRUE,
    CONSTRAINT fk_variacao_servico_servico
        FOREIGN KEY (servico_id) REFERENCES servico (id),
    CONSTRAINT ck_variacao_servico_nome
        CHECK (char_length(btrim(nome)) BETWEEN 2 AND 80),
    CONSTRAINT ck_variacao_servico_preco_nao_negativo
        CHECK (preco >= 0),
    CONSTRAINT ck_variacao_servico_duracao_positiva
        CHECK (duracao_minutos > 0),
    CONSTRAINT ck_variacao_servico_intervalo_nao_negativo
        CHECK (intervalo_minutos IS NULL OR intervalo_minutos >= 0),
    CONSTRAINT ck_variacao_servico_ordem
        CHECK (ordem BETWEEN 0 AND 999)
);

-- Nome unico dentro do servico, sem diferenciar maiusculas, inclusive entre
-- variacoes inativas. O indice tambem atende a busca por servico.
CREATE UNIQUE INDEX uk_variacao_servico_servico_nome_normalizado
    ON variacao_servico (servico_id, lower(btrim(nome)));
