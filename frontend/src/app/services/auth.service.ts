import { Injectable } from '@angular/core';
import { HttpClient, HttpHeaders } from '@angular/common/http';
import { Observable } from 'rxjs';
import { JwtResponse } from '../models/usuario.model';
import { UsuarioSesion } from '../models/dominio';
import { environment } from '../../environments/environment';

const AUTH_API = `${environment.apiUrl}/auth/`;
const USER_KEY = 'auth-user';
const httpOptions = {
  headers: new HttpHeaders({ 'Content-Type': 'application/json' })
};

// El operario marca desde su propio celular, a veces sin señal: su sesión se guarda en el celular
// (localStorage) para que la app abra sin internet aunque la haya cerrado. Administradores y
// supervisores usan PCs compartidas: su sesión termina al cerrar el navegador (sessionStorage).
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
  constructor(private http: HttpClient) {}

  login(username: string, password: string): Observable<JwtResponse> {
    return this.http.post<JwtResponse>(
      AUTH_API + 'login',
      { username, password },
      httpOptions
    );
  }

  logout(): void {
    quitar(() => window.sessionStorage);
    quitar(() => window.localStorage);
  }

  public saveUser(user: UsuarioSesion): void {
    this.logout();
    const almacen = esRolOperativo(user) ? window.localStorage : window.sessionStorage;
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
