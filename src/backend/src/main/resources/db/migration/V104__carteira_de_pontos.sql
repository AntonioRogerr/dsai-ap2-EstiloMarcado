-- Carteira de pontos de fidelidade de cada cliente em cada estabelecimento.
-- O saldo e a soma dos lancamentos e fica gravado aqui para a trava da linha
-- serializar as movimentacoes da mesma carteira.
CREATE TABLE carteira_pontos (
    id BIGSERIAL PRIMARY KEY,
    cliente_id BIGINT NOT NULL REFERENCES cliente (id),
    estabelecimento_id BIGINT NOT NULL REFERENCES estabelecimento (id),
    saldo BIGINT NOT NULL DEFAULT 0,
    criada_em TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    atualizada_em TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT uk_carteira_pontos_cliente UNIQUE (cliente_id, estabelecimento_id)
);

CREATE INDEX ix_carteira_pontos_estabelecimento ON carteira_pontos (estabelecimento_id);

-- Lancamentos imutaveis. pontos tem sinal: credito positivo, os outros
-- negativos. saldo_apos e o saldo da carteira logo depois do lancamento.
CREATE TABLE lancamento_pontos (
    id BIGSERIAL PRIMARY KEY,
    carteira_id BIGINT NOT NULL REFERENCES carteira_pontos (id),
    tipo VARCHAR(20) NOT NULL,
    origem VARCHAR(20) NOT NULL,
    pontos BIGINT NOT NULL,
    saldo_apos BIGINT NOT NULL,
    ocorrido_em TIMESTAMPTZ NOT NULL,
    atendimento_id BIGINT REFERENCES atendimento (id),
    evento_id BIGINT,
    versao_regra_id BIGINT REFERENCES regra_fidelidade_versao (id),
    estorna_id BIGINT REFERENCES lancamento_pontos (id),
    lote_id BIGINT,
    autor_id BIGINT REFERENCES usuario (id),
    motivo VARCHAR(500),
    CONSTRAINT ck_lancamento_pontos_tipo CHECK (tipo IN ('CREDITO', 'DEBITO', 'ESTORNO', 'EXPIRACAO')),
    CONSTRAINT ck_lancamento_pontos_origem CHECK (origem IN ('ATENDIMENTO', 'AJUSTE', 'VALIDADE')),
    -- Credito soma, o resto subtrai, e nada e lancado com zero.
    CONSTRAINT ck_lancamento_pontos_sinal CHECK ((tipo = 'CREDITO' AND pontos > 0)
        OR (tipo <> 'CREDITO' AND pontos < 0)),
    -- Credito e estorno de atendimento apontam o atendimento; o estorno, o credito.
    CONSTRAINT ck_lancamento_pontos_atendimento CHECK ((origem = 'ATENDIMENTO') = (atendimento_id IS NOT NULL)),
    CONSTRAINT ck_lancamento_pontos_estorno CHECK ((tipo = 'ESTORNO') = (estorna_id IS NOT NULL)),
    CONSTRAINT ck_lancamento_pontos_expiracao CHECK ((tipo = 'EXPIRACAO') = (lote_id IS NOT NULL)),
    CONSTRAINT ck_lancamento_pontos_origem_do_tipo CHECK (
        (tipo = 'EXPIRACAO' AND origem = 'VALIDADE')
        OR (tipo = 'ESTORNO' AND origem = 'ATENDIMENTO')
        OR (tipo IN ('CREDITO', 'DEBITO') AND origem IN ('ATENDIMENTO', 'AJUSTE'))),
    CONSTRAINT ck_lancamento_pontos_ajuste_com_motivo CHECK (origem <> 'AJUSTE'
        OR (motivo IS NOT NULL AND autor_id IS NOT NULL))
);

-- Extrato da carteira, do mais novo para o mais antigo.
CREATE INDEX ix_lancamento_pontos_extrato ON lancamento_pontos (carteira_id, id DESC);
CREATE INDEX ix_lancamento_pontos_atendimento ON lancamento_pontos (atendimento_id)
    WHERE atendimento_id IS NOT NULL;
-- Um credito e estornado no maximo uma vez; um lote expira no maximo uma vez.
CREATE UNIQUE INDEX uk_lancamento_pontos_estorno ON lancamento_pontos (estorna_id)
    WHERE estorna_id IS NOT NULL;
CREATE UNIQUE INDEX uk_lancamento_pontos_expiracao ON lancamento_pontos (lote_id)
    WHERE lote_id IS NOT NULL;

-- O que resta de cada credito e quando vence. A soma de restante dos lotes
-- da carteira e o saldo, quando positivo.
CREATE TABLE lote_pontos (
    id BIGSERIAL PRIMARY KEY,
    carteira_id BIGINT NOT NULL REFERENCES carteira_pontos (id),
    credito_id BIGINT NOT NULL REFERENCES lancamento_pontos (id),
    pontos BIGINT NOT NULL,
    restante BIGINT NOT NULL,
    vence_em TIMESTAMPTZ,
    CONSTRAINT uk_lote_pontos_credito UNIQUE (credito_id),
    CONSTRAINT ck_lote_pontos_restante CHECK (pontos > 0 AND restante BETWEEN 0 AND pontos)
);

ALTER TABLE lancamento_pontos ADD CONSTRAINT fk_lancamento_pontos_lote
    FOREIGN KEY (lote_id) REFERENCES lote_pontos (id);

-- Lotes com pontos, na ordem de consumo e de expiracao.
CREATE INDEX ix_lote_pontos_com_saldo ON lote_pontos (carteira_id, vence_em, id) WHERE restante > 0;
CREATE INDEX ix_lote_pontos_vencimento ON lote_pontos (vence_em) WHERE restante > 0 AND vence_em IS NOT NULL;

-- Validade dos pontos por estabelecimento. dias nulo: os pontos nao vencem.
CREATE TABLE validade_pontos (
    estabelecimento_id BIGINT PRIMARY KEY REFERENCES estabelecimento (id),
    dias INTEGER,
    atualizada_por BIGINT NOT NULL REFERENCES usuario (id),
    atualizada_em TIMESTAMPTZ NOT NULL,
    CONSTRAINT ck_validade_pontos_dias CHECK (dias IS NULL OR dias BETWEEN 1 AND 1825)
);
