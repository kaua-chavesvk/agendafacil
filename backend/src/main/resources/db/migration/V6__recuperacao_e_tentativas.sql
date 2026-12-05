CREATE TABLE recuperacao_senha (
    usuario_id BIGINT PRIMARY KEY REFERENCES usuario(id) ON DELETE CASCADE,
    token_hash CHAR(64) NOT NULL UNIQUE,
    expira TIMESTAMPTZ NOT NULL
);

CREATE TABLE tentativa_auth_evento (
    tentativa UUID NOT NULL,
    chave UUID NOT NULL,
    instante TIMESTAMPTZ NOT NULL DEFAULT now(),
    PRIMARY KEY (tentativa, chave)
);
CREATE INDEX idx_tentativa_chave_instante ON tentativa_auth_evento(chave, instante);
CREATE INDEX idx_tentativa_instante ON tentativa_auth_evento(instante);
ALTER TABLE sessao ADD COLUMN criada_em TIMESTAMPTZ;
ALTER TABLE sessao ALTER COLUMN criada_em SET DEFAULT now();
CREATE INDEX idx_sessao_usuario ON sessao(usuario_id);
