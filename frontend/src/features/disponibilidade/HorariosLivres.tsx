import { useState } from 'react';
import { Alert, Button, TextField } from '@mui/material';
import { Temporal } from '@js-temporal/polyfill';
import {
  base,
  useRecurso,
  type Pagina,
  type Perfil,
} from '../profissionais/catalogo';
import { errorMessage } from '../../api/http';

type Horario = { inicio: string; fim: string };

function Resultado({ caminho, fuso }: { caminho: string; fuso: string }) {
  const [pagina, mudarPagina] = useState(0);
  const consulta = useRecurso<Pagina<Horario>>(
    caminho + '&page=' + pagina + '&size=12',
  );
  if (consulta.isPending) return <p role="status">Consultando horários…</p>;
  if (consulta.isError)
    return (
      <Alert
        severity="error"
        action={
          <Button onClick={() => consulta.refetch()}>Tentar novamente</Button>
        }
      >
        {errorMessage(consulta.error)}
      </Alert>
    );
  const formato = new Intl.DateTimeFormat('pt-BR', {
    hour: '2-digit',
    minute: '2-digit',
    timeZone: fuso,
    timeZoneName: 'shortOffset',
  });
  const horarios = consulta.data?.content ?? [];
  return (
    <>
      {horarios.length ? (
        <ul>
          {horarios.map((h) => (
            <li key={h.inicio}>
              {formato.format(new Date(h.inicio))} até{' '}
              {formato.format(new Date(h.fim))}
            </li>
          ))}
        </ul>
      ) : (
        <p>Nenhum horário livre nesta data.</p>
      )}
      {pagina > 0 && (
        <Button onClick={() => mudarPagina(pagina - 1)}>
          Horários anteriores
        </Button>
      )}
      {pagina + 1 < (consulta.data?.totalPages ?? 0) && (
        <Button onClick={() => mudarPagina(pagina + 1)}>Mais horários</Button>
      )}
    </>
  );
}

export function HorariosLivres({
  perfil,
  servicoId,
}: {
  perfil: Perfil;
  servicoId: number;
}) {
  const [aberto, abrir] = useState(false);
  const hoje = Temporal.Now.plainDateISO(perfil.fuso).toString();
  const [data, selecionar] = useState(hoje);
  const caminho =
    base +
    '/' +
    perfil.id +
    '/horarios-disponiveis?servicoId=' +
    servicoId +
    '&data=' +
    data;
  return (
    <>
      <Button aria-expanded={aberto} onClick={() => abrir(!aberto)}>
        {aberto ? 'Ocultar horários' : 'Ver horários livres'}
      </Button>
      {aberto && (
        <section>
          <TextField
            label="Data do atendimento"
            type="date"
            value={data}
            onChange={(e) => selecionar(e.target.value)}
            slotProps={{
              htmlInput: { min: hoje },
              inputLabel: { shrink: true },
            }}
          />
          <p>Fuso do profissional: {perfil.fuso}</p>
          {data && (
            <Resultado key={caminho} caminho={caminho} fuso={perfil.fuso} />
          )}
        </section>
      )}
    </>
  );
}
