import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { render, screen } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { MemoryRouter } from 'react-router-dom';
import { afterEach, describe, expect, it, vi } from 'vitest';
import { getAccount, login, register } from '../auth/api';
import { getSessionMarker, setSessionMarker } from '../auth/session';
import { AppRoutes } from './AppRoutes';

vi.mock('../auth/api', () => ({
  login: vi.fn(),
  endSession: vi.fn(),
  register: vi.fn(),
  getAccount: vi.fn(),
}));

function renderRoute(path: string) {
  const queryClient = new QueryClient();
  return render(
    <QueryClientProvider client={queryClient}>
      <MemoryRouter initialEntries={[path]}>
        <AppRoutes />
      </MemoryRouter>
    </QueryClientProvider>,
  );
}

afterEach(() => {
  setSessionMarker(null);
  vi.resetAllMocks();
});

describe('Acesso ao AgendaFácil', () => {
  it('apresenta a agenda e permite entrar pela página inicial', async () => {
    renderRoute('/');
    expect(
      screen.getByRole('link', { name: 'Criar minha conta' }),
    ).toHaveAttribute('href', '/cadastro');
    await userEvent.click(screen.getByRole('link', { name: 'Entrar' }));
    expect(
      await screen.findByRole('heading', { name: 'Entre na sua conta' }),
    ).toBeVisible();
  });
  it('redireciona uma visita sem sessão e valida o formulário', async () => {
    const user = userEvent.setup();
    renderRoute('/conta');
    expect(
      await screen.findByRole('heading', { name: 'Entre na sua conta' }),
    ).toBeVisible();
    await user.click(screen.getByRole('button', { name: 'Entrar' }));
    expect(await screen.findByText('Informe seu e-mail.')).toBeVisible();
    expect(screen.getByText('Informe sua senha.')).toBeVisible();
    expect(login).not.toHaveBeenCalled();
  });

  it('cadastra um cliente e abre a conta com os mesmos dados', async () => {
    const user = userEvent.setup();
    const account = {
      id: 1,
      nome: 'Ana Silva',
      email: 'ana@example.test',
      perfil: 'CLIENTE',
    } as const;
    vi.mocked(register).mockResolvedValue(undefined);
    vi.mocked(getAccount).mockResolvedValue(account);
    renderRoute('/cadastro');
    await user.type(screen.getByLabelText(/nome completo/i), account.nome);
    await user.type(screen.getByLabelText(/e-mail/i), account.email);
    await user.type(screen.getByLabelText(/^senha/i), 'senha-segura');
    await user.click(screen.getByRole('button', { name: 'Criar conta' }));
    expect(await screen.findByText(account.nome)).toBeVisible();
    expect(login).toHaveBeenCalledWith({
      email: account.email,
      senha: 'senha-segura',
    });
    expect(register).toHaveBeenCalledWith({
      nome: account.nome,
      email: account.email,
      perfil: 'CLIENTE',
      senha: 'senha-segura',
    });
  });

  it('acessa a conta após entrar e fecha a sessão ao sair', async () => {
    const user = userEvent.setup();
    vi.mocked(login).mockResolvedValue(undefined);
    vi.mocked(getAccount).mockResolvedValue({
      id: 1,
      nome: 'Ana Silva',
      email: 'ana@example.test',
      perfil: 'CLIENTE',
    });
    renderRoute('/login');
    await user.type(screen.getByLabelText(/e-mail/i), 'ana@example.test');
    await user.type(screen.getByLabelText(/^senha/i), 'senha-segura');
    await user.click(screen.getByRole('button', { name: 'Entrar' }));
    expect(await screen.findByText('Ana Silva')).toBeVisible();
    expect(getSessionMarker()).toBeTruthy();
    await user.click(screen.getByRole('button', { name: 'Sair' }));
    expect(
      await screen.findByRole('heading', { name: 'Entre na sua conta' }),
    ).toBeVisible();
    expect(getSessionMarker()).toBeNull();
  });

  it('mostra o erro do servidor sem iniciar uma sessão', async () => {
    const user = userEvent.setup();
    vi.mocked(login).mockRejectedValue({
      isAxiosError: true,
      response: { data: { mensagem: 'E-mail ou senha incorretos.' } },
    });
    renderRoute('/login');
    await user.type(screen.getByLabelText(/e-mail/i), 'ana@example.test');
    await user.type(screen.getByLabelText(/^senha/i), 'senha-errada');
    await user.click(screen.getByRole('button', { name: 'Entrar' }));
    expect(await screen.findByRole('alert')).toHaveTextContent(
      'E-mail ou senha incorretos.',
    );
    expect(getSessionMarker()).toBeNull();
  });
});
