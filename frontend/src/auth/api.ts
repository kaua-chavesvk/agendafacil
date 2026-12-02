import { privateApi, publicApi } from '../api/http';
import type { Login, Registration } from './schema';

export type Account = {
  id: number;
  nome: string;
  email: string;
  perfil: Registration['perfil'] | 'ADMIN';
};

type Session = { token: string; tipo: 'Bearer'; expiraEmSegundos: number };

export async function login(credentials: Login) {
  return (await publicApi.post<Session>('/auth/login', credentials)).data;
}

export async function register(account: Registration) {
  return (await publicApi.post<Account>('/auth/registro', account)).data;
}

export async function getAccount(signal: AbortSignal) {
  return (await privateApi.get<Account>('/auth/me', { signal })).data;
}
