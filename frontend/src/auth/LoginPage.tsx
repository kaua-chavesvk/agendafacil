import { zodResolver } from '@hookform/resolvers/zod';
import { Alert, Button, TextField } from '@mui/material';
import { useMutation } from '@tanstack/react-query';
import { useForm } from 'react-hook-form';
import { useLocation, useNavigate } from 'react-router-dom';
import { errorMessage } from '../api/http';
import { login } from './api';
import { loginSchema, type Login } from './schema';
import { setSessionMarker } from './session';

export function LoginPage() {
  const navigate = useNavigate();
  const { state } = useLocation();
  const {
    register,
    handleSubmit,
    formState: { errors },
  } = useForm<Login>({
    resolver: zodResolver(loginSchema),
    defaultValues: { email: '', senha: '' },
  });
  const mutation = useMutation({
    mutationFn: login,
    onSuccess: () => {
      setSessionMarker(crypto.randomUUID());
      navigate('/conta', { replace: true });
    },
  });
  const { ref: emailRef, ...email } = register('email');
  const { ref: senhaRef, ...senha } = register('senha');

  return (
    <>
      <h1>Entre na sua conta</h1>
      <p className="auth-intro">
        Acesse o AgendaFácil com seu e-mail e sua senha.
      </p>
      <form
        className="auth-form"
        noValidate
        onSubmit={handleSubmit((data) => mutation.mutate(data))}
      >
        {state?.registered && !mutation.isError && (
          <Alert severity="success">
            Cadastro recebido. Entre com suas credenciais.
          </Alert>
        )}
        {mutation.isError && (
          <Alert severity="error">{errorMessage(mutation.error)}</Alert>
        )}
        <TextField
          {...email}
          inputRef={emailRef}
          required
          label="E-mail"
          type="email"
          autoComplete="username"
          error={!!errors.email}
          helperText={errors.email?.message}
        />
        <TextField
          {...senha}
          inputRef={senhaRef}
          required
          label="Senha"
          type="password"
          autoComplete="current-password"
          error={!!errors.senha}
          helperText={errors.senha?.message}
        />
        <Button
          variant="contained"
          size="large"
          type="submit"
          loading={mutation.isPending}
          fullWidth
        >
          Entrar
        </Button>
      </form>
    </>
  );
}
