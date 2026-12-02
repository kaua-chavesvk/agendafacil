import { useState } from 'react';
import { Alert, Button, MenuItem, TextField } from '@mui/material';
import { errorMessage } from '../../api/http';
import {
  meu,
  useAlteracao,
  useRecurso,
  type Semana,
  type Faixa,
} from '../profissionais/catalogo';

const path = meu + '/disponibilidades';
const dias = [
  'Segunda-feira',
  'Terça-feira',
  'Quarta-feira',
  'Quinta-feira',
  'Sexta-feira',
  'Sábado',
  'Domingo',
];

function Editor({ semana }: { semana: Semana }) {
  const [rascunho, alterar] = useState<Faixa[] | null>(null);
  const faixas = rascunho ?? semana.faixas;
  const salvar = useAlteracao(() => alterar(null));
  function mudar(i: number, campos: Partial<Faixa>) {
    alterar(
      faixas.map((f, indice) => (indice === i ? { ...f, ...campos } : f)),
    );
    salvar.reset();
  }
  return (
    <form
      onSubmit={(e) => {
        e.preventDefault();
        salvar.mutate({ method: 'put', url: path, data: { faixas } });
      }}
    >
      <fieldset className="catalog-fields" disabled={salvar.isPending}>
        {!faixas.length && <p>Nenhum período semanal definido.</p>}
        {faixas.map((f, i) => (
          <div className="week-row" key={i}>
            <TextField
              select
              label="Dia"
              value={f.diaSemana}
              onChange={(e) => mudar(i, { diaSemana: Number(e.target.value) })}
            >
              {dias.map((dia, j) => (
                <MenuItem key={dia} value={j + 1}>
                  {dia}
                </MenuItem>
              ))}
            </TextField>
            <TextField
              required
              type="time"
              label="Início"
              value={f.horaInicio.slice(0, 5)}
              onChange={(e) => mudar(i, { horaInicio: e.target.value })}
              slotProps={{ inputLabel: { shrink: true } }}
            />
            <TextField
              required
              type="time"
              label="Fim"
              value={f.horaFim.slice(0, 5)}
              onChange={(e) => mudar(i, { horaFim: e.target.value })}
              slotProps={{ inputLabel: { shrink: true } }}
            />
            <Button
              onClick={() => {
                salvar.reset();
                alterar(faixas.filter((_, indice) => indice !== i));
              }}
            >
              Remover período
            </Button>
          </div>
        ))}
        <div className="catalog-actions">
          <Button
            variant="outlined"
            disabled={faixas.length >= 100}
            onClick={() => {
              salvar.reset();
              alterar([
                ...faixas,
                { diaSemana: 1, horaInicio: '09:00', horaFim: '17:00' },
              ]);
            }}
          >
            Adicionar período
          </Button>
          <Button
            disabled={rascunho === null}
            type="submit"
            variant="contained"
          >
            Salvar semana
          </Button>
          {rascunho !== null && (
            <Button
              onClick={() => {
                alterar(null);
                salvar.reset();
              }}
            >
              Descartar alterações
            </Button>
          )}
        </div>
      </fieldset>
      {salvar.isError && (
        <Alert severity="error">{errorMessage(salvar.error)}</Alert>
      )}
      {salvar.isSuccess && <Alert severity="success">Semana salva.</Alert>}
    </form>
  );
}

export function Disponibilidades({ fuso }: { fuso: string }) {
  const semana = useRecurso<Semana>(path);
  return (
    <section className="catalog-section">
      <h2>Disponibilidade semanal</h2>
      <p>
        Fuso do profissional: {fuso}. Use 00:00 no fim para encerrar à
        meia-noite.
      </p>
      {semana.isPending && <p>Carregando horários…</p>}
      {semana.isError && (
        <Alert
          severity="error"
          action={
            <Button onClick={() => semana.refetch()}>Tentar novamente</Button>
          }
        >
          {errorMessage(semana.error)}
        </Alert>
      )}
      {semana.data && <Editor semana={semana.data} />}
    </section>
  );
}
