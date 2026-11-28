import { Injectable } from '@angular/core';
import { HttpClient, HttpContext } from '@angular/common/http';
import { Observable } from 'rxjs';
import { environment } from '../../environments/environment';
import { SIN_CIERRE_DE_SESION } from '../helpers/auth.interceptor';
import { hmacSha256Hex } from '../helpers/hmac';

const API_URL = `${environment.apiUrl}/marcacion`;

export interface ClaveKiosco {
  sedeId: number;
  clave: string;
  horaServidor: number;
}

// Datos de una marcación hecha sin internet, que el celular envía cuando recupera la señal
export interface DatosSinConexion {
  horaEscaneo: number;
  horaEnvio: number;
}

@Injectable({
  providedIn: 'root'
})
export class MarcacionService {
  constructor(private http: HttpClient) {}

  marcar(qrToken: string, latitud: number, longitud: number, tipo: string, sinConexion?: DatosSinConexion): Observable<string> {
    return this.http.post(API_URL, {
      qrToken,
      latitud,
      longitud,
      tipo,
      ...(sinConexion ? { sinConexion: true, ...sinConexion } : {})
    }, {
      responseType: 'text',
      // Un envío automático con la sesión vencida no debe sacar al operario de la app
      context: new HttpContext().set(SIN_CIERRE_DE_SESION, !!sinConexion)
    });
  }

  // Activa este equipo como kiosco de la sede (requiere administrador o supervisor y conexión)
  obtenerClaveKiosco(sedeId: number): Observable<ClaveKiosco> {
    return this.http.get<ClaveKiosco>(`${API_URL}/kiosco/clave`, { params: { sedeId } });
  }

  horaServidor(): Observable<{ horaServidor: number }> {
    return this.http.get<{ horaServidor: number }>(`${API_URL}/hora`);
  }
}

// RF11: QR dinámico firmado en el propio kiosco, sin internet. Mismo formato que valida el backend:
// base64url("sedeId:timestamp:HMAC-SHA256(claveDeLaSede, "sedeId:timestamp")").
export async function firmarQrKiosco(clave: string, sedeId: number, timestamp: number): Promise<string> {
  const datos = `${sedeId}:${Math.round(timestamp)}`;
  const hex = await firmaHex(clave, datos);
  return btoa(`${datos}:${hex}`).replace(/\+/g, '-').replace(/\//g, '_').replace(/=+$/, '');
}

// crypto.subtle solo existe en páginas HTTPS: si falta, se usa la versión en JavaScript puro (mismo resultado)
async function firmaHex(clave: string, datos: string): Promise<string> {
  if (globalThis.crypto?.subtle) {
    try {
      const texto = new TextEncoder();
      const llave = await crypto.subtle.importKey('raw', texto.encode(clave), { name: 'HMAC', hash: 'SHA-256' }, false, ['sign']);
      const firma = new Uint8Array(await crypto.subtle.sign('HMAC', llave, texto.encode(datos)));
      return Array.from(firma, b => b.toString(16).padStart(2, '0')).join('');
    } catch {
      // se usa la alternativa de abajo
    }
  }
  return hmacSha256Hex(clave, datos);
}
