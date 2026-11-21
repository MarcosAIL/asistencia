import { Injectable } from '@angular/core';
import { HttpClient } from '@angular/common/http';
import { Observable } from 'rxjs';
import { environment } from '../../environments/environment';

export interface PlantillaHorario {
  id?: number;
  nombre: string;
  descripcion?: string;
  turno: {
    id: number;
    nombre?: string;
    horaInicio?: string;
    horaFin?: string;
    esNocturno?: boolean;
  };
  diasLaborables: string;
  diaDescanso: string;
  activa?: boolean;
}

export interface PlantillaHorarioRequest {
  nombre: string;
  descripcion?: string;
  turnoId: number;
  diasLaborables: string;
  diaDescanso: string;
}

@Injectable({
  providedIn: 'root'
})
export class PlantillaService {
  private API_URL = `${environment.apiUrl}/plantillas-horarios`;

  constructor(private http: HttpClient) {}

  getAll(): Observable<PlantillaHorario[]> {
    return this.http.get<PlantillaHorario[]>(this.API_URL);
  }

  getById(id: number): Observable<PlantillaHorario> {
    return this.http.get<PlantillaHorario>(`${this.API_URL}/${id}`);
  }

  create(data: PlantillaHorarioRequest): Observable<unknown> {
    return this.http.post(this.API_URL, data, { responseType: 'text' });
  }

  update(id: number, data: PlantillaHorarioRequest): Observable<unknown> {
    return this.http.put(`${this.API_URL}/${id}`, data, { responseType: 'text' });
  }

  delete(id: number): Observable<unknown> {
    return this.http.delete(`${this.API_URL}/${id}`, { responseType: 'text' });
  }
}
