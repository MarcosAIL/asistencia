import { Injectable } from '@angular/core';
import { HttpClient } from '@angular/common/http';
import { Observable } from 'rxjs';

const API_URL = 'http://localhost:8080/api/asignaciones';

@Injectable({
  providedIn: 'root'
})
export class AsignacionTurnoService {
  constructor(private http: HttpClient) {}

  getAll(): Observable<any> {
    return this.http.get(API_URL);
  }

  getByUsuario(usuarioId: number): Observable<any> {
    return this.http.get(`${API_URL}/usuario/${usuarioId}`);
  }

  create(data: any): Observable<any> {
    return this.http.post(API_URL, data, { responseType: 'text' });
  }

  delete(id: number): Observable<any> {
    return this.http.delete(`${API_URL}/${id}`, { responseType: 'text' });
  }
}
