import FullCalendar from '@fullcalendar/react';
import timeGrid from '@fullcalendar/timegrid';
import luxon from '@fullcalendar/luxon3';
import ptBr from '@fullcalendar/core/locales/pt-br';
import { useCallback, useEffect, useRef, useState } from 'react';
import type { EventSourceFuncArg } from '@fullcalendar/core';
import {
  Alert,
  Button,
  Dialog,
  DialogActions,
  DialogContent,
  DialogTitle,
} from '@mui/material';
import { Link, Navigate, useOutletContext } from 'react-router-dom';
import { privateApi, errorMessage } from '../../api/http';
import type { Account } from '../../auth/api';
import {
  meu,
  useAlteracao,
  useRecurso,
  type Perfil,
  type Semana,
} from '../profissionais/catalogo';

type Evento = {
  id: number;
  tipo: 'RESERVA' | 'BLOQUEIO';
  titulo: string;
  cliente: string;
  inicio: string;
  fim: string;
  status: string;
};

function Calendario({ perfil }: { perfil: Perfil }) {
  const calendario = useRef<FullCalendar>(null);
  const [detalhe, selecionar] = useState<Evento | null>(null);
  useEffect(() => {
    const atualizar = () => calendario.current?.getApi().refetchEvents();
    window.addEventListener('focus', atualizar);
    const timer = window.setInterval(atualizar, 60000);
    return () => {
      window.removeEventListener('focus', atualizar);
      window.clearInterval(timer);
    };
  }, []);
  const [erro, setErro] = useState('');
  const semana = useRecurso<Semana>(meu + '/disponibilidades');
  const concluir = useAlteracao(() => {
    selecionar(null);
    calendario.current?.getApi().refetchEvents();
  });
  const eventos = useCallback(async (periodo: EventSourceFuncArg) => {
    try {
      const { data } = await privateApi.get<Evento[]>(meu + '/agenda', {
        params: {
          inicio: periodo.start.toISOString(),
          fim: periodo.end.toISOString(),
        },
      });
      setErro('');
      return data.map((e) => ({
        id: e.tipo + e.id,
        title:
          e.tipo === 'BLOQUEIO'
            ? 'Bloqueio · ' + e.titulo
            : e.cliente + ' · ' + e.titulo,
        start: e.inicio,
        end: e.fim,
        backgroundColor:
          e.tipo === 'BLOQUEIO'
            ? '#625d59'
            : e.status === 'CONCLUIDO'
              ? '#36634b'
              : '#7f3c27',
        extendedProps: { evento: e },
      }));
    } catch (e) {
      setErro(errorMessage(e));
      throw e;
    }
  }, []);
  const formato = new Intl.DateTimeFormat('pt-BR', {
    dateStyle: 'short',
    timeStyle: 'short',
    timeZone: perfil.fuso,
  });
  return (
    <>
      <p>
        Horários em {perfil.fuso}. O fundo sombreado indica períodos fora do
        expediente.
      </p>
      {erro && (
        <Alert
          severity="error"
          action={
            <Button
              onClick={() => calendario.current?.getApi().refetchEvents()}
            >
              Tentar novamente
            </Button>
          }
        >
          {erro}
        </Alert>
      )}
      {semana.isError && (
        <Alert severity="error">Falha ao carregar o expediente.</Alert>
      )}
      <FullCalendar
        ref={calendario}
        plugins={[timeGrid, luxon]}
        locale={ptBr}
        timeZone={perfil.fuso}
        initialView="timeGridWeek"
        allDaySlot={false}
        nowIndicator
        height={650}
        lazyFetching={false}
        scrollTime="08:00:00"
        headerToolbar={{
          left: 'prev,next today',
          center: 'title',
          right: 'timeGridDay,timeGridWeek',
        }}
        buttonText={{ today: 'Hoje', day: 'Dia', week: 'Semana' }}
        events={eventos}
        businessHours={
          semana.data?.faixas.map((f) => ({
            daysOfWeek: [f.diaSemana % 7],
            startTime: f.horaInicio,
            endTime: f.horaFim.startsWith('00:00') ? '24:00' : f.horaFim,
          })) ?? []
        }
        eventClick={({ event }) => {
          concluir.reset();
          selecionar(event.extendedProps.evento as Evento);
        }}
      />
      <Dialog open={!!detalhe} onClose={() => selecionar(null)}>
        {detalhe && (
          <>
            <DialogTitle>{detalhe.titulo}</DialogTitle>
            <DialogContent>
              {detalhe.cliente && <p>Cliente: {detalhe.cliente}</p>}
              <p>
                {formato.format(new Date(detalhe.inicio))} até{' '}
                {formato.format(new Date(detalhe.fim))}
              </p>
              <p>
                {detalhe.tipo === 'BLOQUEIO'
                  ? 'Bloqueio'
                  : detalhe.status === 'CONCLUIDO'
                    ? 'Concluído'
                    : 'Reservado'}
              </p>
              {concluir.isError && (
                <Alert severity="error">{errorMessage(concluir.error)}</Alert>
              )}
            </DialogContent>
            <DialogActions>
              <Button onClick={() => selecionar(null)}>Fechar</Button>
              {detalhe.status === 'CONFIRMADO' &&
                new Date(detalhe.fim) <= new Date() && (
                  <Button
                    disabled={concluir.isPending}
                    onClick={() =>
                      concluir.mutate({
                        method: 'patch',
                        url: '/agendamentos/' + detalhe.id + '/concluir',
                      })
                    }
                  >
                    Concluir atendimento
                  </Button>
                )}
            </DialogActions>
          </>
        )}
      </Dialog>
    </>
  );
}

function AgendaDoPerfil() {
  const perfil = useRecurso<Perfil>(meu);
  return (
    <section className="agenda-profissional">
      <h1>Minha agenda</h1>
      {perfil.isPending ? (
        <p>Carregando agenda…</p>
      ) : perfil.isError ? (
        <Alert
          severity="error"
          action={
            <Button onClick={() => perfil.refetch()}>Tentar novamente</Button>
          }
        >
          {errorMessage(perfil.error)}
        </Alert>
      ) : perfil.data ? (
        <Calendario perfil={perfil.data} />
      ) : (
        <Link to="/gestao">Publicar perfil para abrir a agenda</Link>
      )}
    </section>
  );
}

export default function Agenda() {
  return useOutletContext<Account>().perfil === 'PROFISSIONAL' ? (
    <AgendaDoPerfil />
  ) : (
    <Navigate to="/conta" replace />
  );
}
