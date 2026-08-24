import { Injectable } from '@angular/core';
import { HttpClient } from '@angular/common/http';
import { Observable } from 'rxjs';

@Injectable({
  providedIn: 'root'
})
export class ReporteService {
  private API_URL = 'http://localhost:8080/api/reportes';

  constructor(private http: HttpClient) {}

  getTareoMensual(year: number, month: number): Observable<any[]> {
    return this.http.get<any[]>(`${this.API_URL}/tareo?year=${year}&month=${month}`);
  }

  getExportUrl(year: number, month: number): string {
    return `${this.API_URL}/exportar/csv?year=${year}&month=${month}`;
  }
}
