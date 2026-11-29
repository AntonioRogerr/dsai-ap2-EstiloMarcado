-- Comparecimento: depois do inicio, a equipe registra se o cliente compareceu
-- (REALIZADO) ou faltou (NAO_COMPARECEU). Atendimento passado sem registro
-- continua AGENDADO/CONFIRMADO e e tratado como pendente de registro.
ALTER TABLE atendimento DROP CONSTRAINT ck_atendimento_status;
ALTER TABLE atendimento ADD CONSTRAINT ck_atendimento_status
    CHECK (status IN ('AGENDADO', 'CONFIRMADO', 'CANCELADO', 'REALIZADO', 'NAO_COMPARECEU'));

ALTER TABLE atendimento ADD COLUMN registrado_em TIMESTAMPTZ;
ALTER TABLE atendimento ADD COLUMN registrado_por BIGINT REFERENCES usuario(id);
ALTER TABLE atendimento ADD COLUMN observacao VARCHAR(500);

-- O registro existe se e somente se o atendimento tem um resultado final.
ALTER TABLE atendimento ADD CONSTRAINT ck_atendimento_registro CHECK (
    (status IN ('REALIZADO', 'NAO_COMPARECEU')) = (registrado_em IS NOT NULL AND registrado_por IS NOT NULL)
);

CREATE INDEX ix_atendimento_registrado_por ON atendimento(registrado_por) WHERE registrado_por IS NOT NULL;
CREATE INDEX ix_atendimento_pendente_registro ON atendimento(inicio)
    WHERE status IN ('AGENDADO', 'CONFIRMADO');

-- Motivo das correcoes de registro (e de futuros eventos que precisem dele).
ALTER TABLE agendamento_evento ADD COLUMN motivo VARCHAR(500);

-- Atendimento com resultado continua ocupando a agenda: so o cancelamento
-- libera o horario. Assim uma correcao nunca colide com outra reserva.
CREATE OR REPLACE FUNCTION sincronizar_ocupacao_atendimento() RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN
    IF TG_OP = 'DELETE' THEN
        DELETE FROM agenda_ocupacao WHERE origem_tipo='ATENDIMENTO' AND origem_id=OLD.id;
        RETURN OLD;
    END IF;
    INSERT INTO agenda_ocupacao(origem_tipo, origem_id, profissional_id, inicio,
                                duracao_minutos, intervalo_minutos, ativa)
    VALUES ('ATENDIMENTO', NEW.id, NEW.profissional_id, NEW.inicio,
            NEW.duracao_minutos, NEW.intervalo_minutos,
            NEW.status <> 'CANCELADO')
    ON CONFLICT (origem_tipo, origem_id) DO UPDATE SET
        profissional_id=EXCLUDED.profissional_id, inicio=EXCLUDED.inicio,
        duracao_minutos=EXCLUDED.duracao_minutos, intervalo_minutos=EXCLUDED.intervalo_minutos,
        ativa=EXCLUDED.ativa;
    RETURN NEW;
END $$;

