import { Component, inject } from '@angular/core';
import { AsyncPipe } from '@angular/common';
import { FormsModule } from '@angular/forms';
import { Router } from '@angular/router';
import { HttpErrorResponse } from '@angular/common/http';
import { AuthService } from '../../services/auth.service';
import { ToastService } from '../../services/toast.service';
import { MarcacionesPendientesService } from '../../services/marcaciones-pendientes.service';

const LONGITUD_MINIMA = 8;

// Modal de cambio de contraseña. En el primer ingreso es obligatorio (no se puede cerrar: solo cambiar
// o cerrar sesión), porque la contraseña inicial es el DNI o la que escribió el administrador.
@Component({
  selector: 'app-cambio-password',
  standalone: true,
  imports: [AsyncPipe, FormsModule],
  template: `
    @if (authService.cambioPassword$ | async; as modo) {
      <div class="fixed inset-0 z-[90] flex items-center justify-center bg-slate-900/60 p-4" role="dialog" aria-modal="true" aria-labelledby="titulo-cambio-password">
        <form #f="ngForm" (ngSubmit)="guardar(modo)" class="w-full max-w-md rounded-2xl bg-white p-6 shadow-xl">
          <h2 id="titulo-cambio-password" class="text-lg font-bold text-gray-900">
            {{ modo === 'obligatorio' ? 'Crea tu propia contraseña' : 'Cambiar contraseña' }}
          </h2>
          @if (modo === 'obligatorio') {
            <p class="mt-2 text-sm text-gray-600">
              Tu contraseña actual es la inicial (tu DNI o la que te dio el administrador) y otras personas pueden conocerla.
              Para seguir usando el sistema, cámbiala por una que solo tú sepas.
            </p>
          }

          <label class="mt-4 block text-sm font-medium text-gray-700" for="cp-actual">Contraseña actual</label>
          <input id="cp-actual" name="actual" type="password" required [(ngModel)]="actual" autocomplete="current-password"
                 class="mt-1 w-full rounded-lg border border-gray-300 px-3 py-2 focus:border-blue-500 focus:outline-none focus:ring-1 focus:ring-blue-500">

          <label class="mt-3 block text-sm font-medium text-gray-700" for="cp-nueva">Nueva contraseña</label>
          <input id="cp-nueva" name="nueva" type="password" required [minlength]="longitudMinima" [(ngModel)]="nueva" autocomplete="new-password"
                 class="mt-1 w-full rounded-lg border border-gray-300 px-3 py-2 focus:border-blue-500 focus:outline-none focus:ring-1 focus:ring-blue-500">
          <p class="mt-1 text-xs text-gray-500">Mínimo {{ longitudMinima }} caracteres. No puede ser tu DNI ni tu usuario.</p>

          <label class="mt-3 block text-sm font-medium text-gray-700" for="cp-confirmar">Repite la nueva contraseña</label>
          <input id="cp-confirmar" name="confirmar" type="password" required [(ngModel)]="confirmar" autocomplete="new-password"
                 class="mt-1 w-full rounded-lg border border-gray-300 px-3 py-2 focus:border-blue-500 focus:outline-none focus:ring-1 focus:ring-blue-500">

          @if (error) {
            <p class="mt-3 rounded-lg bg-red-50 px-3 py-2 text-sm text-red-700">{{ error }}</p>
          }

          <div class="mt-5 flex flex-col-reverse gap-2 sm:flex-row sm:justify-end">
            @if (modo === 'obligatorio') {
              <button type="button" (click)="cerrarSesion()" class="rounded-lg px-4 py-2 text-sm font-medium text-red-600 hover:bg-red-50">Cerrar sesión</button>
            } @else {
              <button type="button" (click)="cancelar()" class="rounded-lg px-4 py-2 text-sm font-medium text-gray-600 hover:bg-gray-100">Cancelar</button>
            }
            <button type="submit" [disabled]="enviando || f.invalid"
                    class="rounded-lg bg-blue-600 px-4 py-2 text-sm font-bold text-white hover:bg-blue-700 disabled:cursor-not-allowed disabled:bg-gray-400">
              {{ enviando ? 'Guardando...' : 'Guardar contraseña' }}
            </button>
          </div>
        </form>
      </div>
    }
  `
})
export class CambioPasswordComponent {
  readonly authService = inject(AuthService);
  private readonly toast = inject(ToastService);
  private readonly pendientes = inject(MarcacionesPendientesService);
  private readonly router = inject(Router);

  readonly longitudMinima = LONGITUD_MINIMA;
  actual = '';
  nueva = '';
  confirmar = '';
  error = '';
  enviando = false;

  guardar(modo: 'obligatorio' | 'voluntario'): void {
    this.error = '';
    if (this.nueva.length < LONGITUD_MINIMA) {
      this.error = `La nueva contraseña debe tener al menos ${LONGITUD_MINIMA} caracteres.`;
      return;
    }
    if (this.nueva !== this.confirmar) {
      this.error = 'Las dos contraseñas nuevas no coinciden.';
      return;
    }
    this.enviando = true;
    this.authService.cambiarPassword(this.actual, this.nueva).subscribe({
      next: () => {
        this.enviando = false;
        this.limpiar();
        this.toast.exito('Contraseña actualizada.');
        // Las marcaciones guardadas sin conexión quedaron retenidas hasta este cambio
        if (modo === 'obligatorio') this.pendientes.enviarPendientes();
      },
      error: (err: HttpErrorResponse) => {
        this.enviando = false;
        this.error = !err.status
          ? 'Sin conexión: para cambiar la contraseña necesitas señal.'
          : err.error?.message ?? 'No se pudo cambiar la contraseña.';
      }
    });
  }

  cancelar(): void {
    this.limpiar();
    this.authService.cambioPassword$.next(null);
  }

  cerrarSesion(): void {
    this.limpiar();
    this.authService.logout();
    this.router.navigate(['/login']);
  }

  private limpiar(): void {
    this.actual = this.nueva = this.confirmar = this.error = '';
  }
}
