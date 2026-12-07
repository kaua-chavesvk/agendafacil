import { Link } from 'react-router-dom';
import { Alert, Button } from '@mui/material';
import { useRecurso, type Pagina } from '../profissionais/catalogo';
import type { Reserva } from './Reservas';

export function Resumo({ profissional }: { profissional: boolean }) {
  const consulta = useRecurso<Pagina<Reserva> & { totalElements: number }>(
    '/agendamentos/meus?grupo=PROXIMAS&size=3',
  );
  const itens = consulta.data?.content ?? [];
  return (
    <section className="resumo-agenda" aria-label="Resumo da agenda">
      <div className="resumo-topo">
        <h2>{profissional ? 'Próximos atendimentos' : 'Próximas reservas'}</h2>
        <Link to={profissional ? '/agenda' : '/profissionais'}>
          {profissional ? 'Abrir agenda' : 'Buscar profissional'}
        </Link>
      </div>
      {consulta.isPending ? (
        <p>Consultando agenda…</p>
      ) : consulta.isError ? (
        <Alert
          severity="warning"
          action={<Button onClick={() => consulta.refetch()}>Atualizar</Button>}
        >
          Agenda indisponível.
        </Alert>
      ) : itens.length ? (
        <>
          <ul>
            {itens.map((item) => {
              const inicio = new Date(item.inicio);
              const formato = new Intl.DateTimeFormat('pt-BR', {
                timeZone: item.fuso,
                day: '2-digit',
                month: 'short',
                hour: '2-digit',
                minute: '2-digit',
              });
              return (
                <li key={item.id}>
                  <time dateTime={item.inicio}>{formato.format(inicio)}</time>
                  <div>
                    <strong>{item.servico}</strong>
                    <br />
                    {profissional ? item.cliente : item.profissional}
                  </div>
                  <small>{item.fuso}</small>
                </li>
              );
            })}
          </ul>
          <Link to="/reservas">
            Ver todas as reservas ({consulta.data?.totalElements})
          </Link>
        </>
      ) : (
        <p>Você ainda não tem atendimentos marcados.</p>
      )}
    </section>
  );
}
