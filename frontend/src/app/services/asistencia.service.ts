import { Injectable } from '@angular/core';
import { HttpClient, HttpParams } from '@angular/common/http';
import { Observable } from 'rxjs';
import { environment } from '../../environments/environment';
import { Asistencia, AuditoriaAsistencia, EstadoAsistencia, Pagina, TipoAusencia } from '../models/dominio';

export interface FiltroAsistencias {
  desde?: string;
  hasta?: string;
  estado?: string;
  texto?: string;
  pagina?: number;
  tamano?: number;
}

export interface CorreccionRequest {
  horaEntrada: string;
  horaSalida: string;
  estado: EstadoAsistencia;
  tipoAusencia: TipoAusencia | null;
  observacion: string;
  motivoCambio: string;
}

export interface NuevaAsistenciaRequest {
  usuarioId: number | null;
  asignacionId: number | null;
  fecha: string;
  horaEntrada: string;
  horaSalida: string;
  estado: EstadoAsistencia;
  tipoAusencia: TipoAusencia | null;
  observacion: string;
  motivoJustificacion: string;
}

export interface AusenciaRequest {
  usuarioId: number | null;
  tipoAusencia: TipoAusencia;
  desde: string;
  hasta: string;
  motivo: string;
  observacion: string;
}

@Injectable({
  providedIn: 'root'
})
export class AsistenciaService {
  private API_URL = `${environment.apiUrl}/asistencias`;

  constructor(private http: HttpClient) {}

  /** Página de asistencias filtrada en el servidor. */
  buscar(filtro: FiltroAsistencias): Observable<Pagina<Asistencia>> {
    let params = new HttpParams();
    for (const [clave, valor] of Object.entries(filtro)) {
      if (valor !== undefined && valor !== null && valor !== '') {
        params = params.set(clave, String(valor));
      }
    }
    return this.http.get<Pagina<Asistencia>>(this.API_URL, { params });
  }

  // Devuelve { mensaje, id } para poder adjuntar el sustento PDF a continuación
  createManual(data: NuevaAsistenciaRequest): Observable<{ mensaje: string; id: number }> {
    return this.http.post<{ mensaje: string; id: number }>(this.API_URL, data);
  }

  subirSustento(id: number, archivo: File): Observable<string> {
    const datos = new FormData();
    datos.append('archivo', archivo);
    return this.http.post(`${this.API_URL}/${id}/sustento`, datos, { responseType: 'text' });
  }

  descargarSustento(id: number): Observable<Blob> {
    return this.http.get(`${this.API_URL}/${id}/sustento`, { responseType: 'blob' });
  }

  updateManual(id: number, data: CorreccionRequest): Observable<string> {
    return this.http.put(`${this.API_URL}/${id}`, data, { responseType: 'text' });
  }

  // Vacaciones, descanso médico, licencias, etc. para un rango de fechas
  registrarAusencia(data: AusenciaRequest): Observable<string> {
    return this.http.post(`${this.API_URL}/ausencias`, data, { responseType: 'text' });
  }

  getAuditoria(): Observable<AuditoriaAsistencia[]> {
    return this.http.get<AuditoriaAsistencia[]>(`${this.API_URL}/auditoria`);
  }

  getAuditoriaByAsistencia(id: number): Observable<AuditoriaAsistencia[]> {
    return this.http.get<AuditoriaAsistencia[]>(`${this.API_URL}/${id}/auditoria`);
  }
}
