import { expect, test } from '@playwright/test';
import { Temporal } from '@js-temporal/polyfill';
import { randomUUID } from 'node:crypto';
import { resolve, dirname } from 'node:path';
import { readFile } from 'node:fs/promises';

test('cliente reserva, profissional consulta e cancelamento libera o horário', async ({
  browser,
}) => {
  const baseURL = process.env.AGENDA_E2E_URL ?? 'http://127.0.0.1:8081';
  const headers = { 'X-Agenda-Request': '1' };
  const id = randomUUID().slice(0, 8);
  const senha = 'Teste-' + randomUUID();
  const fuso = 'America/Sao_Paulo';
  const data = Temporal.Now.plainDateISO(fuso).add({ days: 1 });
  const pro = await browser.newContext({
    baseURL,
    viewport: { width: 1280, height: 900 },
  });
  const cliente = await browser.newContext({
    baseURL,
    viewport: { width: 390, height: 844 },
    isMobile: true,
    hasTouch: true,
    deviceScaleFactor: 1,
    timezoneId: 'Europe/Lisbon',
    locale: 'pt-BR',
  });
  try {
    const profissional = await pro.newPage(),
      paciente = await cliente.newPage();
    for (const [page, perfil, nome] of [
      [profissional, 'PROFISSIONAL', 'Dra. Ana Lima'],
      [paciente, 'CLIENTE', 'Rafael Sousa'],
    ] as const) {
      const email = perfil.toLowerCase() + id + '@example.test';
      expect(
        (
          await page.request.post('/api/auth/registro', {
            headers,
            data: { nome, email, senha, perfil },
          })
        ).ok(),
      ).toBeTruthy();
      await page.goto('/login');
      await page.getByLabel(/E-mail/).fill(email);
      await page.getByLabel(/Senha/).fill(senha);
      await page.getByRole('button', { name: 'Entrar' }).click();
      await expect(
        page.getByRole('heading', { name: 'Minha conta' }),
      ).toBeVisible();
    }
    const meu = '/api/profissionais/me';
    expect(
      (
        await pro.request.put(meu, {
          headers,
          data: { especialidade: 'Fisioterapia ' + id, bio: '', fuso },
        })
      ).ok(),
    ).toBeTruthy();
    expect(
      (
        await pro.request.post(meu + '/servicos', {
          headers,
          data: { nome: 'Consulta inicial', duracaoMinutos: 45, preco: 120 },
        })
      ).ok(),
    ).toBeTruthy();
    expect(
      (
        await pro.request.put(meu + '/disponibilidades', {
          headers,
          data: {
            faixas: [
              {
                diaSemana: data.dayOfWeek,
                horaInicio: '09:00',
                horaFim: '12:00',
              },
            ],
          },
        })
      ).ok(),
    ).toBeTruthy();
    const instante = (hora: string) =>
      data.toPlainDateTime(hora).toZonedDateTime(fuso).toInstant().toString();
    expect(
      (
        await pro.request.post(meu + '/bloqueios', {
          headers,
          data: {
            motivo: 'Intervalo',
            inicio: instante('11:00'),
            fim: instante('12:00'),
          },
        })
      ).ok(),
    ).toBeTruthy();
    async function abrirHorarios() {
      await paciente
        .getByRole('link', { name: 'Profissionais', exact: true })
        .click();
      const ficha = paciente
        .locator('li')
        .filter({ hasText: 'Fisioterapia ' + id });
      await expect(
        paciente.getByRole('heading', { name: 'Profissionais' }),
      ).toBeVisible();
      await paciente
        .getByLabel('Nome ou especialidade')
        .fill('Fisioterapia ' + id);
      await paciente
        .getByRole('button', { name: 'Buscar', exact: true })
        .click();
      await expect(ficha).toHaveCount(1);
      await ficha.getByRole('button', { name: 'Ver serviços' }).click();
      await ficha.getByRole('button', { name: 'Ver horários livres' }).click();
      await ficha.getByLabel('Data do atendimento').fill(data.toString());
      return ficha
        .getByRole('listitem')
        .filter({ hasText: /09:00.*09:45/ })
        .last()
        .getByRole('button', { name: 'Reservar' });
    }
    await (await abrirHorarios()).click();
    await expect(paciente.getByText(/Reserva confirmada/)).toBeVisible();
    const pasta = process.env.AGENDA_CAPTURA
      ? dirname(resolve(process.env.AGENDA_CAPTURA))
      : undefined;
    if (pasta) {
      await profissional.goto('/conta');
      const resumo = profissional.getByRole('region', {
        name: 'Indicadores mensais',
      });
      await expect(
        resumo.getByText('Pagamentos de serviços concluídos'),
      ).toBeVisible();
      await resumo.screenshot({ path: resolve(pasta, 'resumo-mensal.png') });
    }
    await profissional.getByRole('link', { name: 'Minha agenda' }).click();
    await profissional
      .getByRole('button', { name: 'Dia', exact: true })
      .click();
    const proximoDia = profissional.locator('.fc-next-button');
    await expect(proximoDia).toHaveText('›');
    await proximoDia.click();
    await profissional.getByText('Rafael Sousa · Consulta inicial').click();
    await expect(profissional.getByRole('dialog')).toContainText(
      'Rafael Sousa',
    );
    await profissional.getByRole('button', { name: 'Fechar' }).click();
    await expect(profissional.getByText('Bloqueio · Intervalo')).toBeVisible();
    if (process.env.AGENDA_CAPTURA) {
      await profissional.getByRole('heading', { name: 'Minha agenda' }).hover();
      await profissional
        .locator('.agenda-profissional')
        .screenshot({ path: resolve(process.env.AGENDA_CAPTURA) });
    }
    await paciente.getByRole('link', { name: 'Minhas reservas' }).click();
    await paciente.getByRole('button', { name: 'Reagendar' }).click();
    await paciente
      .getByRole('dialog')
      .getByRole('button', { name: /09:45/ })
      .click();
    await paciente.getByRole('button', { name: 'Confirmar troca' }).click();
    await expect(paciente.getByText('Horário alterado.')).toBeVisible();
    await expect(paciente.getByText(/09:45 até .*10:30/)).toBeVisible();
    const download = paciente.waitForEvent('download');
    await paciente
      .getByRole('button', { name: 'Salvar no calendário' })
      .click();
    const calendario = await download;
    expect(calendario.suggestedFilename()).toMatch(/^reserva-\d+\.ics$/);
    const arquivo = await calendario.path();
    expect(arquivo).toBeTruthy();
    const conteudo = await readFile(arquivo!, 'utf8');
    const formatoIcs = (hora: string) => instante(hora).replace(/[-:]/g, '');
    expect(conteudo).toContain('DTSTART:' + formatoIcs('09:45'));
    expect(conteudo).toContain('DTEND:' + formatoIcs('10:30'));
    expect(
      await paciente.evaluate(() => document.documentElement.scrollWidth),
    ).toBeLessThanOrEqual(390);
    if (pasta)
      await paciente
        .locator('.account-main')
        .screenshot({ path: resolve(pasta, 'reserva-celular.png') });
    await paciente.getByLabel('Nome do profissional').fill('inexistente');
    await paciente
      .getByRole('button', { name: 'Filtrar', exact: true })
      .click();
    await expect(
      paciente.getByRole('button', { name: 'Cancelar reserva' }),
    ).toHaveCount(0);
    await paciente.getByRole('button', { name: 'Limpar filtros' }).click();
    await paciente.getByRole('button', { name: 'Cancelar reserva' }).click();
    await paciente
      .getByRole('dialog')
      .getByRole('button', { name: 'Confirmar' })
      .click();
    await expect(paciente.getByText(/· Cancelada/)).toBeVisible();
    await expect(await abrirHorarios()).toBeVisible();
    await profissional
      .getByRole('button', { name: 'Semana', exact: true })
      .click();
    await expect(
      profissional.getByText('Rafael Sousa · Consulta inicial'),
    ).toHaveCount(0);
  } finally {
    await pro.close();
    await cliente.close();
  }
});
