import { zodResolver } from '@hookform/resolvers/zod';
import { Alert, Button, TextField } from '@mui/material';
import { useMutation } from '@tanstack/react-query';
import { useForm } from 'react-hook-form';
import axios from 'axios';
import { PasswordField } from './PasswordField';
import { Link, useLocation, useNavigate } from 'react-router-dom';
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
    resetField,
    setFocus,
    formState: { errors },
  } = useForm<Login>({
    resolver: zodResolver(loginSchema),
    defaultValues: { email: '', senha: '' },
  });
  const mutation = useMutation({
    mutationFn: login,
    onError: (error) => {
      if (
        axios.isAxiosError(error) &&
        error.response?.data?.codigo === 'CREDENCIAIS_INVALIDAS'
      ) {
        resetField('senha');
        setFocus('senha');
      }
    },
    onSuccess: () => {
      setSessionMarker(
        Array.from(crypto.getRandomValues(new Uint32Array(4))).join('-'),
      );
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
            Se este e-mail era novo, sua conta foi criada. Se já tinha cadastro,
            use sua senha anterior ou recupere o acesso.
          </Alert>
        )}
        {state?.redefinida && (
          <Alert severity="success">
            Senha alterada. Entre com a nova senha.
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
        <PasswordField
          {...senha}
          inputRef={senhaRef}
          required
          label="Senha"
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
      <Link to="/esqueci-senha">Esqueci minha senha</Link>
    </>
  );
}
