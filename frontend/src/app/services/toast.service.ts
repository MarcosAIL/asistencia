import { Injectable, signal } from '@angular/core';

export type TipoToast = 'exito' | 'error' | 'aviso';

export interface Toast {
  id: number;
  tipo: TipoToast;
  texto: string;
}

/** Avisos flotantes que desaparecen solos (reemplazan a los alert() del navegador). */
@Injectable({ providedIn: 'root' })
export class ToastService {
  readonly toasts = signal<Toast[]>([]);
  private siguienteId = 1;

  exito(texto: string): void {
    this.mostrar('exito', texto, 4000);
  }

  // Los errores quedan más tiempo en pantalla para que se alcancen a leer
  error(texto: string): void {
    this.mostrar('error', texto, 7000);
  }

  aviso(texto: string): void {
    this.mostrar('aviso', texto, 5000);
  }

  /** Mensaje de error del servidor (texto plano o { message }) o uno por defecto. */
  errorHttp(err: unknown, porDefecto: string): void {
    this.error(mensajeDeError(err, porDefecto));
  }

  cerrar(id: number): void {
    this.toasts.update(lista => lista.filter(t => t.id !== id));
  }

  private mostrar(tipo: TipoToast, texto: string, duracionMs: number): void {
    const id = this.siguienteId++;
    // Máximo 4 a la vez: si se acumulan, sale el más antiguo
    this.toasts.update(lista => [...lista.slice(-3), { id, tipo, texto }]);
    setTimeout(() => this.cerrar(id), duracionMs);
  }
}

/** Extrae un texto legible de un error HTTP de Angular. */
export function mensajeDeError(err: unknown, porDefecto: string): string {
  const cuerpo = (err as { error?: unknown } | null)?.error;
  if (typeof cuerpo === 'string' && cuerpo.trim()) return cuerpo;
  const mensaje = (cuerpo as { message?: unknown } | null)?.message;
  if (typeof mensaje === 'string' && mensaje.trim()) return mensaje;
  return porDefecto;
}
