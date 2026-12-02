import { z } from 'zod';

const email = z
  .string()
  .trim()
  .min(1, 'Informe seu e-mail.')
  .max(254, 'Use no máximo 254 caracteres.')
  .pipe(z.email('Informe um e-mail válido.'));

const senha = z
  .string()
  .refine((value) => value.trim().length > 0, 'Informe sua senha.')
  .refine(
    (value) => new TextEncoder().encode(value).length <= 72,
    'Use uma senha de até 72 bytes.',
  );

export const loginSchema = z.object({ email, senha });

export const registrationSchema = z.object({
  nome: z
    .string()
    .trim()
    .min(1, 'Informe seu nome.')
    .max(120, 'Use no máximo 120 caracteres.'),
  email,
  senha: senha.refine(
    (value) => value.length >= 8,
    'Use pelo menos 8 caracteres.',
  ),
  perfil: z.enum(['CLIENTE', 'PROFISSIONAL']),
});

export type Login = z.infer<typeof loginSchema>;
export type Registration = z.infer<typeof registrationSchema>;
