ALTER TABLE profissional ADD COLUMN ativo boolean NOT NULL DEFAULT true;
ALTER TABLE servico ADD COLUMN ativo boolean NOT NULL DEFAULT true;
ALTER TABLE usuario ADD COLUMN email_verificado boolean NOT NULL DEFAULT false;
CREATE TABLE verificacao_email (
    usuario_id bigint PRIMARY KEY REFERENCES usuario(id) ON DELETE CASCADE,
    codigo_hash varchar(64) NOT NULL,
    criado_em timestamptz NOT NULL DEFAULT now(),
    expira_em timestamptz NOT NULL
);
CREATE INDEX idx_reserva_servico ON agendamento(servico_id);
