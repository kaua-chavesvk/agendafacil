import { useState } from 'react';
import {
  Alert,
  Button,
  Dialog,
  DialogTitle,
  DialogContent,
  DialogActions,
  TextField,
} from '@mui/material';
import { Temporal } from '@js-temporal/polyfill';
import { useQueryClient } from '@tanstack/react-query';
import {
  useAlteracao,
  useRecurso,
  type Pagina,
} from '../profissionais/catalogo';
import { errorMessage } from '../../api/http';
import type { Reserva } from './Reservas';

type Horario = { inicio: string; fim: string };

export function Reagendar({ reserva }: { reserva: Reserva }) {
  const [aberto, abrir] = useState(false);
  const [sucesso, avisar] = useState(false);
  return (
    <>
      <Button
        variant="outlined"
        onClick={() => {
          avisar(false);
          abrir(true);
        }}
      >
        Reagendar
      </Button>
      {sucesso && <Alert severity="success">Horário alterado.</Alert>}
      {aberto && (
        <Escolha
          reserva={reserva}
          fechar={() => abrir(false)}
          salvo={() => {
            abrir(false);
            avisar(true);
          }}
        />
      )}
    </>
  );
}

function Escolha({
  reserva: r,
  fechar,
  salvo,
}: {
  reserva: Reserva;
  fechar: () => void;
  salvo: () => void;
}) {
  const fuso = r.fusoAgenda;
  const hoje = Temporal.Now.plainDateISO(fuso).toString();
  const [data, definir] = useState(
    Temporal.Instant.from(r.inicio)
      .toZonedDateTimeISO(fuso)
      .toPlainDate()
      .toString(),
  );
  const [pagina, mudar] = useState(0);
  const [inicio, selecionar] = useState('');
  const cache = useQueryClient();
  const salvar = useAlteracao(salvo);
  const consulta = useRecurso<Pagina<Horario>>(
    '/profissionais/' +
      r.profissionalId +
      '/horarios-disponiveis?servicoId=' +
      r.servicoId +
      '&data=' +
      (data || hoje) +
      '&page=' +
      pagina +
      '&size=12',
  );
  const hora = new Intl.DateTimeFormat('pt-BR', {
    hour: '2-digit',
    minute: '2-digit',
    timeZone: fuso,
    timeZoneName: 'shortOffset',
  });
  const dia = new Intl.DateTimeFormat('pt-BR', {
    dateStyle: 'short',
    timeStyle: 'short',
    timeZone: fuso,
  });
  const opcoes = consulta.data?.content ?? [];
  function alterarPagina(valor: number) {
    mudar(valor);
    selecionar('');
    salvar.reset();
  }
  return (
    <Dialog
      fullWidth
      maxWidth="sm"
      open
      onClose={salvar.isPending ? undefined : fechar}
    >
      <DialogTitle>Reagendar {r.servico}</DialogTitle>
      <DialogContent>
        <p>
          {r.profissional} · {fuso}
        </p>
        <p>Horário atual: {dia.format(new Date(r.inicio))}</p>
        <TextField
          type="date"
          label="Nova data"
          disabled={salvar.isPending}
          value={data}
          slotProps={{ htmlInput: { min: hoje }, inputLabel: { shrink: true } }}
          onChange={(e) => {
            definir(e.target.value);
            alterarPagina(0);
          }}
        />
        {data &&
          (consulta.isPending ? (
            <p>Consultando horários…</p>
          ) : consulta.isError ? (
            <Alert severity="error">{errorMessage(consulta.error)}</Alert>
          ) : (
            <>
              <div className="catalog-actions">
                {opcoes.map((h) => (
                  <Button
                    key={h.inicio}
                    variant={inicio === h.inicio ? 'contained' : 'outlined'}
                    aria-pressed={inicio === h.inicio}
                    disabled={salvar.isPending}
                    onClick={() => selecionar(h.inicio)}
                  >
                    {hora.format(new Date(h.inicio))}
                  </Button>
                ))}
              </div>
              {!opcoes.length && (
                <p>Sem outros horários livres. Escolha outra data.</p>
              )}
              {pagina > 0 && (
                <Button
                  disabled={salvar.isPending}
                  onClick={() => alterarPagina(pagina - 1)}
                >
                  Anterior
                </Button>
              )}
              {pagina + 1 < (consulta.data?.totalPages ?? 0) && (
                <Button
                  disabled={salvar.isPending}
                  onClick={() => alterarPagina(pagina + 1)}
                >
                  Próxima
                </Button>
              )}
            </>
          ))}
        {inicio && <p>Novo horário: {dia.format(new Date(inicio))}</p>}
        {salvar.isError && (
          <Alert severity="error">{errorMessage(salvar.error)}</Alert>
        )}
      </DialogContent>
      <DialogActions>
        <Button disabled={salvar.isPending} onClick={fechar}>
          Voltar
        </Button>
        <Button
          variant="contained"
          disabled={
            !inicio ||
            salvar.isPending ||
            !opcoes.some((h) => h.inicio === inicio)
          }
          onClick={() =>
            salvar.mutate(
              {
                method: 'patch',
                url: '/agendamentos/' + r.id + '/reagendar',
                data: { inicio, versao: r.versao },
              },
              {
                onError: () => {
                  selecionar('');
                  void cache.invalidateQueries({ queryKey: ['catalogo'] });
                },
              },
            )
          }
        >
          Confirmar troca
        </Button>
      </DialogActions>
    </Dialog>
  );
}
