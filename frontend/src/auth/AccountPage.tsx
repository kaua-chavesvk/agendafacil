import { Indicadores } from '../features/agendamentos/Indicadores';
import { Avisos } from '../features/agendamentos/Avisos';
import { Resumo } from '../features/agendamentos/Resumo';
import { AvisoSessao, Sessoes } from './Sessoes';
import { VerificarEmail } from './VerificarEmail';
import { Alert, Button, CircularProgress } from '@mui/material';
import { useQuery, useQueryClient } from '@tanstack/react-query';
import { NavLink, Navigate, Outlet, useOutletContext } from 'react-router-dom';
import { lazy, Suspense } from 'react';
const Gestao = lazy(() =>
  import('../features/profissionais/Gestao').then((m) => ({
    default: m.Gestao,
  })),
);
import { errorMessage } from '../api/http';
import { Brand } from '../components/Brand';
import { getAccount, endSession, type Account } from './api';
import { setSessionMarker, useSessionMarker } from './session';

const profiles: Record<Account['perfil'], string> = {
  CLIENTE: 'Cliente',
  PROFISSIONAL: 'Profissional',
  ADMIN: 'Administrador',
};

export function AccountPage() {
  const token = useSessionMarker();
  const queryClient = useQueryClient();
  const account = useQuery({
    queryKey: ['conta', token],
    queryFn: ({ signal }) => getAccount(signal),
    retry: false,
  });

  async function logout() {
    try {
      await endSession();
    } catch {
      // A sessão local também termina quando a rede está indisponível.
    }
    setSessionMarker(null);
    queryClient.removeQueries({ queryKey: ['conta'] });
    queryClient.removeQueries({ queryKey: ['catalogo'] });
  }

  return (
    <div className="account-shell">
      <header className="account-header">
        <Brand />
        <Button variant="outlined" onClick={logout}>
          Sair
        </Button>
      </header>
      {account.data && (
        <nav className="account-nav" aria-label="Menu da conta">
          <NavLink to="/conta">Minha conta</NavLink>
          <NavLink to="/reservas">Minhas reservas</NavLink>
          <NavLink to="/profissionais">Profissionais</NavLink>
          {account.data.perfil === 'PROFISSIONAL' && (
            <>
              <NavLink to="/agenda">Minha agenda</NavLink>
              <NavLink to="/gestao">Área profissional</NavLink>
            </>
          )}
        </nav>
      )}
      <main className="account-main">
        {account.data?.sessaoExpiraEm && (
          <AvisoSessao
            key={account.data.sessaoExpiraEm}
            expira={account.data.sessaoExpiraEm}
          />
        )}
        {account.isPending && (
          <CircularProgress size={28} aria-label="Carregando conta" />
        )}
        {account.isError && (
          <Alert
            severity="error"
            action={
              <Button color="inherit" onClick={() => account.refetch()}>
                Tentar novamente
              </Button>
            }
          >
            {errorMessage(account.error)}
          </Alert>
        )}
        {account.data && (
          <Suspense fallback={<p>Carregando…</p>}>
            <Outlet context={account.data} />
          </Suspense>
        )}
      </main>
    </div>
  );
}

export function AreaProfissional() {
  const conta = useOutletContext<Account>();
  return conta.perfil === 'PROFISSIONAL' ? (
    <Gestao />
  ) : (
    <Navigate to="/conta" replace />
  );
}

export function MinhaConta() {
  const conta = useOutletContext<Account>();
  return (
    <>
      <h1>Minha conta</h1>
      <Avisos />
      {conta.perfil === 'PROFISSIONAL' && <Indicadores />}
      <Resumo profissional={conta.perfil === 'PROFISSIONAL'} />
      <dl className="account-details">
        <div>
          <dt>Nome</dt>
          <dd>{conta.nome}</dd>
        </div>
        <div>
          <dt>E-mail</dt>
          <dd>{conta.email}</dd>
        </div>
        <div>
          <dt>Tipo de conta</dt>
          <dd>{profiles[conta.perfil]}</dd>
        </div>
      </dl>
      <Sessoes />
      {conta.emailVerificado ? <p>E-mail confirmado.</p> : <VerificarEmail />}
    </>
  );
}
