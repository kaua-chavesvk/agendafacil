import { ConfirmarAcao } from '../../components/ConfirmarAcao';
import { useState } from 'react';
import { Alert, Button, TextField } from '@mui/material';
import { errorMessage } from '../../api/http';
import {
  meu,
  reais,
  useAlteracao,
  type Servico,
} from '../profissionais/catalogo';
import { ListaPaginada } from '../profissionais/ListaPaginada';

export function Servicos() {
  const [edicao, editar] = useState<Servico | 'novo' | null>(null);
  const salvar = useAlteracao(() => editar(null));
  const servico = typeof edicao === 'object' ? edicao : null;
  const path = meu + '/servicos';
  return (
    <section className="catalog-section">
      <h2>Serviços</h2>
      <ListaPaginada<Servico>
        path={path}
        vazio="Nenhum serviço cadastrado."
        render={(s) => (
          <>
            <strong>{s.nome}</strong>
            <p>
              {s.duracaoMinutos} min · {reais.format(s.preco)}
            </p>
            <div className="catalog-actions">
              <Button
                disabled={salvar.isPending}
                onClick={() => {
                  salvar.reset();
                  editar(s);
                }}
              >
                Editar serviço
              </Button>
              <Button
                disabled={salvar.isPending}
                onClick={() =>
                  salvar.mutate({
                    method: 'patch',
                    url: path + '/' + s.id + '/ativo?ativo=' + !s.ativo,
                  })
                }
              >
                {s.ativo ? 'Desativar serviço' : 'Reativar serviço'}
              </Button>
              <ConfirmarAcao
                rotulo="Excluir serviço"
                mensagem="Serviços com reservas podem ser desativados para preservar o histórico."
                ocupado={salvar.isPending}
                executar={() =>
                  salvar.mutate({ method: 'delete', url: path + '/' + s.id })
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
          Adicionar serviço
        </Button>
      ) : (
        <form
          key={servico?.id ?? 'novo'}
          onSubmit={(e) => {
            e.preventDefault();
            const d = new FormData(e.currentTarget);
            salvar.mutate({
              method: servico ? 'put' : 'post',
              url: servico ? path + '/' + servico.id : path,
              data: {
                nome: d.get('nome'),
                duracaoMinutos: Number(d.get('duracao')),
                preco: Number(d.get('preco')),
              },
            });
          }}
        >
          <fieldset disabled={salvar.isPending} className="catalog-fields">
            <TextField
              label="Nome do serviço"
              name="nome"
              required
              defaultValue={servico?.nome ?? ''}
              slotProps={{ htmlInput: { maxLength: 120 } }}
            />
            <TextField
              label="Duração (minutos)"
              type="number"
              name="duracao"
              defaultValue={servico?.duracaoMinutos ?? 30}
              required
              slotProps={{ htmlInput: { min: 1, max: 1440, step: 1 } }}
            />
            <TextField
              label="Preço (R$)"
              type="number"
              name="preco"
              defaultValue={servico?.preco ?? ''}
              required
              slotProps={{
                htmlInput: { min: 0, max: 9999999999.99, step: 0.01 },
              }}
            />
            <div className="catalog-actions">
              <Button type="submit" variant="contained">
                Salvar serviço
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
