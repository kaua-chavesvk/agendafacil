import { useState } from 'react';
import { HorariosLivres } from '../disponibilidade/HorariosLivres';
import { Button } from '@mui/material';
import { base, reais, type Perfil, type Servico } from './catalogo';
import { ListaPaginada } from './ListaPaginada';

function Ficha({ perfil }: { perfil: Perfil }) {
  const [aberta, setAberta] = useState(false);
  return (
    <>
      <h2>{perfil.nome}</h2>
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
  return (
    <>
      <h1>Profissionais</h1>
      <ListaPaginada<Perfil>
        path={base}
        vazio="Nenhum perfil profissional publicado."
        render={(p) => <Ficha perfil={p} />}
      />
    </>
  );
}
