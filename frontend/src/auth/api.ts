import { privateApi, publicApi } from '../api/http';
import type { Login, Registration } from './schema';

export type Account = {
  id: number;
  emailVerificado?: boolean;
  nome: string;
  email: string;
  perfil: Registration['perfil'] | 'ADMIN';
};

export async function login(credentials: Login) {
  await publicApi.post('/auth/login', credentials);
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
