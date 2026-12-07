ALTER TABLE profissional ADD COLUMN foto bytea;
ALTER TABLE agendamento ADD COLUMN nota smallint CHECK (nota IS NULL OR (nota BETWEEN 1 AND 5 AND status='CONCLUIDO'));
