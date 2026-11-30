-- Regras de fidelidade por estabelecimento. Cada versao e a configuracao
-- completa do programa a partir de vigente_desde e vale ate o inicio da
-- proxima versao nao cancelada. O fim nao e gravado: e calculado na leitura.
CREATE TABLE regra_fidelidade_versao (
    id BIGSERIAL PRIMARY KEY,
    estabelecimento_id BIGINT NOT NULL REFERENCES estabelecimento (id),
    numero INTEGER NOT NULL,
    programa_ativo BOOLEAN NOT NULL,
    pontos_por_atendimento INTEGER NOT NULL DEFAULT 0,
    pontos_por_faixa INTEGER NOT NULL DEFAULT 0,
    valor_da_faixa NUMERIC(12, 2),
    limite_por_atendimento INTEGER,
    vigente_desde TIMESTAMPTZ NOT NULL,
    motivo VARCHAR(500),
    criada_por BIGINT NOT NULL REFERENCES usuario (id),
    criada_em TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    cancelada_em TIMESTAMPTZ,
    cancelada_por BIGINT REFERENCES usuario (id),
    CONSTRAINT uk_regra_fidelidade_versao_numero UNIQUE (estabelecimento_id, numero),
    CONSTRAINT ck_regra_fidelidade_numero CHECK (numero > 0),
    CONSTRAINT ck_regra_fidelidade_pontos_atendimento CHECK (pontos_por_atendimento BETWEEN 0 AND 10000),
    CONSTRAINT ck_regra_fidelidade_pontos_faixa CHECK (pontos_por_faixa BETWEEN 0 AND 10000),
    CONSTRAINT ck_regra_fidelidade_valor_faixa CHECK (valor_da_faixa IS NULL
        OR valor_da_faixa BETWEEN 0.01 AND 100000.00),
    -- O valor da faixa existe se e somente se a faixa da pontos.
    CONSTRAINT ck_regra_fidelidade_faixa_completa CHECK ((pontos_por_faixa > 0) = (valor_da_faixa IS NOT NULL)),
    CONSTRAINT ck_regra_fidelidade_limite CHECK (limite_por_atendimento IS NULL
        OR limite_por_atendimento BETWEEN 1 AND 100000),
    -- A pausa nao da pontos de nenhuma forma.
    CONSTRAINT ck_regra_fidelidade_pausa CHECK (programa_ativo OR (pontos_por_atendimento = 0
        AND pontos_por_faixa = 0 AND limite_por_atendimento IS NULL)),
    -- O cancelamento registra quando e quem, ou nenhum dos dois.
    CONSTRAINT ck_regra_fidelidade_cancelamento CHECK ((cancelada_em IS NULL) = (cancelada_por IS NULL))
);

-- Duas versoes validas nunca comecam no mesmo instante. O indice tambem
-- atende a busca da versao vigente (maior inicio ate o instante).
CREATE UNIQUE INDEX uk_regra_fidelidade_versao_inicio
    ON regra_fidelidade_versao (estabelecimento_id, vigente_desde)
    WHERE cancelada_em IS NULL;

-- Bonus de pontos por servico, ou por uma variacao do servico. Os nomes ficam
-- gravados para o historico continuar legivel se o catalogo mudar.
-- variacao_id nao tem FK: numa base nova esta migration roda antes da V201,
-- que cria variacao_servico. A publicacao confere que a variacao e do servico.
CREATE TABLE regra_fidelidade_bonus (
    id BIGSERIAL PRIMARY KEY,
    versao_id BIGINT NOT NULL REFERENCES regra_fidelidade_versao (id) ON DELETE CASCADE,
    servico_id BIGINT NOT NULL REFERENCES servico (id),
    variacao_id BIGINT,
    servico_nome VARCHAR(120) NOT NULL,
    variacao_nome VARCHAR(80),
    pontos INTEGER NOT NULL,
    CONSTRAINT ck_regra_fidelidade_bonus_pontos CHECK (pontos BETWEEN 1 AND 10000),
    CONSTRAINT ck_regra_fidelidade_bonus_nome_variacao CHECK ((variacao_id IS NULL) = (variacao_nome IS NULL))
);

CREATE UNIQUE INDEX uk_regra_fidelidade_bonus_alvo
    ON regra_fidelidade_bonus (versao_id, servico_id, COALESCE(variacao_id, 0));
