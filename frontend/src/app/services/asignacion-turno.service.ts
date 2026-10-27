import { Injectable } from '@angular/core';
import { HttpClient } from '@angular/common/http';
import { Observable } from 'rxjs';
import { environment } from '../../environments/environment';

const API_URL = `${environment.apiUrl}/asignaciones`;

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

  update(id: number, data: any): Observable<any> {
    return this.http.put(`${API_URL}/${id}`, data, { responseType: 'text' });
  }

  getVolantes(): Observable<any[]> {
    return this.http.get<any[]>(`${API_URL}/volantes`);
  }

  planificarMasiva(data: any): Observable<any> {
    return this.http.post(`${API_URL}/masiva`, data, { responseType: 'text' });
  }

  delete(id: number): Observable<any> {
    return this.http.delete(`${API_URL}/${id}`, { responseType: 'text' });
  }
}
