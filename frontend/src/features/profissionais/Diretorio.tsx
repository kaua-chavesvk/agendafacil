import { Apresentacao } from './Apresentacao';
import { useState } from 'react';
import { HorariosLivres } from '../disponibilidade/HorariosLivres';
import { Button, TextField } from '@mui/material';
import { base, reais, type Perfil, type Servico } from './catalogo';
import { ListaPaginada } from './ListaPaginada';

function Ficha({ perfil }: { perfil: Perfil }) {
  const [aberta, setAberta] = useState(false);
  return (
    <>
      <h2>{perfil.nome}</h2>
      <Apresentacao id={perfil.id} />
      <strong>{perfil.especialidade}</strong>
      {perfil.bio && <p className="bio">{perfil.bio}</p>}
      <Button aria-expanded={aberta} onClick={() => setAberta(!aberta)}>
        {aberta ? 'Ocultar serviços' : 'Ver serviços'}
      </Button>
      {aberta && (
        <ListaPaginada<Servico>
          path={base + '/' + perfil.id + '/servicos'}
          vazio="Nenhum serviço cadastrado."
          render={(s) => (
            <>
              <strong>{s.nome}</strong>
              <p>
                {s.duracaoMinutos} min · {reais.format(s.preco)}
              </p>
              <HorariosLivres perfil={perfil} servicoId={s.id} />
            </>
          )}
        />
      )}
    </>
  );
}

export function Diretorio() {
  const [texto, escrever] = useState('');
  const [busca, pesquisar] = useState('');
  return (
    <>
      <h1>Profissionais</h1>
      <form
        className="catalog-actions"
        onSubmit={(e) => {
          e.preventDefault();
          pesquisar(texto.trim());
        }}
      >
        <TextField
          size="small"
          label="Nome ou especialidade"
          value={texto}
          onChange={(e) => escrever(e.target.value)}
        />
        <Button type="submit" variant="contained">
          Buscar
        </Button>
        {busca && (
          <Button
            onClick={() => {
              escrever('');
              pesquisar('');
            }}
          >
            Limpar busca
          </Button>
        )}
      </form>
      <ListaPaginada<Perfil>
        key={busca}
        path={busca ? base + '?busca=' + encodeURIComponent(busca) : base}
        vazio={
          busca
            ? 'Nenhum profissional encontrado.'
            : 'Nenhum perfil profissional publicado.'
        }
        render={(p) => <Ficha perfil={p} />}
      />
    </>
  );
}
