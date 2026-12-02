import { Component, OnInit, inject } from '@angular/core';
import { CommonModule } from '@angular/common';
import { HttpClient } from '@angular/common/http';
import { environment } from '../../../environments/environment';
import { ToastService } from '../../services/toast.service';

interface Respaldo {
  nombre: string;
  bytes: number;
  fecha: string;
}

// Respaldos de la base de datos (solo administrador). El servidor genera uno cada madrugada; aquí se
// puede generar uno al momento y descargarlo para guardar una copia fuera del servidor.
@Component({
  selector: 'app-respaldos',
  standalone: true,
  imports: [CommonModule],
  template: `
    <div class="max-w-4xl mx-auto">
      <div class="flex flex-col sm:flex-row sm:items-end sm:justify-between gap-3 mb-6">
        <div>
          <h1 class="text-2xl font-bold text-gray-900">Respaldos de la base de datos</h1>
          <p class="text-sm text-gray-500 mt-1">
            El sistema guarda un respaldo completo cada día a las 2:00 a. m. y conserva los últimos 30.
            Descarga uno de vez en cuando y guárdalo fuera del servidor (Drive, USB): si el servidor se pierde, sus archivos también.
          </p>
        </div>
        <button type="button" (click)="generar()" [disabled]="generando"
                class="shrink-0 px-4 py-2 rounded-lg bg-blue-600 text-white text-sm font-bold hover:bg-blue-700 disabled:bg-gray-400">
          {{ generando ? 'Generando...' : 'Generar respaldo ahora' }}
        </button>
      </div>

      <div class="bg-white rounded-xl shadow-sm border border-gray-200 overflow-x-auto">
        <table class="min-w-full divide-y divide-gray-200 text-sm">
          <thead class="bg-gray-50">
            <tr>
              <th class="px-4 py-3 text-left font-semibold text-gray-500">Fecha</th>
              <th class="px-4 py-3 text-left font-semibold text-gray-500">Archivo</th>
              <th class="px-4 py-3 text-right font-semibold text-gray-500">Tamaño</th>
              <th class="px-4 py-3"></th>
            </tr>
          </thead>
          <tbody class="divide-y divide-gray-100">
            @for (r of respaldos; track r.nombre) {
              <tr>
                <td class="px-4 py-3 whitespace-nowrap">{{ r.fecha | date:'dd/MM/yyyy HH:mm' }}</td>
                <td class="px-4 py-3 font-mono text-xs">{{ r.nombre }}</td>
                <td class="px-4 py-3 text-right whitespace-nowrap">{{ tamano(r.bytes) }}</td>
                <td class="px-4 py-3 text-right">
                  <button type="button" (click)="descargar(r)" class="text-blue-600 hover:underline font-medium">Descargar</button>
                </td>
              </tr>
            } @empty {
              <tr><td colspan="4" class="px-4 py-8 text-center text-gray-500">{{ cargando ? 'Cargando...' : 'Aún no hay respaldos. Genera el primero.' }}</td></tr>
            }
          </tbody>
        </table>
      </div>

      <div class="mt-6 text-sm text-gray-600 bg-gray-50 border border-gray-200 rounded-lg p-4 space-y-1">
        <p class="font-semibold text-gray-800">Cómo restaurar un respaldo</p>
        <p>1. En phpMyAdmin crea una base de datos vacía (o vacía la actual).</p>
        <p>2. Entra a ella, abre <strong>Importar</strong> y elige el archivo <code>.sql.gz</code> descargado.</p>
        <p>3. Reinicia la aplicación Java del cPanel.</p>
      </div>
    </div>
  `
})
export class RespaldosComponent implements OnInit {
  private readonly http = inject(HttpClient);
  private readonly toast = inject(ToastService);
  private readonly api = `${environment.apiUrl}/respaldos`;

  respaldos: Respaldo[] = [];
  cargando = true;
  generando = false;

  ngOnInit(): void {
    this.cargar();
  }

  cargar(): void {
    this.http.get<Respaldo[]>(this.api).subscribe({
      next: (lista) => {
        this.respaldos = lista;
        this.cargando = false;
      },
      error: (err) => {
        this.cargando = false;
        this.toast.errorHttp(err, 'No se pudo cargar la lista de respaldos.');
      }
    });
  }

  generar(): void {
    this.generando = true;
    this.http.post<Respaldo>(this.api, null).subscribe({
      next: (r) => {
        this.generando = false;
        this.toast.exito(`Respaldo generado: ${r.nombre}`);
        this.cargar();
      },
      error: (err) => {
        this.generando = false;
        this.toast.errorHttp(err, 'No se pudo generar el respaldo.');
      }
    });
  }

  descargar(r: Respaldo): void {
    this.http.get(`${this.api}/${encodeURIComponent(r.nombre)}`, { responseType: 'blob' }).subscribe({
      next: (blob) => {
        const url = URL.createObjectURL(blob);
        const enlace = document.createElement('a');
        enlace.href = url;
        enlace.download = r.nombre;
        enlace.click();
        URL.revokeObjectURL(url);
      },
      error: (err) => this.toast.errorHttp(err, 'No se pudo descargar el respaldo.')
    });
  }

  tamano(bytes: number): string {
    return bytes >= 1024 * 1024 ? `${(bytes / 1024 / 1024).toFixed(1)} MB` : `${Math.max(1, Math.round(bytes / 1024))} KB`;
  }
}
