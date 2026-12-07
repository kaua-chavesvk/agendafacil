import { Temporal } from '@js-temporal/polyfill';
import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { render, screen, waitFor, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { MemoryRouter, Outlet, Route, Routes } from 'react-router-dom';
import { afterEach, expect, it, vi } from 'vitest';
import { privateApi } from '../../api/http';
import type { Account } from '../../auth/api';
import type { Perfil } from '../profissionais/catalogo';
import { HorariosLivres } from './HorariosLivres';

const cliente: Account = {
  id: 4,
  nome: 'Joana',
  email: 'joana@example.com',
  perfil: 'CLIENTE',
};
const profissional: Perfil = {
  id: 7,
  nome: 'Ana',
  especialidade: 'Fisioterapia',
  bio: '',
  fuso: 'America/Sao_Paulo',
  ativo: true,
};

function abrirAgenda() {
  vi.spyOn(Temporal.Now, 'plainDateISO').mockReturnValue(
    Temporal.PlainDate.from('2030-06-03'),
  );
  const user = userEvent.setup();
  render(
    <QueryClientProvider client={new QueryClient()}>
      <MemoryRouter>
        <Routes>
          <Route element={<Outlet context={cliente} />}>
            <Route
              index
              element={<HorariosLivres perfil={profissional} servicoId={2} />}
            />
          </Route>
        </Routes>
      </MemoryRouter>
    </QueryClientProvider>,
  );
  return user;
}

const primeiro = {
  inicio: '2030-06-03T12:00:00Z',
  fim: '2030-06-03T12:30:00Z',
};
const segundo = { inicio: '2030-06-03T14:00:00Z', fim: '2030-06-03T14:30:00Z' };

function pagina(horarios: (typeof primeiro)[]) {
  return {
    status: 200,
    data: { content: horarios, totalPages: horarios.length ? 1 : 0 },
  };
}

afterEach(() => vi.restoreAllMocks());

it('envia o horário escolhido pelo cliente e confirma a reserva criada', async () => {
  const consultar = vi
    .spyOn(privateApi, 'get')
    .mockResolvedValueOnce(pagina([primeiro, segundo]))
    .mockResolvedValue(pagina([primeiro]));
  const reservar = vi.spyOn(privateApi, 'request').mockResolvedValue({
    status: 201,
    data: { id: 42 },
  });
  const user = abrirAgenda();
  await user.click(screen.getByRole('button', { name: 'Ver horários livres' }));
  const lista = await screen.findAllByRole('listitem');
  expect(consultar.mock.calls[0][0]).toBe(
    '/profissionais/7/horarios-disponiveis?servicoId=2&data=2030-06-03&page=0&size=12',
  );
  expect(lista[1]).toHaveTextContent('11:00');
  await user.click(within(lista[1]).getByRole('button', { name: 'Reservar' }));

  expect(await screen.findByRole('alert')).toHaveTextContent(
    'Reserva confirmada',
  );
  expect(reservar).toHaveBeenCalledExactlyOnceWith({
    method: 'post',
    url: '/agendamentos',
    data: { profissionalId: 7, servicoId: 2, inicio: segundo.inicio },
  });
  await waitFor(() =>
    expect(screen.getByRole('listitem')).toHaveTextContent('09:00'),
  );
});

it('informa o conflito e retira o horário ocupado da lista de reserva', async () => {
  vi.spyOn(privateApi, 'get')
    .mockResolvedValueOnce(pagina([primeiro]))
    .mockResolvedValue(pagina([]));
  const mensagem = 'Este horário já está ocupado.';
  vi.spyOn(privateApi, 'request').mockRejectedValue({
    isAxiosError: true,
    response: { status: 409, data: { mensagem } },
  });
  const user = abrirAgenda();
  await user.click(screen.getByRole('button', { name: 'Ver horários livres' }));
  await user.click(await screen.findByRole('button', { name: 'Reservar' }));

  expect(await screen.findByRole('alert')).toHaveTextContent(mensagem);
  expect(
    await screen.findByText('Nenhum horário livre nesta data.'),
  ).toBeVisible();
  expect(screen.queryByRole('button', { name: 'Reservar' })).toBeNull();
});
