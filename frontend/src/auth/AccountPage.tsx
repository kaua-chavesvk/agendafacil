import { Alert, Button, CircularProgress } from '@mui/material';
import { useQuery, useQueryClient } from '@tanstack/react-query';
import { NavLink, Navigate, useLocation } from 'react-router-dom';
import { Diretorio } from '../features/profissionais/Diretorio';
import { Gestao } from '../features/profissionais/Gestao';
import { errorMessage } from '../api/http';
import { Brand } from '../components/Brand';
import { getAccount, type Account } from './api';
import { setToken, useToken } from './session';

const profiles: Record<Account['perfil'], string> = {
  CLIENTE: 'Cliente',
  PROFISSIONAL: 'Profissional',
  ADMIN: 'Administrador',
};

export function AccountPage() {
  const pathname = useLocation().pathname.replace(/\/+$/, '').toLowerCase();
  const token = useToken();
  const queryClient = useQueryClient();
  const account = useQuery({
    queryKey: ['conta', token],
    queryFn: ({ signal }) => getAccount(signal),
    retry: false,
  });

  function logout() {
    setToken(null);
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
          <NavLink to="/profissionais">Profissionais</NavLink>
          {account.data.perfil === 'PROFISSIONAL' && (
            <NavLink to="/gestao">Área profissional</NavLink>
          )}
        </nav>
      )}
      <main className="account-main">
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
        {account.data && pathname === '/profissionais' && <Diretorio />}
        {account.data &&
          pathname === '/gestao' &&
          (account.data.perfil === 'PROFISSIONAL' ? (
            <Gestao />
          ) : (
            <Navigate to="/conta" replace />
          ))}
        {account.data && pathname === '/conta' && (
          <>
            <h1>Minha conta</h1>
            <dl className="account-details">
              <div>
                <dt>Nome</dt>
                <dd>{account.data.nome}</dd>
              </div>
              <div>
                <dt>E-mail</dt>
                <dd>{account.data.email}</dd>
              </div>
              <div>
                <dt>Tipo de conta</dt>
                <dd>{profiles[account.data.perfil]}</dd>
              </div>
            </dl>
          </>
        )}
      </main>
    </div>
  );
}
