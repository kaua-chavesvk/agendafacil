import { useState } from 'react';
import { Alert, Button, Box, Stack } from '@mui/material';
import { Link } from 'react-router-dom';
import axios from 'axios';
import { useRecurso } from '../profissionais/catalogo';

type Dados = {
  mes: string;
  fuso: string;
  abertos: number;
  concluidos: number;
  cancelados: number;
  semPreco: number;
  valorAberto: number;
  recebido: number;
  valorConcluido: number;
};
const moeda = new Intl.NumberFormat('pt-BR', {
  style: 'currency',
  currency: 'BRL',
});

function Financeiro({ d }: { d: Dados }) {
  const saldo =
    (Math.round(d.valorConcluido * 100) - Math.round(d.recebido * 100)) / 100;
  const percentual = d.valorConcluido
    ? (100 * d.recebido) / d.valorConcluido
    : 0;
  function baixar() {
    const decimal = (n: number) => n.toFixed(2).replace('.', ',');
    const linhas = [
      [
        'Mês do atendimento',
        'Fuso',
        'Concluídos',
        'Recebido (R$)',
        'A receber (R$)',
        'Em aberto',
        'Valor em aberto (R$)',
        'Cancelados',
        'Sem preço',
      ],
      [
        d.mes,
        d.fuso,
        d.concluidos,
        decimal(d.recebido),
        decimal(saldo),
        d.abertos,
        decimal(d.valorAberto),
        d.cancelados,
        d.semPreco,
      ],
    ];
    const arquivo = new Blob(
      ['\ufeff' + linhas.map((l) => l.join(';')).join('\r\n')],
      { type: 'text/csv;charset=utf-8' },
    );
    const link = document.createElement('a');
    link.href = URL.createObjectURL(arquivo);
    link.download = 'agenda-' + d.mes + '.csv';
    link.click();
    setTimeout(() => URL.revokeObjectURL(link.href), 10000);
  }
  return (
    <Box sx={{ my: 2 }}>
      <strong>Pagamentos de serviços concluídos</strong>
      <div
        style={{ display: 'flex', flexWrap: 'wrap', gap: 16, marginTop: 12 }}
      >
        <div
          style={{
            flex: '1 1 150px',
            background: '#d9f1e2',
            color: '#20503a',
            padding: 16,
            borderRadius: 12,
          }}
        >
          Recebido
          <br />
          <strong style={{ fontSize: '1.35rem' }}>
            {moeda.format(d.recebido)}
          </strong>
        </div>
        <div
          style={{
            flex: '1 1 150px',
            background: '#f6e2ce',
            color: '#62371b',
            padding: 16,
            borderRadius: 12,
          }}
        >
          A receber
          <br />
          <strong style={{ fontSize: '1.35rem' }}>{moeda.format(saldo)}</strong>
        </div>
      </div>
      <Box
        sx={{
          my: 1,
          height: 14,
          borderRadius: 3,
          overflow: 'hidden',
          background: '#e9cdb6',
        }}
        aria-hidden="true"
      >
        <Box
          sx={{
            height: '100%',
            width: percentual + '%',
            background: '#216951',
          }}
        />
      </Box>
      <div>
        {d.valorConcluido > 0
          ? percentual.toLocaleString('pt-BR', { maximumFractionDigits: 1 }) +
            '% do valor concluído já recebido'
          : 'Sem valores concluídos neste mês.'}
      </div>
      <small>Registre o pagamento em Minhas reservas → Histórico.</small>
      <div>
        <Button onClick={baixar}>Baixar resumo mensal (CSV)</Button>
      </div>
    </Box>
  );
}
export function Indicadores() {
  const [mes, setMes] = useState('');
  const consulta = useRecurso<Dados>(
    '/profissionais/me/indicadores' + (mes ? '?mes=' + mes : ''),
  );
  const dados = consulta.data;
  if (consulta.isPending) return <p role="status">Consultando indicadores…</p>;
  if (
    axios.isAxiosError(consulta.error) &&
    consulta.error.response?.data?.codigo === 'SEM_PERFIL'
  )
    return (
      <p>
        <Link to="/gestao">Cadastre seu perfil</Link> para acompanhar os
        indicadores mensais.
      </p>
    );
  if (!dados)
    return (
      <Alert
        severity="warning"
        action={
          <Button onClick={() => consulta.refetch()}>Tentar novamente</Button>
        }
      >
        Indicadores indisponíveis.
      </Alert>
    );
  const data = new Date(dados.mes + '-01T00:00:00Z');
  function mudar(delta: number) {
    const d = new Date(data);
    d.setUTCMonth(d.getUTCMonth() + delta);
    setMes(d.toISOString().slice(0, 7));
  }
  return (
    <section className="resumo-agenda" aria-label="Indicadores mensais">
      <div className="resumo-topo">
        <h2>Resumo mensal</h2>
        <Button onClick={() => setMes('')} disabled={!mes}>
          Mês atual
        </Button>
      </div>
      <Stack direction="row" alignItems="center" justifyContent="space-between">
        <Button
          aria-label="Mês anterior"
          disabled={dados.mes === '1900-01'}
          onClick={() => mudar(-1)}
        >
          ←
        </Button>
        <strong aria-live="polite">
          {data.toLocaleDateString('pt-BR', {
            month: 'long',
            year: 'numeric',
            timeZone: 'UTC',
          })}
        </strong>
        <Button
          aria-label="Próximo mês"
          disabled={dados.mes === '9999-12'}
          onClick={() => mudar(1)}
        >
          →
        </Button>
      </Stack>
      <Box
        sx={{
          display: 'grid',
          gridTemplateColumns: 'repeat(auto-fit,minmax(min(100%,155px),1fr))',
          gap: 1,
          my: 2,
        }}
      >
        {[
          ['Concluídos', dados.concluidos, moeda.format(dados.valorConcluido)],
          ['Em aberto', dados.abertos, moeda.format(dados.valorAberto)],
          ['Cancelados', dados.cancelados, 'Fora dos totais'],
        ].map(([nome, total, valor]) => (
          <Box
            key={nome}
            sx={{
              background: '#fffdfb',
              p: 2,
              borderRadius: 2,
              overflowWrap: 'anywhere',
            }}
          >
            <div>
              {nome} ({total})
            </div>
            <strong>{valor}</strong>
          </Box>
        ))}
      </Box>
      <Financeiro d={dados} />
      {dados.semPreco > 0 && (
        <Alert severity="info">
          Reservas sem preço registrado ficam fora da soma. Quantidade:{' '}
          {dados.semPreco}.
        </Alert>
      )}
      <small>
        Recebimentos registrados manualmente. Em aberto inclui reservas
        pendentes e confirmadas. Mês de início no fuso {dados.fuso}.
      </small>
    </section>
  );
}
