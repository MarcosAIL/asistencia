import { Injectable } from '@angular/core';
import { HttpClient } from '@angular/common/http';
import { Observable } from 'rxjs';
import { environment } from '../../environments/environment';

const API_URL = `${environment.apiUrl}/turnos`;

@Injectable({
  providedIn: 'root'
})
export class TurnoService {
  constructor(private http: HttpClient) {}

  getAll(): Observable<any> {
    return this.http.get(API_URL);
  }

  create(data: any): Observable<any> {
    return this.http.post(API_URL, data, { responseType: 'text' });
  }

  update(id: number, data: any): Observable<any> {
    return this.http.put(`${API_URL}/${id}`, data, { responseType: 'text' });
  }

  delete(id: number): Observable<any> {
    return this.http.delete(`${API_URL}/${id}`, { responseType: 'text' });
  }
}
