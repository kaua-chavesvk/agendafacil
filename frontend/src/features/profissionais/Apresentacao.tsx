import { useState } from 'react';
import { Alert, Avatar, Button, Rating } from '@mui/material';
import { useAlteracao, useRecurso, meu, base } from './catalogo';
import { errorMessage } from '../../api/http';

async function miniatura(arquivo: File) {
  if (
    !['image/jpeg', 'image/png', 'image/webp'].includes(arquivo.type) ||
    arquivo.size > 8 * 1024 * 1024
  )
    throw new Error();
  const imagem = await createImageBitmap(arquivo);
  try {
    const lado = Math.min(imagem.width, imagem.height);
    const canvas = document.createElement('canvas');
    canvas.width = canvas.height = 320;
    const ctx = canvas.getContext('2d');
    if (!ctx) throw new Error();
    ctx.fillStyle = '#fff';
    ctx.fillRect(0, 0, 320, 320);
    ctx.drawImage(
      imagem,
      (imagem.width - lado) / 2,
      (imagem.height - lado) / 2,
      lado,
      lado,
      0,
      0,
      320,
      320,
    );
    return canvas.toDataURL('image/jpeg', 0.87).split(',')[1];
  } finally {
    imagem.close();
  }
}

export function Apresentacao({
  id,
  editar = false,
}: {
  id: number;
  editar?: boolean;
}) {
  const consulta = useRecurso<{
    foto: string | null;
    media: number | null;
    quantidade: number;
  }>(base + '/' + id + '/apresentacao');
  const salvar = useAlteracao();
  const [erro, avisar] = useState(false);
  const [lendo, ler] = useState(false);
  const dados = consulta.data;
  if (!dados)
    return consulta.isError && editar ? (
      <Alert severity="warning">Perfil indisponível. Atualize a página.</Alert>
    ) : null;
  return (
    <section aria-label="Foto e avaliações">
      {dados.foto && (
        <Avatar
          alt="Foto profissional"
          src={'data:image/jpeg;base64,' + dados.foto}
          sx={{ width: 76, height: 76 }}
        />
      )}
      <p>
        {dados.media == null
          ? 'Sem avaliações'
          : '★ ' +
            dados.media.toLocaleString('pt-BR', { maximumFractionDigits: 1 }) +
            ' de 5 · ' +
            dados.quantidade +
            (dados.quantidade === 1 ? ' avaliação' : ' avaliações')}
      </p>
      {editar && (
        <>
          <p>
            A foto aparece no catálogo com recorte quadrado central. Use JPG,
            PNG ou WebP de até 8 MB.
          </p>
          <label>
            Foto do perfil{' '}
            <input
              type="file"
              accept="image/jpeg,image/png,image/webp"
              disabled={lendo || salvar.isPending}
              onChange={async (e) => {
                const arquivo = e.target.files?.[0];
                e.target.value = '';
                if (!arquivo) return;
                ler(true);
                avisar(false);
                salvar.reset();
                try {
                  const jpeg = await miniatura(arquivo);
                  salvar.mutate({
                    method: 'put',
                    url: meu + '/foto',
                    data: { jpeg },
                  });
                } catch {
                  avisar(true);
                } finally {
                  ler(false);
                }
              }}
            />
          </label>
          {dados.foto && (
            <Button
              disabled={lendo || salvar.isPending}
              onClick={() =>
                salvar.mutate({ method: 'delete', url: meu + '/foto' })
              }
            >
              Remover foto
            </Button>
          )}
          {erro && (
            <Alert severity="error">
              Confira o formato e o tamanho da foto.
            </Alert>
          )}
          {salvar.isError && (
            <Alert severity="error">{errorMessage(salvar.error)}</Alert>
          )}
          {salvar.isSuccess && (
            <Alert severity="success">Foto atualizada.</Alert>
          )}
        </>
      )}
    </section>
  );
}

export function Avaliacao({ id, nota }: { id: number; nota: number | null }) {
  const salvar = useAlteracao();
  return (
    <div>
      <p>Avalie o atendimento. Sua nota entra na média do profissional.</p>
      <Rating
        name={'nota-' + id}
        value={nota}
        disabled={salvar.isPending}
        getLabelText={(n) => n + ' de 5'}
        onChange={(_, valor) => {
          if (valor)
            salvar.mutate({
              method: 'put',
              url: '/agendamentos/' + id + '/avaliacao',
              data: { nota: valor },
            });
        }}
      />
      {salvar.isError && (
        <Alert severity="error">{errorMessage(salvar.error)}</Alert>
      )}
      {salvar.isSuccess && <Alert severity="success">Avaliação salva.</Alert>}
    </div>
  );
}
