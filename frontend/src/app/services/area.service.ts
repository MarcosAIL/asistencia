import { Injectable } from '@angular/core';
import { HttpClient } from '@angular/common/http';
import { Observable } from 'rxjs';
import { environment } from '../../environments/environment';

export interface Area {
  id: number;
  nombre: string;
  sede: {
    id: number;
    nombre?: string;
    ciudad?: string;
    provincia?: string;
  };
}

export interface AreaRequest {
  nombre: string;
  sedeId: number;
}

@Injectable({
  providedIn: 'root'
})
export class AreaService {
  private API_URL = `${environment.apiUrl}/areas`;

  constructor(private http: HttpClient) {}

  getAreas(sedeId?: number): Observable<Area[]> {
    const url = sedeId ? `${this.API_URL}?sedeId=${sedeId}` : this.API_URL;
    return this.http.get<Area[]>(url);
  }

  getArea(id: number): Observable<Area> {
    return this.http.get<Area>(`${this.API_URL}/${id}`);
  }

  createArea(area: AreaRequest): Observable<string> {
    return this.http.post(this.API_URL, area, { responseType: 'text' });
  }

  updateArea(id: number, area: AreaRequest): Observable<string> {
    return this.http.put(`${this.API_URL}/${id}`, area, { responseType: 'text' });
  }

  deleteArea(id: number): Observable<unknown> {
    return this.http.delete(`${this.API_URL}/${id}`, { responseType: 'text' });
  }
}
