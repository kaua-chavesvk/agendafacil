import { useState } from 'react';
import { ListaPaginada } from '../profissionais/ListaPaginada';
import { reais } from '../profissionais/catalogo';

type Movimento = {
  id: number;
  tipo: string;
  servico: string;
  momento: string;
  inicio: string;
  fuso: string;
  valor: number | null;
};

export function Avisos({ reserva }: { reserva?: number }) {
  const [aberto, abrir] = useState(false);
  return (
    <details onToggle={(e) => abrir(e.currentTarget.open)}>
      <summary
        style={{ cursor: 'pointer', padding: '12px 0', fontWeight: 600 }}
      >
        {reserva ? 'Histórico de alterações' : 'Avisos da agenda'}
      </summary>
      {aberto && (
        <ListaPaginada<Movimento>
          path={'/agendamentos/avisos' + (reserva ? '?reserva=' + reserva : '')}
          vazio="Nenhuma atualização registrada."
          render={(m) => {
            const formato = new Intl.DateTimeFormat('pt-BR', {
              timeZone: m.fuso,
              dateStyle: 'short',
              timeStyle: 'short',
            });
            return (
              <>
                <strong>{m.tipo}</strong> · {m.servico}
                {m.tipo.startsWith('Recebimento') &&
                  m.valor != null &&
                  ' · ' + reais.format(m.valor)}
                <div>Atendimento em {formato.format(new Date(m.inicio))}</div>
                <small>
                  Registro em {formato.format(new Date(m.momento))} ({m.fuso})
                </small>
              </>
            );
          }}
        />
      )}
    </details>
  );
}
