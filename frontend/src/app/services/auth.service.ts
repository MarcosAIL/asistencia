import { Injectable } from '@angular/core';
import { HttpClient, HttpHeaders } from '@angular/common/http';
import { Observable } from 'rxjs';
import { JwtResponse } from '../models/usuario.model';
import { environment } from '../../environments/environment';

const AUTH_API = `${environment.apiUrl}/auth/`;
const httpOptions = {
  headers: new HttpHeaders({ 'Content-Type': 'application/json' })
};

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
    window.sessionStorage.removeItem('auth-user');
  }

  public saveUser(user: any): void {
    window.sessionStorage.removeItem('auth-user');
    window.sessionStorage.setItem('auth-user', JSON.stringify(user));
  }

  public getUser(): any {
    const user = window.sessionStorage.getItem('auth-user');
    if (user) {
      return JSON.parse(user);
    }
    return null;
  }

  public isLoggedIn(): boolean {
    const user = window.sessionStorage.getItem('auth-user');
    if (user) {
      return true;
    }
    return false;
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
