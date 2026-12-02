import { Link, Outlet, useLocation } from 'react-router-dom';
import { Brand } from '../components/Brand';

export function AuthLayout() {
  const { pathname } = useLocation();

  return (
    <main className="auth-shell">
      <section className="auth-panel">
        <Brand />
        <div className="auth-content">
          <Outlet />
        </div>
        <nav className="auth-switch" aria-label="Acesso à conta">
          {pathname === '/cadastro' ? (
            <>
              Já tem conta? <Link to="/login">Entrar</Link>
            </>
          ) : (
            <>
              Primeira vez por aqui? <Link to="/cadastro">Criar conta</Link>
            </>
          )}
        </nav>
      </section>
      <div className="auth-art" aria-hidden="true">
        <div className="calendar-art">
          <div className="calendar-rings" />
          <div className="calendar-grid">
            {Array.from({ length: 21 }, (_, index) => (
              <span key={index} />
            ))}
          </div>
        </div>
      </div>
    </main>
  );
}
