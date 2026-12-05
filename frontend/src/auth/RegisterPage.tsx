import { zodResolver } from '@hookform/resolvers/zod';
import { Alert, Button, MenuItem, TextField } from '@mui/material';
import { useMutation } from '@tanstack/react-query';
import { Controller, useForm } from 'react-hook-form';
import { useNavigate } from 'react-router-dom';
import { errorMessage } from '../api/http';
import { register as createAccount } from './api';
import { PasswordField } from './PasswordField';
import { registrationSchema, type Registration } from './schema';

export function RegisterPage() {
  const navigate = useNavigate();
  const {
    register,
    control,
    handleSubmit,
    formState: { errors },
  } = useForm<Registration>({
    resolver: zodResolver(registrationSchema),
    defaultValues: { nome: '', email: '', senha: '', perfil: 'CLIENTE' },
  });
  const mutation = useMutation({
    mutationFn: createAccount,
    onSuccess: () =>
      navigate('/login', { replace: true, state: { registered: true } }),
  });
  const { ref: nomeRef, ...nome } = register('nome');
  const { ref: emailRef, ...email } = register('email');
  const { ref: senhaRef, ...senha } = register('senha');

  return (
    <>
      <h1>Crie sua conta</h1>
      <p className="auth-intro">
        Cadastre-se para marcar ou oferecer atendimentos.
      </p>
      <form
        className="auth-form"
        noValidate
        onSubmit={handleSubmit((data) => mutation.mutate(data))}
      >
        {mutation.isError && (
          <Alert severity="error">{errorMessage(mutation.error)}</Alert>
        )}
        <TextField
          {...nome}
          inputRef={nomeRef}
          required
          label="Nome completo"
          autoComplete="name"
          error={!!errors.nome}
          helperText={errors.nome?.message}
        />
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
          autoComplete="new-password"
          error={!!errors.senha}
          helperText={errors.senha?.message ?? 'Use pelo menos 8 caracteres.'}
        />
        <Controller
          name="perfil"
          control={control}
          render={({ field: { ref, ...field } }) => (
            <TextField
              {...field}
              inputRef={ref}
              select
              required
              label="Tipo de conta"
              error={!!errors.perfil}
              helperText={errors.perfil?.message}
            >
              <MenuItem value="CLIENTE">Cliente</MenuItem>
              <MenuItem value="PROFISSIONAL">Profissional</MenuItem>
            </TextField>
          )}
        />
        <Button
          variant="contained"
          size="large"
          type="submit"
          loading={mutation.isPending}
          fullWidth
        >
          Criar conta
        </Button>
      </form>
    </>
  );
}
