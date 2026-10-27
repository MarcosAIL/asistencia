import { Injectable } from '@angular/core';
import { HttpClient } from '@angular/common/http';
import { Observable } from 'rxjs';
import { environment } from '../../environments/environment';

@Injectable({
  providedIn: 'root'
})
export class AsistenciaService {
  private API_URL = `${environment.apiUrl}/asistencias`;

  constructor(private http: HttpClient) {}

  getAll(): Observable<any[]> {
    return this.http.get<any[]>(this.API_URL);
  }

  createManual(data: any): Observable<any> {
    return this.http.post(this.API_URL, data, { responseType: 'text' });
  }

  updateManual(id: number, data: any): Observable<any> {
    return this.http.put(`${this.API_URL}/${id}`, data, { responseType: 'text' });
  }

  getAuditoria(): Observable<any[]> {
    return this.http.get<any[]>(`${this.API_URL}/auditoria`);
  }

  getAuditoriaByAsistencia(id: number): Observable<any[]> {
    return this.http.get<any[]>(`${this.API_URL}/${id}/auditoria`);
  }
}
