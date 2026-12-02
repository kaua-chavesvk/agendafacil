import { useState } from 'react';
import { Alert, Button, TextField } from '@mui/material';
import { errorMessage } from '../../api/http';
import { meu, useAlteracao, type Bloqueio } from '../profissionais/catalogo';
import { ListaPaginada } from '../profissionais/ListaPaginada';

function local(iso?: string) {
  if (!iso) return '';
  const data = new Date(iso);
  return new Date(data.getTime() - data.getTimezoneOffset() * 60000)
    .toISOString()
    .slice(0, 16);
}

export function Bloqueios() {
  const path = meu + '/bloqueios';
  const [edicao, editar] = useState<Bloqueio | 'novo' | null>(null);
  const salvar = useAlteracao(() => editar(null));
  const pausa = typeof edicao === 'object' ? edicao : null;
  return (
    <section className="catalog-section">
      <h2>Bloqueios por data</h2>
      <p>
        Fuso do dispositivo: {Intl.DateTimeFormat().resolvedOptions().timeZone}.
      </p>
      <ListaPaginada<Bloqueio>
        path={path}
        vazio="Nenhum bloqueio cadastrado."
        render={(b) => (
          <>
            <strong>{b.motivo}</strong>
            <p>
              {new Date(b.inicio).toLocaleString('pt-BR')} até{' '}
              {new Date(b.fim).toLocaleString('pt-BR')}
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
              <Button
                color="error"
                disabled={salvar.isPending}
                onClick={() => {
                  if (window.confirm('Excluir este bloqueio?'))
                    salvar.mutate({ method: 'delete', url: path + '/' + b.id });
                }}
              >
                Excluir bloqueio
              </Button>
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
            salvar.mutate({
              method: pausa ? 'put' : 'post',
              url: pausa ? path + '/' + pausa.id : path,
              data: {
                motivo: d.get('motivo'),
                inicio: new Date(String(d.get('inicio'))).toISOString(),
                fim: new Date(String(d.get('fim'))).toISOString(),
              },
            });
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
      {salvar.isError && (
        <Alert severity="error">{errorMessage(salvar.error)}</Alert>
      )}
    </section>
  );
}
