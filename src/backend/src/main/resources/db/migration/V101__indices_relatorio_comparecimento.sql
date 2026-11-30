-- Relatorio de comparecimento: so leitura, nenhuma coluna nova.
-- Faltas recorrentes agrupam as faltas por cliente dentro do periodo.
CREATE INDEX ix_atendimento_faltas_cliente ON atendimento(cliente_id, inicio)
    WHERE status = 'NAO_COMPARECEU';
-- As visoes por periodo filtram a filial pelo profissional e o periodo pelo inicio.
CREATE INDEX ix_atendimento_profissional_inicio ON atendimento(profissional_id, inicio);
