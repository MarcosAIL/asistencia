import { Injectable } from '@angular/core';
import { HttpClient } from '@angular/common/http';
import { Observable } from 'rxjs';
import { environment } from '../../environments/environment';
import { Feriado } from '../models/dominio';

@Injectable({ providedIn: 'root' })
export class FeriadoService {
  private readonly API_URL = `${environment.apiUrl}/feriados`;

  constructor(private http: HttpClient) {}

  delAnio(anio: number): Observable<Feriado[]> {
    return this.http.get<Feriado[]>(`${this.API_URL}?anio=${anio}`);
  }

  crear(fecha: string, descripcion: string): Observable<Feriado> {
    return this.http.post<Feriado>(this.API_URL, { fecha, descripcion });
  }

  /** Agrega los feriados nacionales del Perú que falten en el año. */
  cargarNacionales(anio: number): Observable<string> {
    return this.http.post(`${this.API_URL}/nacionales?anio=${anio}`, null, { responseType: 'text' });
  }

  eliminar(id: number): Observable<void> {
    return this.http.delete<void>(`${this.API_URL}/${id}`);
  }
}
