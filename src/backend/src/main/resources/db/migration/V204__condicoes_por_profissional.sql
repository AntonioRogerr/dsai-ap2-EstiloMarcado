-- Preco, duracao e intervalo proprios de um profissional habilitado num
-- servico. Cada campo nulo volta ao valor do servico. A FK para a habilitacao
-- apaga as condicoes quando o profissional deixa de ser habilitado.
CREATE TABLE condicao_profissional_servico (
    servico_id BIGINT NOT NULL,
    profissional_id BIGINT NOT NULL,
    preco NUMERIC(12, 2),
    duracao_minutos INTEGER,
    intervalo_minutos INTEGER,
    atualizado_em TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (servico_id, profissional_id),
    CONSTRAINT fk_condicao_profissional_habilitacao
        FOREIGN KEY (servico_id, profissional_id)
        REFERENCES servico_profissional (servico_id, profissional_id) ON DELETE CASCADE,
    CONSTRAINT ck_condicao_profissional_preco CHECK (preco IS NULL OR preco >= 0),
    CONSTRAINT ck_condicao_profissional_duracao CHECK (duracao_minutos IS NULL OR duracao_minutos > 0),
    CONSTRAINT ck_condicao_profissional_intervalo CHECK (intervalo_minutos IS NULL OR intervalo_minutos >= 0),
    -- Sem nenhum campo proprio, a linha nao tem razao de existir.
    CONSTRAINT ck_condicao_profissional_algum_valor
        CHECK (preco IS NOT NULL OR duracao_minutos IS NOT NULL OR intervalo_minutos IS NOT NULL)
);
