import axios from 'axios';
import { getToken, setToken } from '../auth/session';

export const publicApi = axios.create({ baseURL: '/api', timeout: 10000 });
export const privateApi = axios.create({ baseURL: '/api', timeout: 10000 });

privateApi.interceptors.request.use((request) => {
  const token = getToken();
  if (token) request.headers.set('Authorization', `Bearer ${token}`);
  return request;
});

privateApi.interceptors.response.use(undefined, (error: unknown) => {
  if (axios.isAxiosError(error) && error.response?.status === 401) {
    const token = getToken();
    if (
      token &&
      error.config?.headers.get('Authorization') === `Bearer ${token}`
    ) {
      setToken(null);
    }
  }
  return Promise.reject(error);
});

type ApiError = { mensagem?: string };

export function errorMessage(error: unknown) {
  if (axios.isAxiosError<ApiError>(error) && error.response?.data?.mensagem) {
    return error.response.data.mensagem;
  }
  return 'Não foi possível concluir a solicitação. Tente novamente.';
}
