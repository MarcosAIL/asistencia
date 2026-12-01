import { Injectable, NgZone } from '@angular/core';
import { HttpErrorResponse } from '@angular/common/http';
import { BehaviorSubject, firstValueFrom, timeout } from 'rxjs';
import { MarcacionService } from './marcacion.service';
import { AuthService } from './auth.service';

const COLA_STORAGE_KEY = 'marcaciones_pendientes';
const SEGUNDOS_REINTENTO = 60;
const SEGUNDOS_ESPERA_SERVIDOR = 20; // con señal débil, una petición colgada no debe bloquear la cola

// Marcación hecha sin internet: queda en el celular hasta que el servidor la reciba
export interface MarcacionPendiente {
  id: string;
  usuario: string; // solo se envía con la sesión de quien la hizo
  qrToken: string;
  tipo: string;
  latitud: number | null;  // el GPS funciona sin internet, pero puede no haber ubicado aún
  longitud: number | null;
  horaEscaneo: number;
}

export interface ResultadoEnvio {
  tipo: string;
  horaEscaneo: number;
  aceptada: boolean;
  mensaje: string;
}

export type EstadoEnvio = 'inactivo' | 'enviando' | 'sesion-vencida';

@Injectable({
  providedIn: 'root'
})
export class MarcacionesPendientesService {
  readonly pendientes$ = new BehaviorSubject<MarcacionPendiente[]>([]);
  readonly resultados$ = new BehaviorSubject<ResultadoEnvio[]>([]);
  readonly estado$ = new BehaviorSubject<EstadoEnvio>('inactivo');

  private enviando = false;

  constructor(
    private marcacionService: MarcacionService,
    private authService: AuthService,
    zone: NgZone
  ) {
    this.publicar();
    // Pide al navegador que no borre la cola si el celular se queda sin espacio
    navigator.storage?.persist?.().catch(() => undefined);
    window.addEventListener('online', () => zone.run(() => this.enviarPendientes()));
    setInterval(() => zone.run(() => this.enviarPendientes()), SEGUNDOS_REINTENTO * 1000);
  }

  guardar(marcacion: Omit<MarcacionPendiente, 'id' | 'usuario'>): MarcacionPendiente {
    const pendiente: MarcacionPendiente = {
      ...marcacion,
      id: `${Date.now()}-${Math.random().toString(36).slice(2, 8)}`,
      usuario: this.usuarioActual()
    };
    this.escribirCola([...this.leerCola(), pendiente]);
    return pendiente;
  }

  // Envía en orden (primero la entrada, luego la salida) las marcaciones del usuario con sesión
  async enviarPendientes(): Promise<void> {
    const usuario = this.usuarioActual();
    if (this.enviando || !usuario || !navigator.onLine) return;
    const mias = this.leerCola().filter(m => m.usuario === usuario);
    if (mias.length === 0) return;

    this.enviando = true;
    this.estado$.next('enviando');
    let estadoFinal: EstadoEnvio = 'inactivo';
    try {
      for (const m of mias) {
        try {
          const mensaje = await firstValueFrom(this.marcacionService.marcar(
            m.tipo, m.latitud, m.longitud, { qrToken: m.qrToken, horaEscaneo: m.horaEscaneo, horaEnvio: Date.now() })
            .pipe(timeout(SEGUNDOS_ESPERA_SERVIDOR * 1000)));
          this.quitar(m.id, { tipo: m.tipo, horaEscaneo: m.horaEscaneo, aceptada: true, mensaje });
        } catch (e) {
          const err = e as HttpErrorResponse;
          if (err.status === 400) {
            // El servidor la revisó y la rechazó (fuera de rango, sin turno...): reintentar no cambia nada
            this.quitar(m.id, { tipo: m.tipo, horaEscaneo: m.horaEscaneo, aceptada: false, mensaje: this.textoError(err) });
            continue;
          }
          if (err.status === 401) estadoFinal = 'sesion-vencida';
          // Sin señal, servidor caído o sesión vencida: se queda guardada para el siguiente intento
          break;
        }
      }
    } finally {
      this.enviando = false;
      this.estado$.next(estadoFinal);
    }
  }

  pendientesDelUsuario(): MarcacionPendiente[] {
    const usuario = this.usuarioActual();
    return this.leerCola().filter(m => m.usuario === usuario);
  }

  // Marcaciones de cualquier usuario guardadas en este celular (para avisar en el login)
  totalEnElCelular(): number {
    return this.leerCola().length;
  }

  private quitar(id: string, resultado: ResultadoEnvio): void {
    this.escribirCola(this.leerCola().filter(m => m.id !== id));
    this.resultados$.next([resultado, ...this.resultados$.value].slice(0, 10));
  }

  private textoError(err: HttpErrorResponse): string {
    return typeof err.error === 'string' && err.error ? err.error : 'El servidor rechazó la marcación.';
  }

  private usuarioActual(): string {
    return this.authService.getUser()?.username ?? '';
  }

  private leerCola(): MarcacionPendiente[] {
    try {
      return JSON.parse(localStorage.getItem(COLA_STORAGE_KEY) ?? '[]');
    } catch {
      return [];
    }
  }

  private escribirCola(cola: MarcacionPendiente[]): void {
    localStorage.setItem(COLA_STORAGE_KEY, JSON.stringify(cola));
    this.publicar(cola);
  }

  private publicar(cola = this.leerCola()): void {
    const usuario = this.usuarioActual();
    this.pendientes$.next(cola.filter(m => m.usuario === usuario));
  }

  // Al cambiar de usuario (login/logout) se recalcula qué marcaciones le pertenecen
  refrescar(): void {
    this.publicar();
  }
}
