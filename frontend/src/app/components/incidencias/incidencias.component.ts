import { ToastService } from '../../services/toast.service';
import { Component, OnInit, inject } from '@angular/core';
import { CommonModule } from '@angular/common';
import { FormsModule } from '@angular/forms';
import { IncidenciaService, Incidencia } from '../../services/incidencia.service';

@Component({
  selector: 'app-incidencias',
  standalone: true,
  imports: [CommonModule, FormsModule],
  templateUrl: './incidencias.component.html'
})
export class IncidenciasComponent implements OnInit {
  private readonly toast = inject(ToastService);
  incidencias: Incidencia[] = [];
  filtroEstado: 'TODAS' | 'PENDIENTES' | 'RESUELTAS' = 'PENDIENTES';
  loading = true;
  resolviendoId: number | null = null;

  constructor(private incidenciaService: IncidenciaService) {}

  ngOnInit(): void {
    this.retrieveIncidencias();
  }

  retrieveIncidencias(): void {
    this.loading = true;
    this.incidenciaService.getAll().subscribe({
      next: (data) => {
        this.incidencias = data;
        this.loading = false;
      },
      error: (e) => {
        console.error(e);
        this.loading = false;
      }
    });
  }

  get incidenciasFiltradas(): Incidencia[] {
    if (this.filtroEstado === 'PENDIENTES') {
      return this.incidencias.filter(i => !i.resuelta);
    }
    if (this.filtroEstado === 'RESUELTAS') {
      return this.incidencias.filter(i => i.resuelta);
    }
    return this.incidencias;
  }

  resolverIncidencia(id: number): void {
    if (!confirm('¿Desea marcar esta incidencia como atendida/resuelta?')) return;
    this.resolviendoId = id;
    this.incidenciaService.resolver(id).subscribe({
      next: () => {
        const inc = this.incidencias.find(i => i.id === id);
        if (inc) inc.resuelta = true;
        this.resolviendoId = null;
      },
      error: (err) => {
        console.error('Error al resolver incidencia', err);
        this.toast.error('Error al actualizar el estado de la incidencia.');
        this.resolviendoId = null;
      }
    });
  }

  getTipoBadgeClass(tipo: string): string {
    switch (tipo) {
      case 'FALTA_O_TARDANZA_GRAVE':
      case 'INASISTENCIA_CONFIRMADA':
        return 'bg-red-100 text-red-800 border-red-200';
      case 'SALIDA_NO_MARCADA':
      case 'SALIDA_ANTICIPADA':
      case 'SINCRONIZACION_TARDIA':
        return 'bg-amber-100 text-amber-800 border-amber-200';
      case 'FUERA_DE_RANGO':
      case 'QR_INVALIDO':
      case 'QR_REUTILIZADO':
      case 'SEDE_SIN_GEOCERCA':
      case 'SIN_CONEXION_DESFASE':
        return 'bg-purple-100 text-purple-800 border-purple-200';
      default:
        return 'bg-blue-100 text-blue-800 border-blue-200';
    }
  }
}
