-- Bonus de fidelidade para uma categoria de servico (todos os servicos dela).
-- categoria_id nao tem FK: numa base nova esta migration roda antes da V200,
-- que cria categoria_servico. A publicacao confere que a categoria e de uma
-- filial do estabelecimento.
ALTER TABLE regra_fidelidade_bonus ADD COLUMN categoria_id BIGINT;
ALTER TABLE regra_fidelidade_bonus ADD COLUMN categoria_nome VARCHAR(80);
ALTER TABLE regra_fidelidade_bonus ALTER COLUMN servico_id DROP NOT NULL;
ALTER TABLE regra_fidelidade_bonus ALTER COLUMN servico_nome DROP NOT NULL;

-- Cada bonus tem um alvo so: servico (com variacao opcional) ou categoria.
ALTER TABLE regra_fidelidade_bonus ADD CONSTRAINT ck_regra_fidelidade_bonus_alvo
    CHECK ((servico_id IS NULL) <> (categoria_id IS NULL));
ALTER TABLE regra_fidelidade_bonus ADD CONSTRAINT ck_regra_fidelidade_bonus_variacao_do_servico
    CHECK (variacao_id IS NULL OR servico_id IS NOT NULL);
ALTER TABLE regra_fidelidade_bonus ADD CONSTRAINT ck_regra_fidelidade_bonus_nome_servico
    CHECK ((servico_id IS NULL) = (servico_nome IS NULL));
ALTER TABLE regra_fidelidade_bonus ADD CONSTRAINT ck_regra_fidelidade_bonus_nome_categoria
    CHECK ((categoria_id IS NULL) = (categoria_nome IS NULL));

-- Uma categoria aparece no maximo uma vez por versao.
CREATE UNIQUE INDEX uk_regra_fidelidade_bonus_categoria
    ON regra_fidelidade_bonus (versao_id, categoria_id)
    WHERE categoria_id IS NOT NULL;
