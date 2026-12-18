-- spec-002 (ciclo do ensaio): horário real do ensaio, encerramento, lembretes 24h/2h,
-- motivo do "não" e presença. Ver specs/002-ciclo-ensaio/data-model.md.

-- research D7: instante do ensaio, calculado de data_hora (texto continua para exibição)
ALTER TABLE ensaio ADD COLUMN inicio_em TIMESTAMPTZ;
-- FR-017/FR-018: quando o ensaio virou REALIZADO
ALTER TABLE ensaio ADD COLUMN encerrado_em TIMESTAMPTZ;
-- FR-010/FR-011: lembretes antes do ensaio (lembrete_enviado_em, da V4, é o da votação)
ALTER TABLE ensaio ADD COLUMN lembrete_24h_enviado_em TIMESTAMPTZ;
ALTER TABLE ensaio ADD COLUMN lembrete_2h_enviado_em TIMESTAMPTZ;

-- Ensaios já existentes: preenche inicio_em só quando o texto casa com um dos dois formatos
-- aceitos. Os demais ficam nulos e fora de lembrete, janela de chegada e encerramento automático.
UPDATE ensaio
   SET inicio_em = to_timestamp(data_hora, 'DD/MM/YYYY HH24:MI')::timestamp AT TIME ZONE 'America/Sao_Paulo'
 WHERE data_hora ~ '^\d{2}/\d{2}/\d{4} \d{2}:\d{2}$';
UPDATE ensaio
   SET inicio_em = to_timestamp(data_hora, 'YYYY-MM-DD HH24:MI')::timestamp AT TIME ZONE 'America/Sao_Paulo'
 WHERE data_hora ~ '^\d{4}-\d{2}-\d{2} \d{2}:\d{2}$';

-- FR-007/FR-009, research D9: motivo do "não" e pedido de motivo em aberto
ALTER TABLE voto ADD COLUMN motivo TEXT;
ALTER TABLE voto ADD COLUMN aguardando_motivo BOOLEAN NOT NULL DEFAULT FALSE;

-- FR-012, research D10: chegada de quem votou SIM (falta é calculada, não gravada)
CREATE TABLE presenca (
    ensaio_id     VARCHAR(64) NOT NULL REFERENCES ensaio (id) ON DELETE CASCADE,
    integrante_id VARCHAR(32) NOT NULL,
    chegou_em     TIMESTAMPTZ NOT NULL,
    PRIMARY KEY (ensaio_id, integrante_id)
);
