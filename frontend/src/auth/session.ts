import { useSyncExternalStore } from 'react';

const storageKey = 'agendafacil.accessToken';
const listeners = new Set<() => void>();
let token = sessionStorage.getItem(storageKey);

export function getToken() {
  return token;
}

export function setToken(value: string | null) {
  if (value === token) return;
  if (value === null) sessionStorage.removeItem(storageKey);
  else sessionStorage.setItem(storageKey, value);
  token = value;
  listeners.forEach((listener) => listener());
}

function subscribe(listener: () => void) {
  listeners.add(listener);
  return () => listeners.delete(listener);
}

export function useToken() {
  return useSyncExternalStore(subscribe, getToken);
}
