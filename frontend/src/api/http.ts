import axios from 'axios';
import { getSessionMarker, setSessionMarker } from '../auth/session';

export const publicApi = axios.create({
  baseURL: '/api',
  timeout: 10000,
  headers: { 'X-Agenda-Request': '1' },
});
export const privateApi = axios.create({
  baseURL: '/api',
  timeout: 10000,
  headers: { 'X-Agenda-Request': '1' },
});

privateApi.interceptors.request.use((request) => {
  Object.assign(request, { sessionAtStart: getSessionMarker() });
  return request;
});

privateApi.interceptors.response.use(undefined, (error: unknown) => {
  if (
    axios.isAxiosError(error) &&
    error.response?.status === 401 &&
    (error.config as { sessionAtStart?: string })?.sessionAtStart ===
      getSessionMarker()
  )
    setSessionMarker(null);
  return Promise.reject(error);
});

type ApiError = { mensagem?: string; campos?: Record<string, string> };

export function errorMessage(error: unknown) {
  if (error instanceof Error && error.name === 'CookieIndisponivel')
    return 'O navegador não manteve sua sessão. Permita os cookies do site e acesse por HTTPS ou localhost.';
  if (axios.isAxiosError<ApiError>(error) && !error.response)
    return 'Não foi possível conectar ao AgendaFácil. Confira sua conexão e tente novamente.';
  if (axios.isAxiosError<ApiError>(error) && error.response?.data?.mensagem) {
    const espera = Number(error.response.headers?.['retry-after']);
    if (error.response.status === 429 && espera > 0)
      return (
        'Muitas tentativas. Tente novamente em ' +
        Math.ceil(espera / 60) +
        ' min.'
      );
    const campo = Object.values(error.response.data.campos ?? {})[0];
    if (campo) return campo;
    return error.response.data.mensagem;
  }
  return 'Não foi possível concluir a solicitação. Tente novamente.';
}
