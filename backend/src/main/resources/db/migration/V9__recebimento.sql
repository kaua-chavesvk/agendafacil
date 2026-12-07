ALTER TABLE agendamento ADD COLUMN recebido_em timestamptz,
    ADD CONSTRAINT recebimento_valido CHECK (recebido_em IS NULL OR (status='CONCLUIDO' AND preco_reservado IS NOT NULL));
