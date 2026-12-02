import { Alert, Button, CircularProgress, TextField } from '@mui/material';
import { errorMessage } from '../../api/http';
import { meu, useAlteracao, useRecurso, type Perfil } from './catalogo';
import { Servicos } from '../servicos/Servicos';
import { Disponibilidades } from '../disponibilidade/Disponibilidades';
import { Bloqueios } from '../disponibilidade/Bloqueios';

function FormPerfil({ perfil }: { perfil: Perfil | null }) {
  const salvar = useAlteracao();
  return (
    <section className="catalog-section">
      <h2>{perfil ? 'Perfil publicado' : 'Publicar perfil'}</h2>
      <form
        onSubmit={(e) => {
          e.preventDefault();
          const dados = new FormData(e.currentTarget);
          salvar.mutate({
            method: 'put',
            url: meu,
            data: {
              especialidade: dados.get('especialidade'),
              bio: dados.get('bio'),
              fuso: dados.get('fuso'),
            },
          });
        }}
      >
        <fieldset disabled={salvar.isPending} className="catalog-fields">
          <TextField
            label="Especialidade"
            name="especialidade"
            defaultValue={perfil?.especialidade ?? ''}
            required
            slotProps={{ htmlInput: { maxLength: 120 } }}
          />
          <TextField
            label="Fuso horário IANA"
            name="fuso"
            required
            defaultValue={perfil?.fuso ?? 'America/Sao_Paulo'}
          />
          <TextField
            label="Apresentação"
            name="bio"
            multiline
            minRows={2}
            defaultValue={perfil?.bio ?? ''}
            slotProps={{ htmlInput: { maxLength: 1500 } }}
          />
          <div className="catalog-actions">
            <Button type="submit" variant="contained">
              {perfil ? 'Salvar perfil' : 'Publicar perfil'}
            </Button>
            {perfil && (
              <Button
                color="error"
                onClick={() => {
                  if (
                    window.confirm(
                      'Excluir o perfil publicado e todos os seus serviços, horários e bloqueios? Sua conta continuará ativa.',
                    )
                  )
                    salvar.mutate({ method: 'delete', url: meu });
                }}
              >
                Excluir perfil
              </Button>
            )}
          </div>
        </fieldset>
      </form>
      {salvar.isError && (
        <Alert severity="error">{errorMessage(salvar.error)}</Alert>
      )}
      {salvar.isSuccess && <Alert severity="success">Perfil atualizado.</Alert>}
    </section>
  );
}

export function Gestao() {
  const perfil = useRecurso<Perfil>(meu);
  if (perfil.isPending)
    return <CircularProgress aria-label="Carregando perfil" />;
  if (perfil.isError)
    return (
      <Alert
        severity="error"
        action={
          <Button onClick={() => perfil.refetch()}>Tentar novamente</Button>
        }
      >
        {errorMessage(perfil.error)}
      </Alert>
    );
  return (
    <>
      <h1>Área profissional</h1>
      <FormPerfil
        key={perfil.data?.id ?? 'novo'}
        perfil={perfil.data ?? null}
      />
      {perfil.data && (
        <>
          <Servicos profissionalId={perfil.data.id} />
          <Disponibilidades fuso={perfil.data.fuso} />
          <Bloqueios fuso={perfil.data.fuso} />
        </>
      )}
    </>
  );
}
