import { z } from 'zod';

export const email = z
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

const comuns = new Set([
  '12345678',
  '123456789',
  '1234567890',
  'password',
  'password123',
  'qwerty123',
  'senha123',
  '12345678910',
]);

export const novaSenha = senha
  .refine((value) => value.length >= 8, 'Use pelo menos 8 caracteres.')
  .refine(
    (value) => !comuns.has(value.trim().toLowerCase()),
    'Evite senhas comuns.',
  );

export const registrationSchema = z
  .object({
    nome: z
      .string()
      .trim()
      .min(1, 'Informe seu nome.')
      .max(120, 'Use no máximo 120 caracteres.'),
    email,
    senha: novaSenha,
    perfil: z.enum(['CLIENTE', 'PROFISSIONAL']),
  })
  .refine(
    ({ senha, email, nome }) =>
      ![email, nome].some(
        (v) => v.trim().toLowerCase() === senha.trim().toLowerCase(),
      ),
    {
      path: ['senha'],
      message: 'Use uma senha diferente do seu nome e e-mail.',
    },
  );

export type Login = z.infer<typeof loginSchema>;
export type Registration = z.infer<typeof registrationSchema>;
