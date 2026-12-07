CREATE TABLE movimento (
    id bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    reserva_id bigint NOT NULL REFERENCES agendamento(id),
    tipo text NOT NULL,
    momento timestamptz NOT NULL DEFAULT now(),
    inicio timestamptz NOT NULL,
    fuso text NOT NULL,
    valor numeric(12,2)
);
CREATE INDEX movimento_reserva ON movimento(reserva_id,id DESC);

INSERT INTO movimento(reserva_id,tipo,momento,inicio,fuso,valor)
SELECT id,'Recebimento registrado',recebido_em,inicio,fuso_reservado,preco_reservado
FROM agendamento WHERE recebido_em IS NOT NULL;

CREATE FUNCTION registrar_movimento() RETURNS trigger LANGUAGE plpgsql AS $$
DECLARE evento text;
BEGIN
    IF TG_OP='INSERT' THEN evento := 'Reserva criada';
    ELSIF OLD.recebido_em IS DISTINCT FROM NEW.recebido_em THEN
        evento := CASE WHEN NEW.recebido_em IS NULL THEN 'Recebimento desfeito' ELSE 'Recebimento registrado' END;
    ELSIF NEW.status IS DISTINCT FROM OLD.status THEN
        evento := CASE NEW.status WHEN 'CANCELADO' THEN 'Reserva cancelada' WHEN 'CONCLUIDO' THEN 'Atendimento concluído' ELSE 'Situação atualizada' END;
    ELSIF NEW.inicio IS DISTINCT FROM OLD.inicio THEN evento := 'Horário alterado';
    ELSE RETURN NEW;
    END IF;
    INSERT INTO movimento(reserva_id,tipo,inicio,fuso,valor)
    VALUES(NEW.id,evento,NEW.inicio,NEW.fuso_reservado,NEW.preco_reservado);
    RETURN NEW;
END;
$$;
CREATE TRIGGER movimento_reserva_registrar AFTER INSERT OR UPDATE OF inicio,status,recebido_em
ON agendamento FOR EACH ROW EXECUTE FUNCTION registrar_movimento();
