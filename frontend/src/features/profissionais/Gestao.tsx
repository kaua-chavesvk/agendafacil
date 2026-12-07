import { ConfirmarAcao } from '../../components/ConfirmarAcao';
import { Alert, Button, CircularProgress, TextField } from '@mui/material';
import { errorMessage } from '../../api/http';
import { meu, useAlteracao, useRecurso, type Perfil } from './catalogo';
import { Apresentacao } from './Apresentacao';
import { Servicos } from '../servicos/Servicos';
import { Disponibilidades } from '../disponibilidade/Disponibilidades';
import { Bloqueios } from '../disponibilidade/Bloqueios';

function FormPerfil({ perfil }: { perfil: Perfil | null }) {
  const salvar = useAlteracao();
  return (
    <section className="catalog-section">
      <h2>{perfil?.ativo ? 'Perfil publicado' : 'Publicar perfil'}</h2>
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
              {perfil?.ativo ? 'Salvar perfil' : 'Publicar perfil'}
            </Button>
            {perfil?.ativo && (
              <ConfirmarAcao
                rotulo="Excluir perfil"
                mensagem="Reservas em aberto impedem a retirada. Com histórico, o perfil sai do catálogo. Sem reservas, o perfil, os serviços, os horários e os bloqueios são excluídos. Sua conta é preservada."
                ocupado={salvar.isPending}
                executar={() => salvar.mutate({ method: 'delete', url: meu })}
              />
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
          <Apresentacao id={perfil.data.id} editar />
          <Servicos />
          <Disponibilidades fuso={perfil.data.fuso} />
          <Bloqueios fuso={perfil.data.fuso} />
        </>
      )}
    </>
  );
}
