import { inject } from '@angular/core';
import { CanActivateFn, Router } from '@angular/router';
import { AuthService } from '../services/auth.service';

export const authGuard: CanActivateFn = (route, state) => {
  const authService = inject(AuthService);
  const router = inject(Router);

  if (authService.isLoggedIn()) {
    const user = authService.getUser();
    
    const attemptedUrl = state.url.split('?')[0];

    // Todos los usuarios logueados pueden ver el home
    if (attemptedUrl === '/dashboard/home' || attemptedUrl === '/dashboard') {
      return true;
    }

    // Administradores absolutos (opcional, por si queremos que el ADMIN pase todo)
    if (user.roles && user.roles.includes('ROLE_ADMIN')) {
      return true;
    }

    // Verificar si la URL intentada está dentro de las URLs permitidas por los privilegios
    if (user && user.urls && Array.isArray(user.urls)) {
      const hasAccess = user.urls.some((url: string) => attemptedUrl.startsWith(url));
      
      if (hasAccess) {
        return true;
      }
    }

    // Si está logueado pero no tiene acceso a esa ruta, lo mandamos al home
    return router.parseUrl('/dashboard/home');
  }

  // Si no está logueado, al login
  return router.parseUrl('/login');
};
