import axios from 'axios';
import { privateApi, publicApi } from '../api/http';
import type { Login, Registration } from './schema';

export type Account = {
  id: number;
  emailVerificado?: boolean;
  sessaoExpiraEm?: string;
  nome: string;
  email: string;
  perfil: Registration['perfil'] | 'ADMIN';
};

export async function login(credentials: Login) {
  await publicApi.post('/auth/login', credentials);
  try {
    await publicApi.get('/auth/me');
  } catch (error) {
    if (axios.isAxiosError(error) && error.response?.status === 401)
      throw new CookieIndisponivel();
    throw error;
  }
}

export class CookieIndisponivel extends Error {
  override name = 'CookieIndisponivel';
}

export async function endSession() {
  await privateApi.post('/auth/logout');
}

export async function register(account: Registration) {
  await publicApi.post('/auth/registro', account);
}

export async function getAccount(signal: AbortSignal) {
  return (await privateApi.get<Account>('/auth/me', { signal })).data;
}
