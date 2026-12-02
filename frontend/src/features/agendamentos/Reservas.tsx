import { Alert, Button } from '@mui/material';
import { useOutletContext } from 'react-router-dom';
import type { Account } from '../../auth/api';
import { errorMessage } from '../../api/http';
import { ListaPaginada } from '../profissionais/ListaPaginada';
import { useAlteracao } from '../profissionais/catalogo';

type Reserva = {
  id: number;
  servico: string;
  profissional: string;
  cliente: string;
  fuso: string;
  inicio: string;
  fim: string;
  status: 'CONFIRMADO' | 'CANCELADO' | 'CONCLUIDO' | 'PENDENTE';
  cancelarAte: string;
  dentroDoPrazo: boolean;
};

const situacoes = {
  CONFIRMADO: 'Confirmada',
  CANCELADO: 'Cancelada',
  CONCLUIDO: 'Concluída',
  PENDENTE: 'Pendente',
};

function Detalhe({ reserva, cliente }: { reserva: Reserva; cliente: boolean }) {
  const cancelar = useAlteracao();
  const formato = new Intl.DateTimeFormat('pt-BR', {
    dateStyle: 'short',
    timeStyle: 'short',
    timeZone: reserva.fuso,
  });
  const ativa =
    reserva.status === 'CONFIRMADO' || reserva.status === 'PENDENTE';
  const limite = new Date(reserva.cancelarAte);
  return (
    <>
      <strong>{reserva.servico}</strong>
      <p>
        {cliente ? reserva.profissional : reserva.cliente} ·{' '}
        {situacoes[reserva.status]}
      </p>
      <p>
        {formato.format(new Date(reserva.inicio))} até{' '}
        {formato.format(new Date(reserva.fim))} ({reserva.fuso})
      </p>
      {ativa && <p>Cancelamento até {formato.format(limite)}.</p>}
      {ativa && reserva.dentroDoPrazo && (
        <Button
          disabled={cancelar.isPending}
          onClick={() => {
            if (window.confirm('Cancelar esta reserva?'))
              cancelar.mutate({
                method: 'patch',
                url: '/agendamentos/' + reserva.id + '/cancelar',
              });
          }}
        >
          Cancelar reserva
        </Button>
      )}
      {cancelar.isError && (
        <Alert severity="error">{errorMessage(cancelar.error)}</Alert>
      )}
    </>
  );
}

export function Reservas() {
  const conta = useOutletContext<Account>();
  return (
    <>
      <h1>Minhas reservas</h1>
      <ListaPaginada<Reserva>
        path="/agendamentos/meus"
        vazio="Nenhuma reserva encontrada."
        render={(r) => (
          <Detalhe reserva={r} cliente={conta.perfil === 'CLIENTE'} />
        )}
      />
    </>
  );
}
