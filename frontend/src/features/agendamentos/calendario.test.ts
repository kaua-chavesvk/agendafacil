import { expect, it } from 'vitest';
import { criarEvento } from './calendario';
it('exporta instantes em UTC e preserva texto com acentos e separadores', () => {
  const servico = 'Avaliação; ' + 'ç'.repeat(80);
  const arquivo = criarEvento(
    {
      id: 7,
      versao: 2,
      inicio: '2026-12-08T09:00:00-03:00',
      fim: '2026-12-08T09:45:00-03:00',
      servico,
    },
    'Ana,\nSilva',
  );
  expect(arquivo).toContain(
    'DTSTART:20261208T120000Z\r\nDTEND:20261208T124500Z',
  );
  expect(arquivo).toContain('SEQUENCE:2');
  expect(arquivo.replaceAll('\r\n ', '')).toContain(
    'SUMMARY:Avaliação\\; ' + 'ç'.repeat(80),
  );
  expect(arquivo).toContain('DESCRIPTION:Atendimento com Ana\\,\\nSilva');
  expect(
    arquivo
      .split('\r\n')
      .every((l) => new TextEncoder().encode(l).length <= 75),
  ).toBe(true);
});
