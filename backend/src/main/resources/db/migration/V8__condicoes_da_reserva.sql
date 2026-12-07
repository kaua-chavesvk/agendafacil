ALTER TABLE agendamento ADD COLUMN preco_reservado numeric(12,2);
ALTER TABLE agendamento ADD COLUMN fuso_reservado varchar(100);
-- O preço histórico não pode ser inferido a partir do catálogo atual.
UPDATE agendamento a SET fuso_reservado=p.fuso FROM profissional p WHERE p.id=a.profissional_id;
ALTER TABLE agendamento ALTER COLUMN fuso_reservado SET NOT NULL;

CREATE OR REPLACE FUNCTION registrar_nome_servico() RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN
    SELECT s.nome, s.preco, p.fuso
    INTO STRICT NEW.nome_servico, NEW.preco_reservado, NEW.fuso_reservado
    FROM servico s JOIN profissional p ON p.id=s.profissional_id
    WHERE s.id=NEW.servico_id AND p.id=NEW.profissional_id;
    RETURN NEW;
END;
$$;
