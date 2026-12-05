import { useSyncExternalStore } from 'react';

const storageKey = 'agendafacil.sessionMarker';
sessionStorage.removeItem('agendafacil.accessToken');
const listeners = new Set<() => void>();
let token = window.localStorage?.getItem(storageKey) ?? null;

export function getSessionMarker() {
  return token;
}

export function setSessionMarker(value: string | null) {
  if (value === token) return;
  if (value === null) window.localStorage?.removeItem(storageKey);
  else window.localStorage?.setItem(storageKey, value);
  token = value;
  listeners.forEach((listener) => listener());
}

window.addEventListener('storage', (event) => {
  if (event.key === storageKey || event.key === null) {
    token = window.localStorage?.getItem(storageKey) ?? null;
    listeners.forEach((listener) => listener());
  }
});

function subscribe(listener: () => void) {
  listeners.add(listener);
  return () => listeners.delete(listener);
}

export function useSessionMarker() {
  return useSyncExternalStore(subscribe, getSessionMarker);
}

export function iniciarSessao() {
  setSessionMarker(
    Array.from(crypto.getRandomValues(new Uint32Array(4))).join('-'),
  );
}
