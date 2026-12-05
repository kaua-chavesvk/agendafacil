import { useEffect, useState } from 'react';
import { Alert, Button } from '@mui/material';
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { privateApi, errorMessage } from '../api/http';
import { setSessionMarker, useSessionMarker } from './session';
import { ConfirmarAcao } from '../components/ConfirmarAcao';

type Sessao = { criadaEm: string | null; expiraEm: string; atual: boolean };

export function AvisoSessao({ expira }: { expira: string }) {
  const [aviso, setAviso] = useState(false);
  const cache = useQueryClient();
  useEffect(() => {
    const mostrar = window.setTimeout(
      () => setAviso(true),
      Math.max(0, Date.parse(expira) - Date.now() - 300000),
    );
    return () => window.clearTimeout(mostrar);
  }, [expira]);
  const renovar = useMutation({
    mutationFn: () => privateApi.post('/auth/renovar'),
    onSuccess: () => cache.invalidateQueries({ queryKey: ['conta'] }),
  });
  return (
    aviso && (
      <Alert
        severity="warning"
        action={
          <Button onClick={() => renovar.mutate()} disabled={renovar.isPending}>
            Continuar sessão
          </Button>
        }
      >
        {renovar.isError
          ? errorMessage(renovar.error)
          : 'Sua sessão está perto de expirar. Renove para continuar.'}
      </Alert>
    )
  );
}

export function Sessoes() {
  const [aberto, abrir] = useState(false);
  const token = useSessionMarker();
  const cache = useQueryClient();
  const sessoes = useQuery({
    queryKey: ['sessoes', token],
    enabled: aberto,
    queryFn: async () => (await privateApi.get<Sessao[]>('/auth/sessoes')).data,
  });
  const sair = useMutation({
    mutationFn: () => privateApi.post('/auth/sair-de-todas'),
    onSuccess: () => {
      setSessionMarker(null);
      cache.clear();
    },
  });
  const data = (v: string) => new Date(v).toLocaleString('pt-BR');
  return (
    <section>
      <h2>Sessões ativas</h2>
      <Button aria-expanded={aberto} onClick={() => abrir(!aberto)}>
        {aberto ? 'Ocultar sessões' : 'Ver sessões'}
      </Button>
      {aberto && (
        <>
          {sessoes.isPending && <p role="status">Consultando sessões…</p>}
          {sessoes.isError && (
            <Alert severity="error">{errorMessage(sessoes.error)}</Alert>
          )}
          <ul>
            {sessoes.data?.map((s, i) => (
              <li key={i}>
                {s.atual ? 'Sessão atual' : 'Outra sessão'} ·{' '}
                {s.criadaEm && 'Início em ' + data(s.criadaEm) + ' · '}Expira em{' '}
                {data(s.expiraEm)}
              </li>
            ))}
          </ul>
          <ConfirmarAcao
            rotulo="Sair de todas as sessões"
            mensagem="Você precisará entrar novamente em todos os aparelhos, inclusive neste."
            ocupado={sair.isPending}
            executar={() => sair.mutate()}
          />
          {sair.isError && (
            <Alert severity="error">{errorMessage(sair.error)}</Alert>
          )}
        </>
      )}
    </section>
  );
}
