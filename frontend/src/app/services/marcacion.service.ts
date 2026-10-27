import { Injectable } from '@angular/core';
import { HttpClient } from '@angular/common/http';
import { Observable } from 'rxjs';

const API_URL = 'http://localhost:8080/api/marcacion';

export interface QrDinamico {
  token: string;
  sedeId: number;
  timestamp: number;
  expiresInSeconds: number;
}

@Injectable({
  providedIn: 'root'
})
export class MarcacionService {
  constructor(private http: HttpClient) {}

  marcar(qrToken: string, latitud: number, longitud: number, tipo: string): Observable<any> {
    return this.http.post(API_URL, {
      qrToken,
      latitud,
      longitud,
      tipo
    }, { responseType: 'text' });
  }

  // RF11: token firmado y rotativo de la sede, para mostrar en el kiosco
  obtenerQrDinamico(sedeId: number): Observable<QrDinamico> {
    return this.http.get<QrDinamico>(`${API_URL}/qr-dinamico`, { params: { sedeId } });
  }
}
