import { Injectable } from '@angular/core';
import { HttpClient } from '@angular/common/http';
import { Observable } from 'rxjs';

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
  private API_URL = 'http://localhost:8080/api/incidencias';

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

  resolver(id: number): Observable<any> {
    return this.http.put(`${this.API_URL}/${id}/resolver`, {});
  }
}
