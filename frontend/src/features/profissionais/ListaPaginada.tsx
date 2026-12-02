import { Alert, Button, CircularProgress } from '@mui/material';
import { useEffect, useState, type ReactNode } from 'react';
import { errorMessage } from '../../api/http';
import { useRecurso, type Pagina } from './catalogo';

type Props<T> = { path: string; vazio: string; render: (item: T) => ReactNode };

export function ListaPaginada<T extends { id: number }>({
  path,
  vazio,
  render,
}: Props<T>) {
  const [page, setPage] = useState(0);
  const lista = useRecurso<Pagina<T>>(`${path}?page=${page}&size=10`);
  const paginas = lista.data?.totalPages;
  useEffect(() => {
    if (paginas !== undefined && page > 0 && page >= paginas)
      setPage(Math.max(0, paginas - 1));
  }, [page, paginas]);
  if (lista.isPending)
    return <CircularProgress size={22} aria-label="Carregando lista" />;
  if (lista.isError || !lista.data)
    return (
      <Alert
        severity="error"
        action={
          <Button onClick={() => lista.refetch()}>Tentar novamente</Button>
        }
      >
        {errorMessage(lista.error)}
      </Alert>
    );
  const { content, totalPages } = lista.data;
  if (page > 0 && page >= totalPages) {
    return null;
  }
  return (
    <>
      {content.length ? (
        <ul className="catalog-list">
          {content.map((item) => (
            <li key={item.id}>{render(item)}</li>
          ))}
        </ul>
      ) : (
        <p>{vazio}</p>
      )}
      {(totalPages > 1 || page > 0) && (
        <div className="catalog-actions" aria-label="Paginação">
          <Button
            disabled={page === 0}
            onClick={() =>
              setPage(Math.min(page - 1, Math.max(0, totalPages - 1)))
            }
          >
            Anterior
          </Button>
          <span>Página {page + 1}</span>
          <Button
            disabled={page + 1 >= totalPages}
            onClick={() => setPage(page + 1)}
          >
            Próxima
          </Button>
        </div>
      )}
    </>
  );
}
