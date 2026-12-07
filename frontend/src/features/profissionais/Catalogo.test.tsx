import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { fireEvent, render, screen } from '@testing-library/react';
import { afterEach, expect, it, vi } from 'vitest';
import { privateApi } from '../../api/http';
import { Disponibilidades } from '../disponibilidade/Disponibilidades';
import { Diretorio } from './Diretorio';
import type { ReactElement } from 'react';

afterEach(() => vi.restoreAllMocks());

function mostrar(elemento: ReactElement) {
  render(
    <QueryClientProvider client={new QueryClient()}>
      {elemento}
    </QueryClientProvider>,
  );
}

it('consulta os serviços somente ao abrir o perfil', async () => {
  const get = vi
    .spyOn(privateApi, 'get')
    .mockResolvedValueOnce({
      status: 200,
      data: {
        content: [
          {
            id: 7,
            nome: 'Ana Lima',
            especialidade: 'Pilates',
            bio: '',
            fuso: 'America/Sao_Paulo',
          },
        ],
        totalPages: 1,
      },
    })
    .mockResolvedValueOnce({
      status: 200,
      data: { foto: null, media: 4.5, quantidade: 2 },
    })
    .mockResolvedValueOnce({
      status: 200,
      data: {
        content: [
          { id: 2, nome: 'Aula individual', preco: 80, duracaoMinutos: 50 },
        ],
        totalPages: 1,
      },
    });
  mostrar(<Diretorio />);
  expect(await screen.findByText('Ana Lima')).toBeVisible();
  expect(await screen.findByText(/4,5 de 5/)).toBeVisible();
  expect(get).toHaveBeenCalledTimes(2);
  fireEvent.click(screen.getByRole('button', { name: 'Ver serviços' }));
  expect(await screen.findByText('Aula individual')).toBeVisible();
  expect(get.mock.calls[2][0]).toBe('/profissionais/7/servicos?page=0&size=10');
  get.mockResolvedValueOnce({
    status: 200,
    data: {
      content: [
        { inicio: '2030-01-06T12:00:00Z', fim: '2030-01-06T12:50:00Z' },
      ],
      totalPages: 1,
    },
  });
  fireEvent.click(screen.getByRole('button', { name: 'Ver horários livres' }));
  expect(await screen.findByText(/09:00.*09:50/)).toBeVisible();
  get.mockResolvedValueOnce({
    status: 200,
    data: { content: [], totalPages: 0 },
  });
  fireEvent.change(screen.getByLabelText('Data do atendimento'), {
    target: { value: '2031-02-02' },
  });
  expect(
    await screen.findByText('Nenhum horário livre nesta data.'),
  ).toBeVisible();
  expect(get.mock.calls[4][0]).toContain('servicoId=2&data=2031-02-02');
});

it('preserva o rascunho da semana quando a API rejeita a alteração', async () => {
  vi.spyOn(privateApi, 'get').mockResolvedValue({
    status: 200,
    data: { faixas: [] },
  });
  const salvar = vi.spyOn(privateApi, 'request').mockRejectedValue({
    isAxiosError: true,
    response: {
      data: { mensagem: 'Dois períodos se sobrepõem no mesmo dia.' },
    },
  });
  mostrar(<Disponibilidades fuso="America/Sao_Paulo" />);
  const adicionar = await screen.findByRole('button', {
    name: 'Adicionar período',
  });
  fireEvent.click(adicionar);
  fireEvent.click(adicionar);
  fireEvent.click(screen.getByRole('button', { name: 'Salvar semana' }));
  expect(await screen.findByRole('alert')).toHaveTextContent('se sobrepõem');
  expect(
    screen.getAllByRole('button', { name: 'Remover período' }),
  ).toHaveLength(2);
  expect(salvar).toHaveBeenCalledWith(
    expect.objectContaining({
      method: 'put',
      url: '/profissionais/me/disponibilidades',
      data: {
        faixas: Array(2).fill({
          diaSemana: 1,
          horaInicio: '09:00',
          horaFim: '17:00',
        }),
      },
    }),
  );
  fireEvent.click(screen.getByRole('button', { name: 'Descartar alterações' }));
  expect(screen.getByText('Nenhum período semanal definido.')).toBeVisible();
});
