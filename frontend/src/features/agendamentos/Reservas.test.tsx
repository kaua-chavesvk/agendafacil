import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { render, screen, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { MemoryRouter, Outlet, Route, Routes } from 'react-router-dom';
import { beforeEach, expect, it } from 'vitest';
import { http, HttpResponse } from 'msw';
import { server } from '../../test/http';
import { Reservas, type Reserva } from './Reservas';

const original: Reserva = {
  id: 42,
  profissionalId: 7,
  servicoId: 2,
  profissional: 'Ana',
  cliente: 'Joana',
  servico: 'Consulta',
  fuso: 'America/Sao_Paulo',
  fusoAgenda: 'America/Sao_Paulo',
  inicio: '2030-06-03T12:00:00Z',
  fim: '2030-06-03T12:30:00Z',
  cancelarAte: '2030-06-03T10:00:00Z',
  dentroDoPrazo: true,
  podeReagendar: true,
  status: 'CONFIRMADO',
  preco: 120,
  nota: null,
  recebido: false,
  versao: 3,
};
const destino = { inicio: '2030-06-03T14:00:00Z', fim: '2030-06-03T14:30:00Z' };
let reserva: Reserva;

function pagina<T>(content: T[]) {
  return { content, totalPages: content.length ? 1 : 0 };
}

beforeEach(() => {
  reserva = { ...original };
  server.use(
    http.get('*/api/agendamentos/meus', ({ request }) => {
      const historico =
        new URL(request.url).searchParams.get('grupo') === 'HISTORICO';
      return HttpResponse.json(
        pagina(historico === (reserva.status === 'CANCELADO') ? [reserva] : []),
      );
    }),
    http.get('*/api/profissionais/7/horarios-disponiveis', () =>
      HttpResponse.json(pagina([destino])),
    ),
  );
});

function abrirReservas() {
  const user = userEvent.setup();
  render(
    <QueryClientProvider client={new QueryClient()}>
      <MemoryRouter>
        <Routes>
          <Route
            element={
              <Outlet context={{ id: 4, nome: 'Joana', perfil: 'CLIENTE' }} />
            }
          >
            <Route index element={<Reservas />} />
          </Route>
        </Routes>
      </MemoryRouter>
    </QueryClientProvider>,
  );
  return user;
}

it('só cancela após confirmação e move a reserva para o histórico', async () => {
  let chamadas = 0;
  let versao: string | null = null;
  server.use(
    http.patch('*/api/agendamentos/42/cancelar', ({ request }) => {
      chamadas++;
      versao = new URL(request.url).searchParams.get('versao');
      reserva = { ...reserva, status: 'CANCELADO', versao: 4 };
      return new HttpResponse(null, { status: 204 });
    }),
  );
  const user = abrirReservas();
  await user.click(
    await screen.findByRole('button', { name: 'Cancelar reserva' }),
  );
  expect(chamadas).toBe(0);
  await user.click(
    within(screen.getByRole('dialog')).getByRole('button', {
      name: 'Confirmar',
      exact: true,
    }),
  );
  expect(await screen.findByText('Ana · Cancelada')).toBeVisible();
  expect(await screen.findByText('Nenhum atendimento próximo.')).toBeVisible();
  expect(chamadas).toBe(1);
  expect(versao).toBe('3');
});

it('mostra o conflito de cancelamento e preserva a reserva confirmada', async () => {
  const mensagem = 'A reserva mudou. Atualize a página e confira o horário.';
  server.use(
    http.patch('*/api/agendamentos/42/cancelar', () =>
      HttpResponse.json(
        { codigo: 'RESERVA_ALTERADA', mensagem },
        { status: 409 },
      ),
    ),
  );
  const user = abrirReservas();
  await user.click(
    await screen.findByRole('button', { name: 'Cancelar reserva' }),
  );
  await user.click(
    within(screen.getByRole('dialog')).getByRole('button', {
      name: 'Confirmar',
      exact: true,
    }),
  );
  expect(await screen.findByRole('alert')).toHaveTextContent(mensagem);
  expect(screen.getByText('Ana · Confirmada')).toBeVisible();
});

it('oculta cancelamento e reagendamento quando o prazo terminou', async () => {
  reserva.dentroDoPrazo = false;
  abrirReservas();
  expect(await screen.findByText('Ana · Confirmada')).toBeVisible();
  expect(screen.getByText(/Cancelamento até/)).toHaveTextContent(
    '03/06/2030, 07:00',
  );
  expect(screen.queryByRole('button', { name: 'Cancelar reserva' })).toBeNull();
  expect(
    screen.queryByRole('button', { name: 'Reagendar', exact: true }),
  ).toBeNull();
});

it('reagenda com a versão atual e mostra o novo horário no fuso do profissional', async () => {
  let pedido: unknown;
  server.use(
    http.patch('*/api/agendamentos/42/reagendar', async ({ request }) => {
      pedido = await request.json();
      reserva = { ...reserva, ...destino, versao: 4 };
      return new HttpResponse(null, { status: 204 });
    }),
  );
  const user = abrirReservas();
  await user.click(
    await screen.findByRole('button', { name: 'Reagendar', exact: true }),
  );
  expect(
    screen.getByRole('button', { name: 'Confirmar troca' }),
  ).toBeDisabled();
  await user.click(await screen.findByRole('button', { name: /11:00/ }));
  await user.click(screen.getByRole('button', { name: 'Confirmar troca' }));
  expect(await screen.findByText('Horário alterado.')).toBeVisible();
  expect(pedido).toEqual({ inicio: destino.inicio, versao: 3 });
  expect(screen.getByText(/11:00 até/)).toHaveTextContent('America/Sao_Paulo');
});

it('limpa a seleção e atualiza as vagas após conflito de reagendamento', async () => {
  let ocupado = false;
  server.use(
    http.get('*/api/profissionais/7/horarios-disponiveis', () =>
      HttpResponse.json(pagina(ocupado ? [] : [destino])),
    ),
    http.patch('*/api/agendamentos/42/reagendar', () => {
      ocupado = true;
      return HttpResponse.json(
        {
          codigo: 'HORARIO_INDISPONIVEL',
          mensagem: 'Este horário já não está disponível. Escolha outro.',
        },
        { status: 409 },
      );
    }),
  );
  const user = abrirReservas();
  await user.click(
    await screen.findByRole('button', { name: 'Reagendar', exact: true }),
  );
  await user.click(await screen.findByRole('button', { name: /11:00/ }));
  await user.click(screen.getByRole('button', { name: 'Confirmar troca' }));
  expect(await screen.findByRole('alert')).toHaveTextContent(
    'Este horário já não está disponível.',
  );
  expect(
    await screen.findByText('Sem outros horários livres. Escolha outra data.'),
  ).toBeVisible();
  expect(
    screen.getByRole('button', { name: 'Confirmar troca' }),
  ).toBeDisabled();
  expect(screen.getByText(/Horário atual:/)).toHaveTextContent('09:00');
});

it('consulta o histórico de alterações da reserva selecionada', async () => {
  let id: string | null = null;
  server.use(
    http.get('*/api/agendamentos/avisos', ({ request }) => {
      id = new URL(request.url).searchParams.get('reserva');
      return HttpResponse.json(
        pagina([
          {
            id: 8,
            tipo: 'Reserva criada',
            servico: 'Consulta',
            momento: '2030-06-01T12:00:00Z',
            inicio: original.inicio,
            fuso: original.fuso,
            valor: null,
          },
        ]),
      );
    }),
  );
  const user = abrirReservas();
  await user.click(await screen.findByText('Histórico de alterações'));
  expect(await screen.findByText('Reserva criada')).toBeVisible();
  expect(id).toBe('42');
  expect(screen.getByText(/Registro em/)).toHaveTextContent(
    '01/06/2030, 09:00',
  );
});
