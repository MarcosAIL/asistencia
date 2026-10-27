import { Component, OnInit } from '@angular/core';
import { CommonModule } from '@angular/common';
import { FormsModule } from '@angular/forms';
import { HttpClient } from '@angular/common/http';
import { ReporteService } from '../../services/reporte.service';
import { AreaService, Area } from '../../services/area.service';

@Component({
  selector: 'app-reportes',
  standalone: true,
  imports: [CommonModule, FormsModule],
  templateUrl: './reportes.component.html'
})
export class ReportesComponent implements OnInit {
  reporte: any[] = [];
  loading = false;
  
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

  ngOnInit(): void {
    this.cargarFiltros();
    this.generarReporte();
  }

  cargarFiltros(): void {
    this.http.get<any[]>('http://localhost:8080/api/sedes').subscribe({
      next: (data) => this.sedes = data,
      error: (e) => console.error('Error cargando sedes', e)
    });

    this.cargarAreas();

    this.http.get<any[]>('http://localhost:8080/api/users').subscribe({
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

  exportarCSV(): void {
    const sId = this.selectedSedeId ? Number(this.selectedSedeId) : null;
    const aId = this.selectedAreaId ? Number(this.selectedAreaId) : null;
    const uId = this.selectedUsuarioId ? Number(this.selectedUsuarioId) : null;

    this.reporteService.exportarCSV(this.selectedYear, this.selectedMonth, sId, aId, uId).subscribe({
      next: (blob: Blob) => {
        const url = window.URL.createObjectURL(blob);
        const a = document.createElement('a');
        a.href = url;
        a.download = `tareo_${this.selectedYear}_${this.selectedMonth}.csv`;
        document.body.appendChild(a);
        a.click();
        document.body.removeChild(a);
        window.URL.revokeObjectURL(url);
      },
      error: (err) => {
        console.error('Error al exportar CSV', err);
        alert('No se pudo descargar el archivo de tareo CSV.');
      }
    });
  }

  imprimirPDF(): void {
    window.print();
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
