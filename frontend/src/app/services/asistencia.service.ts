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

  // Devuelve { mensaje, id } para poder adjuntar el sustento PDF a continuación
  createManual(data: any): Observable<{ mensaje: string; id: number }> {
    return this.http.post<{ mensaje: string; id: number }>(this.API_URL, data);
  }

  subirSustento(id: number, archivo: File): Observable<any> {
    const datos = new FormData();
    datos.append('archivo', archivo);
    return this.http.post(`${this.API_URL}/${id}/sustento`, datos, { responseType: 'text' });
  }

  descargarSustento(id: number): Observable<Blob> {
    return this.http.get(`${this.API_URL}/${id}/sustento`, { responseType: 'blob' });
  }

  updateManual(id: number, data: any): Observable<any> {
    return this.http.put(`${this.API_URL}/${id}`, data, { responseType: 'text' });
  }

  // Vacaciones, descanso médico, licencias, etc. para un rango de fechas
  registrarAusencia(data: any): Observable<any> {
    return this.http.post(`${this.API_URL}/ausencias`, data, { responseType: 'text' });
  }

  getAuditoria(): Observable<any[]> {
    return this.http.get<any[]>(`${this.API_URL}/auditoria`);
  }

  getAuditoriaByAsistencia(id: number): Observable<any[]> {
    return this.http.get<any[]>(`${this.API_URL}/${id}/auditoria`);
  }
}
