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
          { id: 7, nome: 'Ana Lima', especialidade: 'Pilates', bio: '' },
        ],
        totalPages: 1,
      },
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
  expect(get).toHaveBeenCalledTimes(1);
  fireEvent.click(screen.getByRole('button', { name: 'Ver serviços' }));
  expect(await screen.findByText('Aula individual')).toBeVisible();
  expect(get.mock.calls[1][0]).toBe('/profissionais/7/servicos?page=0&size=10');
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
