import { Component, OnInit } from '@angular/core';
import { CommonModule } from '@angular/common';
import { FormsModule } from '@angular/forms';
import { HttpClient } from '@angular/common/http';
import { Observable } from 'rxjs';
import { ReporteService, FormatoExportacion } from '../../services/reporte.service';
import { AreaService, Area } from '../../services/area.service';
import { environment } from '../../../environments/environment';

@Component({
  selector: 'app-reportes',
  standalone: true,
  imports: [CommonModule, FormsModule],
  templateUrl: './reportes.component.html'
})
export class ReportesComponent implements OnInit {
  vista: 'mensual' | 'diario' = 'mensual';
  reporte: any[] = [];
  reporteDiario: any[] = [];
  fechaDiaria: string = this.hoyLocal();
  loading = false;
  exportando = false;
  
  // Filtros de fecha
  selectedYear: number = new Date().getFullYear();
  selectedMonth: number = new Date().getMonth() + 1; // 1-12
  
  // Filtros organizacionales (RF21)
  selectedSedeId: number | null = null;
  selectedAreaId: number | null = null;
  selectedUsuarioId: number | null = null;

  sedes: any[] = [];
  areas: Area[] = [];
  usuarios: any[] = [];
  
  years: number[] = [this.selectedYear - 1, this.selectedYear, this.selectedYear + 1];
  months = [
    { value: 1, label: 'Enero' },
    { value: 2, label: 'Febrero' },
    { value: 3, label: 'Marzo' },
    { value: 4, label: 'Abril' },
    { value: 5, label: 'Mayo' },
    { value: 6, label: 'Junio' },
    { value: 7, label: 'Julio' },
    { value: 8, label: 'Agosto' },
    { value: 9, label: 'Septiembre' },
    { value: 10, label: 'Octubre' },
    { value: 11, label: 'Noviembre' },
    { value: 12, label: 'Diciembre' }
  ];

  constructor(
    private reporteService: ReporteService,
    private areaService: AreaService,
    private http: HttpClient
  ) {}

  // Fecha local (no UTC) en formato yyyy-MM-dd para el input date
  private hoyLocal(): string {
    const d = new Date();
    return `${d.getFullYear()}-${String(d.getMonth() + 1).padStart(2, '0')}-${String(d.getDate()).padStart(2, '0')}`;
  }

  ngOnInit(): void {
    this.cargarFiltros();
    this.generarReporte();
  }

  cargarFiltros(): void {
    this.http.get<any[]>(`${environment.apiUrl}/sedes`).subscribe({
      next: (data) => this.sedes = data,
      error: (e) => console.error('Error cargando sedes', e)
    });

    this.cargarAreas();

    this.http.get<any[]>(`${environment.apiUrl}/users`).subscribe({
      next: (data) => this.usuarios = data.filter(u => !u.eliminado),
      error: (e) => console.error('Error cargando usuarios', e)
    });
  }

  cargarAreas(): void {
    const sedeIdParam = this.selectedSedeId ? Number(this.selectedSedeId) : undefined;
    this.areaService.getAreas(sedeIdParam).subscribe({
      next: (data) => this.areas = data,
      error: (e) => console.error('Error cargando áreas', e)
    });
  }

  onSedeChange(): void {
    this.selectedAreaId = null;
    this.cargarAreas();
    this.generarReporte();
  }

  generarReporte(): void {
    if (this.vista === 'diario') {
      this.generarReporteDiario();
      return;
    }
    this.loading = true;
    const sId = this.selectedSedeId ? Number(this.selectedSedeId) : null;
    const aId = this.selectedAreaId ? Number(this.selectedAreaId) : null;
    const uId = this.selectedUsuarioId ? Number(this.selectedUsuarioId) : null;

    this.reporteService.getTareoMensual(this.selectedYear, this.selectedMonth, sId, aId, uId).subscribe({
      next: (data) => {
        this.reporte = data;
        this.loading = false;
      },
      error: (e) => {
        console.error(e);
        this.loading = false;
      }
    });
  }

  limpiarFiltros(): void {
    this.selectedSedeId = null;
    this.selectedAreaId = null;
    this.selectedUsuarioId = null;
    this.cargarAreas();
    this.generarReporte();
  }

  cambiarVista(vista: 'mensual' | 'diario'): void {
    this.vista = vista;
    this.generarReporte();
  }

  // RF20: reporte diario (un registro por turno asignado en la fecha)
  generarReporteDiario(): void {
    this.loading = true;
    const sId = this.selectedSedeId ? Number(this.selectedSedeId) : null;
    const aId = this.selectedAreaId ? Number(this.selectedAreaId) : null;
    this.reporteService.getReporteDiario(this.fechaDiaria, sId, aId).subscribe({
      next: (data) => {
        this.reporteDiario = data;
        this.loading = false;
      },
      error: (e) => {
        console.error(e);
        this.loading = false;
      }
    });
  }

  contarEstado(estado: string): number {
    return this.reporteDiario.filter(r => r.estado === estado).length;
  }

  // RF21: descarga del reporte visible en CSV, Excel (.xlsx) o PDF generados por el servidor
  exportar(formato: FormatoExportacion): void {
    const sId = this.selectedSedeId ? Number(this.selectedSedeId) : null;
    const aId = this.selectedAreaId ? Number(this.selectedAreaId) : null;
    const uId = this.selectedUsuarioId ? Number(this.selectedUsuarioId) : null;
    const extension = formato === 'excel' ? 'xlsx' : formato;

    let peticion: Observable<Blob>;
    let nombre: string;
    if (this.vista === 'diario') {
      peticion = this.reporteService.exportarDiario(formato === 'csv' ? 'excel' : formato, this.fechaDiaria, sId, aId);
      nombre = `reporte_diario_${this.fechaDiaria}.${formato === 'csv' ? 'xlsx' : extension}`;
    } else {
      peticion = this.reporteService.exportarTareo(formato, this.selectedYear, this.selectedMonth, sId, aId, uId);
      nombre = `tareo_${this.selectedYear}_${this.selectedMonth}.${extension}`;
    }

    this.exportando = true;
    peticion.subscribe({
      next: (blob: Blob) => {
        const url = window.URL.createObjectURL(blob);
        const a = document.createElement('a');
        a.href = url;
        a.download = nombre;
        document.body.appendChild(a);
        a.click();
        document.body.removeChild(a);
        window.URL.revokeObjectURL(url);
        this.exportando = false;
      },
      error: (err) => {
        console.error('Error al exportar reporte', err);
        alert('No se pudo descargar el reporte.');
        this.exportando = false;
      }
    });
  }

  // Totales calculados
  getTotalHorasEsperadas(): number {
    return Math.round(this.reporte.reduce((acc, r) => acc + (r.horasEsperadas || 0), 0) * 100) / 100;
  }

  getTotalHorasReales(): number {
    return Math.round(this.reporte.reduce((acc, r) => acc + (r.horasTrabajadasReal || 0), 0) * 100) / 100;
  }

  getTotalHorasExtras(): number {
    return Math.round(this.reporte.reduce((acc, r) => acc + (r.horasExtras || 0), 0) * 100) / 100;
  }

  getTotalFaltas(): number {
    return this.reporte.reduce((acc, r) => acc + (r.faltas || 0), 0);
  }

  getTotalTardanzas(): number {
    return this.reporte.reduce((acc, r) => acc + (r.tardanzas || 0), 0);
  }
}
