import { ConfirmarAcao } from '../../components/ConfirmarAcao';
import { Temporal } from '@js-temporal/polyfill';
import { useState } from 'react';
import { Alert, Button, TextField } from '@mui/material';
import { errorMessage } from '../../api/http';
import { meu, useAlteracao, type Bloqueio } from '../profissionais/catalogo';
import { ListaPaginada } from '../profissionais/ListaPaginada';

export function Bloqueios({ fuso }: { fuso: string }) {
  const [erroHora, setErroHora] = useState('');
  function local(iso?: string) {
    return iso
      ? Temporal.Instant.from(iso)
          .toZonedDateTimeISO(fuso)
          .toPlainDateTime()
          .toString({ smallestUnit: 'minute' })
      : '';
  }
  function instante(hora: string, original?: string) {
    if (original && hora === local(original)) return original;
    return Temporal.PlainDateTime.from(hora)
      .toZonedDateTime(fuso, { disambiguation: 'reject' })
      .toInstant()
      .toString();
  }
  const path = meu + '/bloqueios';
  const [edicao, editar] = useState<Bloqueio | 'novo' | null>(null);
  const salvar = useAlteracao(() => editar(null));
  const pausa = typeof edicao === 'object' ? edicao : null;
  return (
    <section className="catalog-section">
      <h2>Bloqueios por data</h2>
      <p>Fuso do profissional: {fuso}.</p>
      <ListaPaginada<Bloqueio>
        path={path}
        vazio="Nenhum bloqueio cadastrado."
        render={(b) => (
          <>
            <strong>{b.motivo}</strong>
            <p>
              {new Date(b.inicio).toLocaleString('pt-BR', { timeZone: fuso })}{' '}
              até {new Date(b.fim).toLocaleString('pt-BR', { timeZone: fuso })}
            </p>
            <div className="catalog-actions">
              <Button
                disabled={salvar.isPending}
                onClick={() => {
                  salvar.reset();
                  editar(b);
                }}
              >
                Editar bloqueio
              </Button>
              <ConfirmarAcao
                rotulo="Excluir bloqueio"
                mensagem="O período voltará a seguir a disponibilidade semanal."
                ocupado={salvar.isPending}
                executar={() =>
                  salvar.mutate({ method: 'delete', url: path + '/' + b.id })
                }
              />
            </div>
          </>
        )}
      />
      {edicao === null ? (
        <Button
          variant="outlined"
          onClick={() => {
            salvar.reset();
            editar('novo');
          }}
        >
          Adicionar bloqueio
        </Button>
      ) : (
        <form
          key={pausa?.id ?? 'novo'}
          onSubmit={(e) => {
            e.preventDefault();
            const d = new FormData(e.currentTarget);
            try {
              setErroHora('');
              salvar.mutate({
                method: pausa ? 'put' : 'post',
                url: pausa ? path + '/' + pausa.id : path,
                data: {
                  motivo: d.get('motivo'),
                  inicio: instante(String(d.get('inicio')), pausa?.inicio),
                  fim: instante(String(d.get('fim')), pausa?.fim),
                },
              });
            } catch {
              setErroHora(
                'Horário ambíguo ou inexistente neste fuso. Escolha outro horário.',
              );
            }
          }}
        >
          <fieldset disabled={salvar.isPending} className="catalog-fields">
            <TextField
              label="Motivo"
              name="motivo"
              required
              defaultValue={pausa?.motivo ?? ''}
              slotProps={{ htmlInput: { maxLength: 200 } }}
            />
            <TextField
              label="Início do bloqueio"
              name="inicio"
              type="datetime-local"
              required
              defaultValue={local(pausa?.inicio)}
              slotProps={{ inputLabel: { shrink: true } }}
            />
            <TextField
              label="Fim do bloqueio"
              name="fim"
              type="datetime-local"
              required
              defaultValue={local(pausa?.fim)}
              slotProps={{ inputLabel: { shrink: true } }}
            />
            <div className="catalog-actions">
              <Button type="submit" variant="contained">
                Salvar bloqueio
              </Button>
              <Button onClick={() => editar(null)}>Cancelar edição</Button>
            </div>
          </fieldset>
        </form>
      )}
      {edicao !== null && erroHora && (
        <Alert severity="error">{erroHora}</Alert>
      )}
      {salvar.isError && (
        <Alert severity="error">{errorMessage(salvar.error)}</Alert>
      )}
    </section>
  );
}
