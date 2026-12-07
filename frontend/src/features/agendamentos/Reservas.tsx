import { baixarEvento } from './calendario';
import { ConfirmarAcao } from '../../components/ConfirmarAcao';
import { Alert, Button } from '@mui/material';
import { useOutletContext } from 'react-router-dom';
import type { Account } from '../../auth/api';
import { errorMessage } from '../../api/http';
import { ListaPaginada } from '../profissionais/ListaPaginada';
import { Reagendar } from './Reagendar';
import { reais, useAlteracao } from '../profissionais/catalogo';

export type Reserva = {
  profissionalId: number;
  servicoId: number;
  fusoAgenda: string;
  preco: number | null;
  recebido: boolean;
  versao: number;
  podeReagendar: boolean;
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

function Detalhe({
  reserva,
  cliente,
  proxima,
}: {
  reserva: Reserva;
  cliente: boolean;
  proxima: boolean;
}) {
  const cancelar = useAlteracao();
  const pagamento = useAlteracao();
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
      <strong>{reserva.servico}</strong>{' '}
      {reserva.preco != null && reais.format(reserva.preco)}
      <p>
        {cliente ? reserva.profissional : reserva.cliente} ·{' '}
        {situacoes[reserva.status]}
      </p>
      <p>
        {formato.format(new Date(reserva.inicio))} até{' '}
        {formato.format(new Date(reserva.fim))} ({reserva.fuso})
      </p>
      {reserva.status === 'CONFIRMADO' && proxima && (
        <div>
          <Button
            onClick={() =>
              baixarEvento(
                reserva,
                cliente ? reserva.profissional : reserva.cliente,
              )
            }
          >
            Salvar no calendário
          </Button>
          <small>
            Arquivo .ics. Se o horário mudar, importe a reserva novamente.
          </small>
        </div>
      )}
      {ativa && <p>Cancelamento até {formato.format(limite)}.</p>}
      {cliente &&
        reserva.status === 'CONFIRMADO' &&
        reserva.dentroDoPrazo &&
        reserva.podeReagendar && <Reagendar reserva={reserva} />}
      {ativa && reserva.dentroDoPrazo && (
        <ConfirmarAcao
          rotulo="Cancelar reserva"
          mensagem="O horário ficará disponível para outra reserva."
          ocupado={cancelar.isPending}
          executar={() =>
            cancelar.mutate({
              method: 'patch',
              url: '/agendamentos/' + reserva.id + '/cancelar?versao=' + reserva.versao,
            })
          }
        />
      )}
      {!cliente && reserva.status === 'CONCLUIDO' && reserva.preco != null && (
        <>
          <p>{reserva.recebido ? 'Recebido' : 'A receber'}</p>
          <ConfirmarAcao
            rotulo={
              reserva.recebido ? 'Desfazer recebimento' : 'Marcar como recebido'
            }
            mensagem={
              'Atualizar o registro de ' +
              reais.format(reserva.preco) +
              '? Esta ação não transfere nem devolve dinheiro.'
            }
            ocupado={pagamento.isPending}
            executar={() =>
              pagamento.mutate({
                method: 'patch',
                url:
                  '/agendamentos/' +
                  reserva.id +
                  '/recebimento?recebido=' +
                  !reserva.recebido +
                  '&versao=' +
                  reserva.versao,
              })
            }
          />
          {pagamento.isError && (
            <Alert severity="error">{errorMessage(pagamento.error)}</Alert>
          )}
        </>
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
      {[
        ['PROXIMAS', 'Próximas', 'Nenhum atendimento próximo.'],
        ['HISTORICO', 'Histórico', 'Nenhuma reserva no histórico.'],
      ].map(([grupo, titulo, vazio]) => (
        <section key={grupo}>
          <h2>{titulo}</h2>
          <ListaPaginada<Reserva>
            path={'/agendamentos/meus?grupo=' + grupo}
            vazio={vazio}
            render={(r) => (
              <Detalhe
                reserva={r}
                proxima={grupo === 'PROXIMAS'}
                cliente={conta.perfil === 'CLIENTE'}
              />
            )}
          />
        </section>
      ))}
    </>
  );
}
