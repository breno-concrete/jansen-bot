-- FR-008: registra o envio do lembrete para não repetir, nem depois de reiniciar o bot.
ALTER TABLE ensaio ADD COLUMN lembrete_enviado_em TIMESTAMPTZ;
