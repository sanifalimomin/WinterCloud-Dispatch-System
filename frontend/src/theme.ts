import { createTheme } from "@mui/material/styles";

export const theme = createTheme({
  palette: {
    mode: "dark",
    primary: {
      main: "#1976d2"
    },
    secondary: {
      main: "#00bcd4"
    },
    background: {
      default: "#0b1120",
      paper: "#0f172a"
    },
    text: {
      primary: "#e5e7eb",
      secondary: "#9ca3af"
    }
  },
  typography: {
    fontFamily: [
      "system-ui",
      "-apple-system",
      "BlinkMacSystemFont",
      '"Segoe UI"',
      "Roboto",
      '"Helvetica Neue"',
      "Arial",
      "sans-serif"
    ].join(","),
    h1: { fontWeight: 700 },
    h2: { fontWeight: 600 },
    h3: { fontWeight: 600 }
  },
  components: {
    MuiPaper: {
      styleOverrides: {
        root: {
          borderRadius: 16
        }
      }
    },
    MuiButton: {
      styleOverrides: {
        root: {
          borderRadius: 999
        }
      }
    },
    MuiTextField: {
      styleOverrides: {
        root: {
          "& .MuiInputBase-input": {
            color: "#ffffff"
          },
          "& .MuiInputLabel-root": {
            color: "#94a3b8"
          },
          "& .MuiInputLabel-root.Mui-focused": {
            color: "#00bcd4"
          },
          "& .MuiOutlinedInput-root": {
            "& fieldset": {
              borderColor: "#475569"
            },
            "&:hover fieldset": {
              borderColor: "#64748b"
            },
            "&.Mui-focused fieldset": {
              borderColor: "#00bcd4"
            }
          }
        }
      }
    }
  }
});

