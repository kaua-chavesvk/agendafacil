ALTER TABLE agendamento ADD COLUMN nome_servico VARCHAR(120);

UPDATE agendamento a SET nome_servico = s.nome FROM servico s WHERE s.id = a.servico_id;

CREATE FUNCTION registrar_nome_servico() RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN
    SELECT nome INTO STRICT NEW.nome_servico FROM servico WHERE id = NEW.servico_id;
    RETURN NEW;
END;
$$;

CREATE TRIGGER agendamento_nome_servico BEFORE INSERT ON agendamento
FOR EACH ROW EXECUTE FUNCTION registrar_nome_servico();

ALTER TABLE agendamento ALTER COLUMN nome_servico SET NOT NULL;
