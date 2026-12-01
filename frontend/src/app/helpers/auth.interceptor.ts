import { Injectable } from '@angular/core';
import { HttpRequest, HttpHandler, HttpEvent, HttpInterceptor, HttpErrorResponse, HTTP_INTERCEPTORS, HttpContextToken } from '@angular/common/http';
import { Router } from '@angular/router';
import { Observable, catchError, throwError } from 'rxjs';
import { AuthService } from '../services/auth.service';

const TOKEN_HEADER_KEY = 'Authorization';

// Peticiones que no deben cerrar la sesión ante un 401 (envío automático de marcaciones sin conexión):
// el operario podría perder la señal enseguida y quedarse sin poder marcar ni volver a iniciar sesión.
export const SIN_CIERRE_DE_SESION = new HttpContextToken<boolean>(() => false);

@Injectable()
export class AuthInterceptor implements HttpInterceptor {
  constructor(private authService: AuthService, private router: Router) {}

  intercept(request: HttpRequest<unknown>, next: HttpHandler): Observable<HttpEvent<unknown>> {
    let authReq = request;
    const token = this.authService.getUser()?.token;
    if (token != null) {
      authReq = request.clone({ headers: request.headers.set(TOKEN_HEADER_KEY, 'Bearer ' + token) });
    }
    return next.handle(authReq).pipe(
      catchError((error: HttpErrorResponse) => {
        // Sesión expirada o usuario desactivado: se cierra la sesión y se vuelve al login
        if (error.status === 401 && !request.url.includes('/auth/login') && !request.context.get(SIN_CIERRE_DE_SESION)) {
          this.authService.logout();
          this.router.navigate(['/login']);
        }
        // Contraseña inicial sin cambiar (o reasignada por el admin): el servidor solo permite cambiarla
        if (error.status === 403 && error.error?.codigo === 'CAMBIO_PASSWORD') {
          this.authService.cambioPassword$.next('obligatorio');
        }
        return throwError(() => error);
      })
    );
  }
}

export const authInterceptorProviders = [
  { provide: HTTP_INTERCEPTORS, useClass: AuthInterceptor, multi: true }
];
