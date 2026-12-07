import { Inicio } from './Inicio';
import { lazy, Suspense } from 'react';
const Reservas = lazy(() =>
  import('../features/agendamentos/Reservas').then((m) => ({
    default: m.Reservas,
  })),
);
const Diretorio = lazy(() =>
  import('../features/profissionais/Diretorio').then((m) => ({
    default: m.Diretorio,
  })),
);
import { Navigate, Route, Routes } from 'react-router-dom';
import { AccountPage, AreaProfissional, MinhaConta } from '../auth/AccountPage';
import { EsqueciSenha, RedefinirSenha } from '../auth/RecuperarSenha';
import { AuthLayout } from '../auth/AuthLayout';
import { LoginPage } from '../auth/LoginPage';
import { RegisterPage } from '../auth/RegisterPage';
import { useSessionMarker } from '../auth/session';

const Agenda = lazy(() => import('../features/agenda/Agenda'));

export function AppRoutes() {
  const token = useSessionMarker();

  return (
    <Routes>
      <Route
        path="/"
        element={token ? <Navigate to="/conta" replace /> : <Inicio />}
      />
      <Route element={<AuthLayout />}>
        <Route path="/esqueci-senha" element={<EsqueciSenha />} />
        <Route path="/redefinir-senha" element={<RedefinirSenha />} />
      </Route>
      <Route
        element={token ? <Navigate to="/conta" replace /> : <AuthLayout />}
      >
        <Route path="/login" element={<LoginPage />} />
        <Route path="/cadastro" element={<RegisterPage />} />
      </Route>
      <Route
        element={token ? <AccountPage /> : <Navigate to="/login" replace />}
      >
        <Route path="/conta" element={<MinhaConta />} />
        <Route
          path="/agenda"
          element={
            <Suspense fallback={<p>Carregando agenda…</p>}>
              <Agenda />
            </Suspense>
          }
        />
        <Route path="/reservas" element={<Reservas />} />
        <Route path="/gestao" element={<AreaProfissional />} />
        <Route path="/profissionais" element={<Diretorio />} />
      </Route>
      <Route
        path="*"
        element={<Navigate to={token ? '/conta' : '/login'} replace />}
      />
    </Routes>
  );
}
