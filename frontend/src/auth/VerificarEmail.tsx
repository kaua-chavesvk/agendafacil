import { useState } from 'react';
import { useMutation, useQueryClient } from '@tanstack/react-query';
import { Alert, Button, TextField } from '@mui/material';
import { privateApi, errorMessage } from '../api/http';

export function VerificarEmail() {
  const [codigo, alterar] = useState('');
  const cache = useQueryClient();
  const path = '/auth/verificacao-email';
  const envio = useMutation({ mutationFn: () => privateApi.post(path) });
  const confirmar = useMutation({
    mutationFn: () =>
      privateApi.post(path + '/confirmar', { codigo: codigo.trim() }),
    onSuccess: () => cache.invalidateQueries({ queryKey: ['conta'] }),
  });
  return (
    <section>
      <h2>Confirmar e-mail</h2>
      <p>Confirme seu endereço para receber lembretes de atendimento.</p>
      <Button disabled={envio.isPending} onClick={() => envio.mutate()}>
        Enviar código por e-mail
      </Button>
      {envio.isSuccess && (
        <Alert severity="success">
          Código enviado. Ele vale por 20 minutos.
        </Alert>
      )}
      {envio.isError && (
        <Alert severity="error">{errorMessage(envio.error)}</Alert>
      )}
      <form
        onSubmit={(e) => {
          e.preventDefault();
          confirmar.mutate();
        }}
      >
        <TextField
          label="Código recebido"
          required
          value={codigo}
          onChange={(e) => alterar(e.target.value)}
          autoComplete="one-time-code"
        />
        <Button type="submit" disabled={confirmar.isPending}>
          Confirmar e-mail
        </Button>
      </form>
      {confirmar.isError && (
        <Alert severity="error">{errorMessage(confirmar.error)}</Alert>
      )}
    </section>
  );
}
