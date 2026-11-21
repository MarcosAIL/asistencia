import { Injectable } from '@angular/core';
import { HttpClient } from '@angular/common/http';
import { Observable } from 'rxjs';
import { environment } from '../../environments/environment';

export interface Incidencia {
  id: number;
  usuario: {
    id: number;
    nombres: string;
    apellidos: string;
    dni: string;
  };
  fechaReporte: string;
  tipo: string;
  descripcion: string;
  urlEvidencia?: string;
  resuelta: boolean;
}

export interface IncidenciaResumen {
  totalPendientes: number;
  ultimas: Incidencia[];
}

@Injectable({
  providedIn: 'root'
})
export class IncidenciaService {
  private API_URL = `${environment.apiUrl}/incidencias`;

  constructor(private http: HttpClient) {}

  getAll(): Observable<Incidencia[]> {
    return this.http.get<Incidencia[]>(this.API_URL);
  }

  getPendientes(): Observable<Incidencia[]> {
    return this.http.get<Incidencia[]>(`${this.API_URL}/pendientes`);
  }

  getResumen(): Observable<IncidenciaResumen> {
    return this.http.get<IncidenciaResumen>(`${this.API_URL}/resumen`);
  }

  resolver(id: number): Observable<{ message: string }> {
    return this.http.put<{ message: string }>(`${this.API_URL}/${id}/resolver`, {});
  }
}
