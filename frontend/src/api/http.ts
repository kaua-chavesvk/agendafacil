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

type ApiError = { mensagem?: string };

export function errorMessage(error: unknown) {
  if (axios.isAxiosError<ApiError>(error) && error.response?.data?.mensagem) {
    return error.response.data.mensagem;
  }
  return 'Não foi possível concluir a solicitação. Tente novamente.';
}
