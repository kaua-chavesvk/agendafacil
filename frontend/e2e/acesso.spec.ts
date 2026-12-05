import { expect, test } from '@playwright/test';
import { randomUUID } from 'node:crypto';

test('recupera acesso e revoga a sessão anterior', async ({
  browser,
  request,
}) => {
  const baseURL = process.env.AGENDA_E2E_URL ?? 'http://127.0.0.1:8081';
  const mailpit = process.env.AGENDA_E2E_MAILPIT ?? 'http://127.0.0.1:8025';
  const email = randomUUID() + '@example.test';
  const senha = randomUUID();
  const antiga = await browser.newContext({ baseURL });
  const nova = await browser.newContext({ baseURL });
  try {
    const conta = await antiga.newPage();
    await conta.goto('/cadastro');
    await conta.getByLabel(/Nome completo/).fill('Cliente de teste');
    await conta.getByLabel(/E-mail/).fill(email);
    await conta.getByLabel(/^Senha/).fill(senha);
    await conta.getByRole('button', { name: 'Criar conta' }).click();
    await expect(
      conta.getByRole('heading', { name: 'Minha conta' }),
    ).toBeVisible();

    const pagina = await nova.newPage();
    await pagina.goto('/cadastro');
    await pagina.getByLabel(/Nome completo/).fill('Cliente de teste');
    await pagina.getByLabel(/E-mail/).fill(email);
    await pagina.getByLabel(/^Senha/).fill(randomUUID());
    await pagina.getByRole('button', { name: 'Criar conta' }).click();
    await expect(pagina.getByRole('alert')).toContainText(
      'Não foi possível entrar com os dados do cadastro',
    );
    await expect(pagina.getByLabel(/E-mail/)).toHaveValue(email);
    await pagina.getByRole('link', { name: 'Esqueci minha senha' }).click();
    await expect(
      pagina.getByRole('heading', { name: 'Recuperar acesso' }),
    ).toBeVisible();
    await expect(pagina.getByLabel(/E-mail/)).toHaveValue(email);
    await pagina.getByRole('button', { name: 'Enviar código' }).click();
    await expect(pagina.getByRole('alert')).toContainText(
      'Se houver uma conta',
    );
    const lista = await (
      await request.get(mailpit + '/api/v1/messages')
    ).json();
    const recebido = lista.messages.find(
      (m: { To: { Address: string }[] }) => m.To[0].Address === email,
    );
    const mensagem = await (
      await request.get(mailpit + '/api/v1/message/' + recebido.ID)
    ).json();
    const codigo = mensagem.Text.match(/[0-9a-f]{64}/)[0];
    const novaSenha = randomUUID();
    await pagina.getByRole('link', { name: 'Já recebi o código' }).click();
    await pagina.getByLabel('Código do e-mail').fill(codigo);
    await pagina.getByLabel('Nova senha').fill(novaSenha);
    await pagina.getByRole('button', { name: 'Salvar nova senha' }).click();
    await expect(pagina.getByRole('alert')).toContainText('Senha alterada');
    expect((await antiga.request.get('/api/auth/me')).status()).toBe(401);
    expect(
      (
        await nova.request.post('/api/auth/redefinir-senha', {
          headers: { 'X-Agenda-Request': '1' },
          data: { token: codigo, senha: novaSenha },
        })
      ).status(),
    ).toBe(400);
    await pagina.getByLabel(/E-mail/).fill(email);
    await pagina.getByLabel(/^Senha/).fill(novaSenha);
    await pagina.getByRole('button', { name: 'Entrar' }).click();
    await expect(
      pagina.getByRole('heading', { name: 'Minha conta' }),
    ).toBeVisible();
  } finally {
    await antiga.close();
    await nova.close();
  }
});
