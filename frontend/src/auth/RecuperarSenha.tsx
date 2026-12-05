import { useState } from 'react';
import { useMutation } from '@tanstack/react-query';
import { Link, useLocation, useNavigate } from 'react-router-dom';
import { Alert, Button, TextField } from '@mui/material';
import { publicApi, errorMessage } from '../api/http';
import { email as emailSchema, novaSenha } from './schema';
import { PasswordField } from './PasswordField';
import { setSessionMarker } from './session';

export function EsqueciSenha() {
  const { state } = useLocation();
  const [email, setEmail] = useState<string>(state?.email ?? '');
  const [erro, setErro] = useState('');
  const envio = useMutation({
    mutationFn: (endereco: string) =>
      publicApi.post('/auth/esqueci-senha', { email: endereco }),
  });
  return (
    <>
      <h1>Recuperar acesso</h1>
      <p>Informe o e-mail que usou no cadastro.</p>
      <form
        className="auth-form"
        onSubmit={(e) => {
          e.preventDefault();
          const resultado = emailSchema.safeParse(email);
          setErro(resultado.success ? '' : resultado.error.issues[0].message);
          if (resultado.success) envio.mutate(resultado.data);
        }}
      >
        <TextField
          label="E-mail"
          type="email"
          required
          autoComplete="email"
          value={email}
          onChange={(e) => setEmail(e.target.value)}
          error={!!erro}
          helperText={erro}
        />
        <Button variant="contained" type="submit" loading={envio.isPending}>
          Enviar código
        </Button>
        {envio.isSuccess && (
          <Alert severity="success">
            Se houver uma conta com esse e-mail, você receberá um código válido
            por 30 minutos. Confira também o spam.
          </Alert>
        )}
        {envio.isError && (
          <Alert severity="error">{errorMessage(envio.error)}</Alert>
        )}
        <Link to="/redefinir-senha">Já recebi o código</Link>
      </form>
    </>
  );
}

export function RedefinirSenha() {
  const { hash } = useLocation();
  const [token, setToken] = useState(hash.slice(1));
  const [senha, setSenha] = useState('');
  const [erro, setErro] = useState('');
  const navigate = useNavigate();
  const salvar = useMutation({
    mutationFn: () =>
      publicApi.post('/auth/redefinir-senha', { token: token.trim(), senha }),
    onSuccess: () => {
      setSessionMarker(null);
      navigate('/login', { replace: true, state: { redefinida: true } });
    },
  });
  return (
    <>
      <h1>Definir nova senha</h1>
      <form
        className="auth-form"
        onSubmit={(e) => {
          e.preventDefault();
          const resultado = novaSenha.safeParse(senha);
          setErro(resultado.success ? '' : resultado.error.issues[0].message);
          if (resultado.success) salvar.mutate();
        }}
      >
        <TextField
          label="Código do e-mail"
          value={token}
          required
          autoComplete="one-time-code"
          slotProps={{
            htmlInput: {
              pattern: '[0-9a-f]{64}',
              title: 'Cole o código completo recebido por e-mail.',
            },
          }}
          onChange={(e) => setToken(e.target.value.trim())}
        />
        <PasswordField
          label="Nova senha"
          value={senha}
          autoComplete="new-password"
          required
          onChange={(e) => setSenha(e.target.value)}
          error={!!erro}
          helperText={erro || 'Use pelo menos 8 caracteres.'}
        />
        <Button variant="contained" type="submit" loading={salvar.isPending}>
          Salvar nova senha
        </Button>
        {salvar.isError && (
          <Alert severity="error">{errorMessage(salvar.error)}</Alert>
        )}
        <Link to="/esqueci-senha">Solicitar outro código</Link>
      </form>
    </>
  );
}
