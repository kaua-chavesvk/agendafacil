import { Navigate, Route, Routes } from 'react-router-dom';
import { AccountPage } from '../auth/AccountPage';
import { AuthLayout } from '../auth/AuthLayout';
import { LoginPage } from '../auth/LoginPage';
import { RegisterPage } from '../auth/RegisterPage';
import { useToken } from '../auth/session';

export function AppRoutes() {
  const token = useToken();

  return (
    <Routes>
      <Route
        element={token ? <Navigate to="/conta" replace /> : <AuthLayout />}
      >
        <Route path="/login" element={<LoginPage />} />
        <Route path="/cadastro" element={<RegisterPage />} />
      </Route>
      {['/conta', '/profissionais', '/gestao'].map((path) => (
        <Route
          key={path}
          path={path}
          element={token ? <AccountPage /> : <Navigate to="/login" replace />}
        />
      ))}
      <Route
        path="*"
        element={<Navigate to={token ? '/conta' : '/login'} replace />}
      />
    </Routes>
  );
}
