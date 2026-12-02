import { createTheme } from '@mui/material';

export const theme = createTheme({
  palette: {
    primary: { main: '#633a52' },
    text: { primary: '#2e2029', secondary: '#645560' },
    background: { default: '#fff8f3', paper: '#fffdfb' },
  },
  shape: { borderRadius: 10 },
  typography: {
    fontFamily: 'Inter, "Segoe UI", system-ui, sans-serif',
    button: { textTransform: 'none', fontWeight: 700 },
  },
  components: {
    MuiTextField: { defaultProps: { fullWidth: true, size: 'small' } },
    MuiButton: { defaultProps: { disableElevation: true } },
  },
});
