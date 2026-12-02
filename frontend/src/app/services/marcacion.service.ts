import { Injectable } from '@angular/core';
import { HttpClient, HttpContext } from '@angular/common/http';
import { Observable, from, switchMap } from 'rxjs';
import { environment } from '../../environments/environment';
import { SIN_CIERRE_DE_SESION } from '../helpers/auth.interceptor';
import { obtenerDispositivo } from '../helpers/dispositivo';

const API_URL = `${environment.apiUrl}/marcacion`;

// Prefijo del QR impreso de la sede (el mismo que valida el backend: "ASIS:<sedeId>:<código>")
export const PREFIJO_QR_SEDE = 'ASIS:';

export interface QrSede {
  sedeId: number;
  sede: string;
  contenido: string;
  actualizadoEn: string | null;
}

// Marcación hecha sin internet escaneando el QR impreso, que el celular envía al recuperar la señal
export interface DatosSinConexion {
  qrToken: string;
  horaEscaneo: number;
  horaEnvio: number;
}

@Injectable({
  providedIn: 'root'
})
export class MarcacionService {
  constructor(private http: HttpClient) {}

  // Con internet basta el tipo y la ubicación GPS; sin internet se agregan el QR y las horas del celular.
  // Siempre va el identificador del celular (un celular no puede marcar por dos trabajadores).
  marcar(tipo: string, latitud: number | null, longitud: number | null, sinConexion?: DatosSinConexion): Observable<string> {
    return from(obtenerDispositivo()).pipe(switchMap(dispositivo => this.http.post(API_URL, {
      tipo,
      latitud,
      longitud,
      dispositivo,
      ...(sinConexion ? { sinConexion: true, ...sinConexion } : {})
    }, {
      responseType: 'text',
      // Un envío automático con la sesión vencida no debe sacar al operario de la app
      context: new HttpContext().set(SIN_CIERRE_DE_SESION, !!sinConexion)
    })));
  }

  qrSede(sedeId: number): Observable<QrSede> {
    return this.http.get<QrSede>(`${API_URL}/qr-sede`, { params: { sedeId } });
  }

  actualizarQrSede(sedeId: number): Observable<QrSede> {
    return this.http.post<QrSede>(`${API_URL}/qr-sede/actualizar`, null, { params: { sedeId } });
  }
}
