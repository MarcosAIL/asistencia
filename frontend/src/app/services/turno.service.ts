import { Injectable } from '@angular/core';
import { HttpClient } from '@angular/common/http';
import { Observable } from 'rxjs';
import { Turno } from '../models/dominio';
import { environment } from '../../environments/environment';

export interface TurnoRequest {
  nombre: string;
  horaInicio: string;
  horaFin: string;
  esNocturno: boolean;
}

const API_URL = `${environment.apiUrl}/turnos`;

@Injectable({
  providedIn: 'root'
})
export class TurnoService {
  constructor(private http: HttpClient) {}

  getAll(): Observable<Turno[]> {
    return this.http.get<Turno[]>(API_URL);
  }

  create(data: TurnoRequest): Observable<string> {
    return this.http.post(API_URL, data, { responseType: 'text' });
  }

  update(id: number, data: TurnoRequest): Observable<string> {
    return this.http.put(`${API_URL}/${id}`, data, { responseType: 'text' });
  }

  delete(id: number): Observable<string> {
    return this.http.delete(`${API_URL}/${id}`, { responseType: 'text' });
  }
}
