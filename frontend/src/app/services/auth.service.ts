import { Injectable } from '@angular/core';
import { HttpClient, HttpHeaders } from '@angular/common/http';
import { BehaviorSubject, Observable, tap } from 'rxjs';
import { JwtResponse } from '../models/usuario.model';
import { UsuarioSesion } from '../models/dominio';
import { environment } from '../../environments/environment';

const AUTH_API = `${environment.apiUrl}/auth/`;
const USER_KEY = 'auth-user';
const httpOptions = {
  headers: new HttpHeaders({ 'Content-Type': 'application/json' })
};

// Dentro del APK (Capacitor) el celular es personal: la sesión se recuerda sin importar el rol
type VentanaCapacitor = Window & { Capacitor?: { isNativePlatform?: () => boolean } };
export function esAppNativa(): boolean {
  return !!(window as VentanaCapacitor).Capacitor?.isNativePlatform?.();
}

// El operario marca desde su propio celular, a veces sin señal: su sesión se guarda en el celular
// (localStorage) para que la app abra sin internet aunque la haya cerrado. Administradores y
// supervisores usan PCs compartidas: en el navegador su sesión termina al cerrarlo (sessionStorage),
// pero en el APK también se guarda en el celular.
function recordarSesion(user: UsuarioSesion | null): boolean {
  return esAppNativa() || esRolOperativo(user);
}

function esRolOperativo(user: UsuarioSesion | null): boolean {
  const roles: string[] = Array.isArray(user?.roles) ? user.roles : [];
  return !roles.includes('ROLE_ADMIN') && !roles.includes('ROLE_SUPERVISOR');
}

function leer(almacen: () => Storage): string | null {
  try {
    return almacen().getItem(USER_KEY);
  } catch {
    return null;
  }
}

function quitar(almacen: () => Storage): void {
  try {
    almacen().removeItem(USER_KEY);
  } catch {
    // Sin almacenamiento disponible: no hay nada que borrar
  }
}

@Injectable({
  providedIn: 'root'
})
export class AuthService {
  // Abre el modal de cambio de contraseña: 'obligatorio' en el primer ingreso, 'voluntario' desde el menú
  readonly cambioPassword$ = new BehaviorSubject<'obligatorio' | 'voluntario' | null>(null);

  constructor(private http: HttpClient) {
    if (this.getUser()?.debeCambiarPassword) this.cambioPassword$.next('obligatorio');
  }

  login(username: string, password: string): Observable<JwtResponse> {
    return this.http.post<JwtResponse>(
      AUTH_API + 'login',
      { username, password, recordar: esAppNativa() },
      httpOptions
    );
  }

  // El cambio cierra las demás sesiones; el servidor entrega un token nuevo para seguir en este equipo
  cambiarPassword(passwordActual: string, passwordNueva: string): Observable<{ message: string; token: string }> {
    return this.http.post<{ message: string; token: string }>(AUTH_API + 'cambiar-password', { passwordActual, passwordNueva }, httpOptions)
      .pipe(tap((res) => {
        const user = this.getUser();
        if (user) this.guardar({ ...user, token: res.token || user.token, debeCambiarPassword: false });
        this.cambioPassword$.next(null);
      }));
  }

  abrirCambioPassword(): void {
    if (this.cambioPassword$.value !== 'obligatorio') this.cambioPassword$.next('voluntario');
  }

  logout(): void {
    quitar(() => window.sessionStorage);
    quitar(() => window.localStorage);
    this.cambioPassword$.next(null);
  }

  public saveUser(user: UsuarioSesion): void {
    this.logout();
    this.guardar(user);
    if (user.debeCambiarPassword) this.cambioPassword$.next('obligatorio');
  }

  private guardar(user: UsuarioSesion): void {
    quitar(() => window.sessionStorage);
    quitar(() => window.localStorage);
    const almacen = recordarSesion(user) ? window.localStorage : window.sessionStorage;
    almacen.setItem(USER_KEY, JSON.stringify(user));
  }

  public getUser(): UsuarioSesion | null {
    const user = leer(() => window.sessionStorage) ?? leer(() => window.localStorage);
    if (user) {
      return JSON.parse(user);
    }
    return null;
  }

  public isLoggedIn(): boolean {
    return this.getUser() !== null;
  }

  public hasRole(role: string): boolean {
    const user = this.getUser();
    return !!user && Array.isArray(user.roles) && user.roles.includes(role);
  }

  // Operario o volante sin rol administrativo: solo usa la pantalla de marcación
  public esPersonalOperativo(): boolean {
    return !this.hasRole('ROLE_ADMIN') && !this.hasRole('ROLE_SUPERVISOR');
  }

  // Pantalla inicial según el rol
  public rutaInicio(): string {
    return this.esPersonalOperativo() ? '/marcacion' : '/dashboard';
  }
}
