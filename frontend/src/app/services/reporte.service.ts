import { Injectable } from '@angular/core';
import { HttpClient } from '@angular/common/http';
import { Observable } from 'rxjs';

@Injectable({
  providedIn: 'root'
})
export class ReporteService {
  private API_URL = 'http://localhost:8080/api/reportes';

  constructor(private http: HttpClient) {}

  getTareoMensual(year: number, month: number, sedeId?: number | null, areaId?: number | null, usuarioId?: number | null): Observable<any[]> {
    let url = `${this.API_URL}/tareo?year=${year}&month=${month}`;
    if (sedeId) url += `&sedeId=${sedeId}`;
    if (areaId) url += `&areaId=${areaId}`;
    if (usuarioId) url += `&usuarioId=${usuarioId}`;
    return this.http.get<any[]>(url);
  }

  exportarCSV(year: number, month: number, sedeId?: number | null, areaId?: number | null, usuarioId?: number | null): Observable<Blob> {
    let url = `${this.API_URL}/exportar/csv?year=${year}&month=${month}`;
    if (sedeId) url += `&sedeId=${sedeId}`;
    if (areaId) url += `&areaId=${areaId}`;
    if (usuarioId) url += `&usuarioId=${usuarioId}`;
    return this.http.get(url, {
      responseType: 'blob'
    });
  }
}
