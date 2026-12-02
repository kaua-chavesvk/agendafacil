ALTER TABLE profissional ADD COLUMN fuso VARCHAR(100) NOT NULL DEFAULT 'America/Sao_Paulo';
ALTER TABLE disponibilidade DROP CONSTRAINT disponibilidade_check;
ALTER TABLE disponibilidade ADD CHECK (hora_inicio < hora_fim OR hora_fim = TIME '00:00');
CREATE TABLE sessao (
    chave UUID PRIMARY KEY,
    usuario_id BIGINT NOT NULL REFERENCES usuario(id) ON DELETE CASCADE,
    expira TIMESTAMPTZ NOT NULL
);
CREATE INDEX idx_sessao_expira ON sessao(expira);
CREATE TABLE tentativa_auth (
    chave VARCHAR(100) PRIMARY KEY,
    janela TIMESTAMPTZ NOT NULL,
    total INTEGER NOT NULL
);
CREATE INDEX idx_tentativa_janela ON tentativa_auth(janela);
