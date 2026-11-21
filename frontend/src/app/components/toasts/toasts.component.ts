import { Component, inject } from '@angular/core';
import { NgClass } from '@angular/common';
import { ToastService } from '../../services/toast.service';

// Contenedor de avisos flotantes (esquina inferior derecha; arriba y a todo el ancho en el celular)
@Component({
  selector: 'app-toasts',
  standalone: true,
  imports: [NgClass],
  template: `
    <div class="fixed z-[100] top-3 inset-x-3 sm:inset-x-auto sm:top-auto sm:bottom-5 sm:right-5 flex flex-col gap-2 sm:w-96 pointer-events-none"
         aria-live="polite">
      @for (t of toastService.toasts(); track t.id) {
        <div role="status"
             class="pointer-events-auto flex items-start gap-3 rounded-xl border px-4 py-3 shadow-lg bg-white toast-entrada"
             [ngClass]="{
               'border-emerald-200': t.tipo === 'exito',
               'border-red-200': t.tipo === 'error',
               'border-amber-200': t.tipo === 'aviso'
             }">
          <span class="mt-0.5 flex h-5 w-5 shrink-0 items-center justify-center rounded-full text-xs font-bold text-white"
                [ngClass]="{
                  'bg-emerald-500': t.tipo === 'exito',
                  'bg-red-500': t.tipo === 'error',
                  'bg-amber-500': t.tipo === 'aviso'
                }">{{ t.tipo === 'exito' ? '✓' : '!' }}</span>
          <p class="flex-1 text-sm text-gray-800 whitespace-pre-line break-words">{{ t.texto }}</p>
          <button type="button" (click)="toastService.cerrar(t.id)" class="text-gray-400 hover:text-gray-600 text-lg leading-none" aria-label="Cerrar">×</button>
        </div>
      }
    </div>
  `,
  styles: [`
    .toast-entrada { animation: entrar .2s ease-out; }
    @keyframes entrar { from { opacity: 0; transform: translateY(8px); } to { opacity: 1; transform: none; } }
  `]
})
export class ToastsComponent {
  readonly toastService = inject(ToastService);
}
