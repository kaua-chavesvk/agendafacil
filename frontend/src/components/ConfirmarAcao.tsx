import { useId, useState } from 'react';
import {
  Button,
  Dialog,
  DialogTitle,
  DialogContent,
  DialogContentText,
  DialogActions,
} from '@mui/material';

export function ConfirmarAcao({
  rotulo,
  mensagem,
  ocupado,
  executar,
}: {
  rotulo: string;
  mensagem: string;
  ocupado: boolean;
  executar: () => void;
}) {
  const [aberto, abrir] = useState(false);
  const id = useId();
  return (
    <>
      <Button color="error" disabled={ocupado} onClick={() => abrir(true)}>
        {rotulo}
      </Button>
      <Dialog
        open={aberto}
        onClose={() => abrir(false)}
        aria-labelledby={id}
        aria-describedby={id + '-texto'}
      >
        <DialogTitle id={id}>{rotulo}?</DialogTitle>
        <DialogContent>
          <DialogContentText id={id + '-texto'}>{mensagem}</DialogContentText>
        </DialogContent>
        <DialogActions>
          <Button autoFocus onClick={() => abrir(false)}>
            Voltar
          </Button>
          <Button
            color="error"
            onClick={() => {
              abrir(false);
              executar();
            }}
          >
            Confirmar
          </Button>
        </DialogActions>
      </Dialog>
    </>
  );
}
