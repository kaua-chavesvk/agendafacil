import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { render, screen, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { http, HttpResponse } from 'msw';
import { MemoryRouter, Outlet, Route, Routes } from 'react-router-dom';
import { afterEach, beforeEach, expect, it, vi } from 'vitest';
import type { Account } from '../../auth/api';
import { server } from '../../test/http';
import Agenda from './Agenda';

const profissional: Account = {
  id: 1,
  nome: 'Ana',
  email: 'ana@example.test',
  perfil: 'PROFISSIONAL',
};
const evento = {
  id: 42,
  tipo: 'RESERVA',
  titulo: 'Consulta',
  cliente: 'Joana',
  inicio: '2030-06-03T12:00:00Z',
  fim: '2030-06-03T12:45:00Z',
  status: 'CONFIRMADO',
};

beforeEach(() => {
  vi.setSystemTime(new Date('2030-06-03T15:00:00Z'));
  server.use(
    http.get('*/api/profissionais/me', () =>
      HttpResponse.json({ id: 3, fuso: 'America/Sao_Paulo' }),
    ),
    http.get('*/api/profissionais/me/disponibilidades', () =>
      HttpResponse.json({ faixas: [] }),
    ),
  );
});

afterEach(() => vi.useRealTimers());

function abrirAgenda(conta = profissional) {
  const user = userEvent.setup();
  render(
    <QueryClientProvider client={new QueryClient()}>
      <MemoryRouter initialEntries={['/agenda']}>
        <Routes>
          <Route element={<Outlet context={conta} />}>
            <Route path="/agenda" element={<Agenda />} />
            <Route path="/conta" element={<h1>Minha conta</h1>} />
            <Route path="/gestao" element={<h1>Gerenciar perfil</h1>} />
          </Route>
        </Routes>
      </MemoryRouter>
    </QueryClientProvider>,
  );
  return user;
}

it('leva o cliente para a própria conta', async () => {
  abrirAgenda({ ...profissional, perfil: 'CLIENTE' });
  expect(
    await screen.findByRole('heading', { name: 'Minha conta' }),
  ).toBeVisible();
});

it('orienta o profissional sem perfil publicado a abrir a gestão', async () => {
  server.use(
    http.get(
      '*/api/profissionais/me',
      () => new HttpResponse(null, { status: 204 }),
    ),
  );
  const user = abrirAgenda();
  await user.click(
    await screen.findByRole('link', {
      name: 'Publicar perfil para abrir a agenda',
    }),
  );
  expect(
    await screen.findByRole('heading', { name: 'Gerenciar perfil' }),
  ).toBeVisible();
});

it('conclui um atendimento encerrado e atualiza o estado na agenda', async () => {
  let concluido = false;
  server.use(
    http.get('*/api/profissionais/me/agenda', () =>
      HttpResponse.json([
        { ...evento, status: concluido ? 'CONCLUIDO' : 'CONFIRMADO' },
      ]),
    ),
    http.patch('*/api/agendamentos/42/concluir', () => {
      concluido = true;
      return new HttpResponse(null, { status: 204 });
    }),
  );

  const user = abrirAgenda();
  await user.click(await screen.findByText('Joana · Consulta'));
  const dialogo = screen.getByRole('dialog');
  expect(within(dialogo).getByText(/09:00 até/)).toHaveTextContent('09:45');
  await user.click(
    within(dialogo).getByRole('button', { name: 'Concluir atendimento' }),
  );
  const atualizado = await screen.findByText('Joana · Consulta', {
    selector: '.agenda-concluido .fc-event-title',
  });
  await user.click(atualizado);
  const detalhe = screen.getByRole('dialog');
  expect(within(detalhe).getByText('Concluído')).toBeVisible();
  expect(
    within(detalhe).queryByRole('button', { name: 'Concluir atendimento' }),
  ).toBeNull();
});
