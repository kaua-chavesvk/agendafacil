import type { Reserva } from './Reservas';

type Evento = Pick<Reserva, 'id' | 'inicio' | 'fim' | 'servico' | 'versao'>;

function dataUtc(iso: string) {
  return new Date(iso)
    .toISOString()
    .replace(/[-:]/g, '')
    .replace(/\.\d{3}Z$/, 'Z');
}

function texto(valor: string) {
  return valor
    .replace(/\\/g, '\\\\')
    .replace(/\r\n|\r|\n/g, '\\n')
    .replace(/[,;]/g, '\\$&');
}

// O iCalendar limita cada linha física a 75 octetos, incluindo a indentação.
function dobrar(linha: string) {
  const encoder = new TextEncoder();
  let bytes = 0;
  let resultado = '';
  for (const caractere of linha) {
    const tamanho = encoder.encode(caractere).length;
    if (bytes + tamanho > 75) {
      resultado += '\r\n ';
      bytes = 1;
    }
    resultado += caractere;
    bytes += tamanho;
  }
  return resultado;
}

export function criarEvento(reserva: Evento, pessoa: string) {
  return [
    'BEGIN:VCALENDAR',
    'VERSION:2.0',
    'PRODID:-//AgendaFacil//Reservas//PT-BR',
    'BEGIN:VEVENT',
    'UID:reserva-' + reserva.id + '@agendafacil-blush.vercel.app',
    'DTSTAMP:' + dataUtc(new Date().toISOString()),
    'SEQUENCE:' + reserva.versao,
    'DTSTART:' + dataUtc(reserva.inicio),
    'DTEND:' + dataUtc(reserva.fim),
    'SUMMARY:' + texto(reserva.servico),
    'DESCRIPTION:' + texto('Atendimento com ' + pessoa),
    'CLASS:PRIVATE',
    'END:VEVENT',
    'END:VCALENDAR',
    '',
  ]
    .map(dobrar)
    .join('\r\n');
}

export function baixarEvento(reserva: Evento, pessoa: string) {
  const arquivo = new Blob([criarEvento(reserva, pessoa)], {
    type: 'text/calendar;charset=utf-8',
  });
  const link = document.createElement('a');
  link.href = URL.createObjectURL(arquivo);
  link.download = 'reserva-' + reserva.id + '.ics';
  link.click();
  setTimeout(() => URL.revokeObjectURL(link.href), 10000);
}
