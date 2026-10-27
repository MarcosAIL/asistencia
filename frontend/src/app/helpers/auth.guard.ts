import { inject } from '@angular/core';
import { CanActivateFn, Router } from '@angular/router';
import { AuthService } from '../services/auth.service';

// Rutas operativas que el SUPERVISOR usa por defecto (coinciden con los @PreAuthorize del backend)
const RUTAS_SUPERVISOR = [
  '/dashboard/personal',
  '/dashboard/turnos',
  '/dashboard/asignacion-turnos',
  '/dashboard/qr-kiosco',
  '/dashboard/incidencias',
  '/dashboard/asistencias-manuales',
  '/dashboard/reportes'
];

export const authGuard: CanActivateFn = (route, state) => {
  const authService = inject(AuthService);
  const router = inject(Router);

  if (!authService.isLoggedIn()) {
    return router.parseUrl('/login');
  }

  const user = authService.getUser();
  const attemptedUrl = state.url.split('?')[0];

  // Todos los usuarios autenticados pueden marcar asistencia
  if (attemptedUrl === '/marcacion') {
    return true;
  }

  // Operarios y volantes no usan el panel administrativo: van directo a la marcación
  if (authService.esPersonalOperativo()) {
    return router.parseUrl('/marcacion');
  }

  if (attemptedUrl === '/dashboard/home' || attemptedUrl === '/dashboard') {
    return true;
  }

  if (authService.hasRole('ROLE_ADMIN')) {
    return true;
  }

  if (authService.hasRole('ROLE_SUPERVISOR') && RUTAS_SUPERVISOR.some(url => attemptedUrl.startsWith(url))) {
    return true;
  }

  // Accesos adicionales otorgados mediante privilegios del rol
  if (user && Array.isArray(user.urls) && user.urls.some((url: string) => attemptedUrl.startsWith(url))) {
    return true;
  }

  // Si está logueado pero no tiene acceso a esa ruta, lo mandamos al home
  return router.parseUrl('/dashboard/home');
};
