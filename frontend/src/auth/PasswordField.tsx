import { useState } from 'react';
import {
  Button,
  InputAdornment,
  TextField,
  type TextFieldProps,
} from '@mui/material';

export function PasswordField(props: TextFieldProps) {
  const [visible, setVisible] = useState(false);
  return (
    <TextField
      {...props}
      type={visible ? 'text' : 'password'}
      slotProps={{
        input: {
          endAdornment: (
            <InputAdornment position="end">
              <Button
                size="small"
                type="button"
                aria-label={visible ? 'Ocultar senha' : 'Mostrar senha'}
                aria-pressed={visible}
                onClick={() => setVisible(!visible)}
              >
                {visible ? 'Ocultar' : 'Mostrar'}
              </Button>
            </InputAdornment>
          ),
        },
      }}
    />
  );
}
