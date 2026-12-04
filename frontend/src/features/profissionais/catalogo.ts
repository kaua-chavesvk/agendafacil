import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { privateApi } from '../../api/http';
import { useSessionMarker } from '../../auth/session';

export type Perfil = {
  id: number;
  nome: string;
  especialidade: string;
  bio: string;
  fuso: string;
  ativo: boolean;
};
export type Servico = {
  id: number;
  nome: string;
  duracaoMinutos: number;
  preco: number;
  ativo: boolean;
};
export type Bloqueio = {
  id: number;
  motivo: string;
  inicio: string;
  fim: string;
};
export type Faixa = { diaSemana: number; horaInicio: string; horaFim: string };
export type Semana = { faixas: Faixa[] };
export type Pagina<T> = { content: T[]; totalPages: number };
export const base = '/profissionais';
export const meu = base + '/me';
export const reais = new Intl.NumberFormat('pt-BR', {
  style: 'currency',
  currency: 'BRL',
});

export function useRecurso<T>(path: string) {
  const token = useSessionMarker();
  return useQuery({
    queryKey: ['catalogo', token, path],
    retry: false,
    queryFn: async ({ signal }) => {
      const res = await privateApi.get<T>(path, { signal });
      return res.status === 204 ? null : res.data;
    },
  });
}

type Alteracao = {
  method: 'post' | 'put' | 'patch' | 'delete';
  url: string;
  data?: unknown;
};

export function useAlteracao(aoSalvar?: () => void) {
  const client = useQueryClient();
  const token = useSessionMarker();
  return useMutation({
    mutationFn: (config: Alteracao) => privateApi.request(config),
    onSuccess: async () => {
      await client.invalidateQueries({ queryKey: ['catalogo', token] });
      aoSalvar?.();
    },
  });
}
