import { Injectable } from '@angular/core';
import { HttpClient } from '@angular/common/http';
import { Observable } from 'rxjs';
import { AsignacionTurno } from '../models/dominio';
import { environment } from '../../environments/environment';

export interface AsignacionRequest {
  usuarioId: number | null;
  turnoId: number | null;
  fecha: string;
  sedeOverrideId?: number | null;
  areaOverrideId?: number | null;
  justificacion?: string;
}

export interface PlanificacionMasivaRequest {
  areaId: number | null;
  turnoId: number | null;
  fechaInicio: string;
  fechaFin: string;
  usuarioIds?: number[];
  omitirDiasDescanso?: boolean;
  justificacion?: string;
  plantillaId?: number | null;
}

const API_URL = `${environment.apiUrl}/asignaciones`;

@Injectable({
  providedIn: 'root'
})
export class AsignacionTurnoService {
  constructor(private http: HttpClient) {}

  getAll(): Observable<AsignacionTurno[]> {
    return this.http.get<AsignacionTurno[]>(API_URL);
  }

  getByUsuario(usuarioId: number): Observable<AsignacionTurno[]> {
    return this.http.get<AsignacionTurno[]>(`${API_URL}/usuario/${usuarioId}`);
  }

  create(data: AsignacionRequest): Observable<string> {
    return this.http.post(API_URL, data, { responseType: 'text' });
  }

  update(id: number, data: AsignacionRequest): Observable<string> {
    return this.http.put(`${API_URL}/${id}`, data, { responseType: 'text' });
  }

  getVolantes(): Observable<AsignacionTurno[]> {
    return this.http.get<AsignacionTurno[]>(`${API_URL}/volantes`);
  }

  planificarMasiva(data: PlanificacionMasivaRequest): Observable<string> {
    return this.http.post(`${API_URL}/masiva`, data, { responseType: 'text' });
  }

  delete(id: number): Observable<string> {
    return this.http.delete(`${API_URL}/${id}`, { responseType: 'text' });
  }
}
