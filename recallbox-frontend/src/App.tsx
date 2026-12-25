import { BrowserRouter } from 'react-router-dom';
import { AuthProvider } from '@/contexts/AuthContext';
import { FavoritesProvider } from '@/contexts/FavoritesContext';
import { ThemeProvider } from '@/contexts/ThemeContext';
import { ToastProvider } from '@/contexts/ToastContext';
import { AppRoutes } from '@/routes/AppRoutes';

export default function App() {
  return (
    <ThemeProvider><ToastProvider><BrowserRouter><AuthProvider><FavoritesProvider><AppRoutes /></FavoritesProvider></AuthProvider></BrowserRouter></ToastProvider></ThemeProvider>
  );
}
