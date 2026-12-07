import { Temporal } from '@js-temporal/polyfill';
import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { render, screen, waitFor, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { MemoryRouter, Outlet, Route, Routes } from 'react-router-dom';
import { afterEach, expect, it, vi } from 'vitest';
import { http, HttpResponse } from 'msw';
import { server } from '../../test/http';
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
    content: horarios,
    totalPages: horarios.length ? 1 : 0,
  };
}

afterEach(() => vi.restoreAllMocks());

it('envia o horário escolhido pelo cliente e confirma a reserva criada', async () => {
  let criado = false;
  let pedido: unknown;
  server.use(
    http.get('*/api/profissionais/7/horarios-disponiveis', ({ request }) => {
      const params = new URL(request.url).searchParams;
      expect(params.get('servicoId')).toBe('2');
      expect(params.get('data')).toBe('2030-06-03');
      return HttpResponse.json(
        pagina(criado ? [primeiro] : [primeiro, segundo]),
      );
    }),
    http.post('*/api/agendamentos', async ({ request }) => {
      pedido = await request.json();
      criado = true;
      return HttpResponse.json({ id: 42 }, { status: 201 });
    }),
  );
  const user = abrirAgenda();
  await user.click(screen.getByRole('button', { name: 'Ver horários livres' }));
  const lista = await screen.findAllByRole('listitem');
  expect(lista[1]).toHaveTextContent('11:00');
  await user.click(within(lista[1]).getByRole('button', { name: 'Reservar' }));

  expect(await screen.findByRole('alert')).toHaveTextContent(
    'Reserva confirmada',
  );
  expect(pedido).toEqual({
    profissionalId: 7,
    servicoId: 2,
    inicio: segundo.inicio,
  });
  await waitFor(() =>
    expect(screen.getByRole('listitem')).toHaveTextContent('09:00'),
  );
});

it('informa o conflito e retira o horário ocupado da lista de reserva', async () => {
  let ocupado = false;
  const mensagem = 'Este horário já está ocupado.';
  server.use(
    http.get('*/api/profissionais/7/horarios-disponiveis', () =>
      HttpResponse.json(pagina(ocupado ? [] : [primeiro])),
    ),
    http.post('*/api/agendamentos', () => {
      ocupado = true;
      return HttpResponse.json(
        { codigo: 'HORARIO_INDISPONIVEL', mensagem },
        { status: 409 },
      );
    }),
  );
  const user = abrirAgenda();
  await user.click(screen.getByRole('button', { name: 'Ver horários livres' }));
  await user.click(await screen.findByRole('button', { name: 'Reservar' }));

  expect(await screen.findByRole('alert')).toHaveTextContent(mensagem);
  expect(
    await screen.findByText('Nenhum horário livre nesta data.'),
  ).toBeVisible();
  expect(screen.queryByRole('button', { name: 'Reservar' })).toBeNull();
});
