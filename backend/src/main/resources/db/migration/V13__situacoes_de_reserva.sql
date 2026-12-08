-- Reservas pendentes legadas já ocupavam a vaga. Preserva a reserva e invalida versões antigas.
UPDATE agendamento SET status = 'CONFIRMADO', versao = versao + 1
WHERE status = 'PENDENTE';

ALTER TABLE agendamento DROP CONSTRAINT agendamento_status_check;
ALTER TABLE agendamento ADD CONSTRAINT agendamento_status_check
    CHECK (status IN ('CONFIRMADO', 'CANCELADO', 'CONCLUIDO'));
