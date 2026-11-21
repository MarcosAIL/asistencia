import { Injectable } from '@angular/core';
import { HttpClient } from '@angular/common/http';
import { Observable } from 'rxjs';
import { environment } from '../../environments/environment';
import { ReporteDiario, ReporteTareo } from '../models/dominio';

export type FormatoExportacion = 'csv' | 'excel' | 'pdf';

@Injectable({
  providedIn: 'root'
})
export class ReporteService {
  private API_URL = `${environment.apiUrl}/reportes`;

  constructor(private http: HttpClient) {}

  private filtros(sedeId?: number | null, areaId?: number | null, usuarioId?: number | null): string {
    let params = '';
    if (sedeId) params += `&sedeId=${sedeId}`;
    if (areaId) params += `&areaId=${areaId}`;
    if (usuarioId) params += `&usuarioId=${usuarioId}`;
    return params;
  }

  getTareoMensual(year: number, month: number, sedeId?: number | null, areaId?: number | null, usuarioId?: number | null): Observable<ReporteTareo[]> {
    return this.http.get<ReporteTareo[]>(`${this.API_URL}/tareo?year=${year}&month=${month}${this.filtros(sedeId, areaId, usuarioId)}`);
  }

  // RF21: tareo mensual en CSV, Excel (.xlsx) o PDF
  exportarTareo(formato: FormatoExportacion, year: number, month: number, sedeId?: number | null, areaId?: number | null, usuarioId?: number | null): Observable<Blob> {
    return this.http.get(`${this.API_URL}/exportar/${formato}?year=${year}&month=${month}${this.filtros(sedeId, areaId, usuarioId)}`, {
      responseType: 'blob'
    });
  }

  // Formato tareo de RR. HH. (grilla por días, hojas PLANILLA y RH)
  exportarFormatoTareo(year: number, month: number, sedeId?: number | null, areaId?: number | null, usuarioId?: number | null): Observable<Blob> {
    return this.http.get(`${this.API_URL}/exportar/formato-tareo?year=${year}&month=${month}${this.filtros(sedeId, areaId, usuarioId)}`, {
      responseType: 'blob'
    });
  }

  guardarObservacionTareo(usuarioId: number, year: number, month: number, observacion: string): Observable<string> {
    return this.http.put(`${this.API_URL}/tareo/observacion`, { usuarioId, year, month, observacion }, { responseType: 'text' });
  }

  // RF20: reporte diario de asistencia
  getReporteDiario(fecha: string, sedeId?: number | null, areaId?: number | null): Observable<ReporteDiario[]> {
    return this.http.get<ReporteDiario[]>(`${this.API_URL}/diario?fecha=${fecha}${this.filtros(sedeId, areaId)}`);
  }

  exportarDiario(formato: 'excel' | 'pdf', fecha: string, sedeId?: number | null, areaId?: number | null): Observable<Blob> {
    return this.http.get(`${this.API_URL}/diario/exportar/${formato}?fecha=${fecha}${this.filtros(sedeId, areaId)}`, {
      responseType: 'blob'
    });
  }
}
