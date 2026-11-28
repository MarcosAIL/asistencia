import { ToastService } from '../../services/toast.service';
import { Component, OnInit, inject } from '@angular/core';
import { CommonModule } from '@angular/common';
import { FormsModule } from '@angular/forms';
import { HttpClient } from '@angular/common/http';
import { Observable } from 'rxjs';
import { ReporteService, FormatoExportacion } from '../../services/reporte.service';
import { AreaService, Area } from '../../services/area.service';
import { FeriadoService } from '../../services/feriado.service';
import { environment } from '../../../environments/environment';
import { Feriado, ReporteDiario, ReporteTareo, Sede, Usuario } from '../../models/dominio';
import { hoyLocal } from '../../helpers/fechas';

@Component({
  selector: 'app-reportes',
  standalone: true,
  imports: [CommonModule, FormsModule],
  templateUrl: './reportes.component.html'
})
export class ReportesComponent implements OnInit {
  private readonly toast = inject(ToastService);
  private readonly feriadoService = inject(FeriadoService);
  readonly empresa = environment.empresa;
  vista: 'mensual' | 'diario' = 'mensual';
  // Dos formatos del tareo mensual: resumen de horas o la grilla por días que usa RR. HH.
  formatoMensual: 'resumen' | 'formato' = 'resumen';
  diasMes: { dia: number; letra: string; domingo: boolean; feriado: string | null }[] = [];
  guardandoObs: { [usuarioId: number]: 'guardando' | 'ok' | 'error' } = {};

  leyenda = [
    { codigo: '1', nombre: 'Laboró' },
    { codigo: '2', nombre: 'Descanso' },
    { codigo: '0', nombre: 'Falta' },
    { codigo: 'V', nombre: 'Vacaciones' },
    { codigo: 'DM', nombre: 'Descanso médico' },
    { codigo: 'CITT', nombre: 'Incapacidad temporal' },
    { codigo: 'LS', nombre: 'Licencia sin goce' },
    { codigo: 'F', nombre: 'Feriado gozado' },
    { codigo: 'J', nombre: 'Justificado (otro)' }
  ];
  reporte: ReporteTareo[] = [];
  reporteDiario: ReporteDiario[] = [];
  fechaDiaria: string = hoyLocal();

  // Calendario de feriados del año seleccionado
  feriados: Feriado[] = [];
  showFeriados = false;
  nuevoFeriado = { fecha: '', descripcion: '' };
  guardandoFeriado = false;
  loading = false;
  exportando = false;
  
  // Filtros de fecha
  selectedYear: number = new Date().getFullYear();
  selectedMonth: number = new Date().getMonth() + 1; // 1-12
  
  // Filtros organizacionales (RF21)
  selectedSedeId: number | null = null;
  selectedAreaId: number | null = null;
  selectedUsuarioId: number | null = null;

  sedes: Sede[] = [];
  areas: Area[] = [];
  usuarios: Usuario[] = [];
  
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
    this.http.get<Sede[]>(`${environment.apiUrl}/sedes`).subscribe({
      next: (data) => this.sedes = data,
      error: (e) => console.error('Error cargando sedes', e)
    });

    this.cargarAreas();

    this.http.get<Usuario[]>(`${environment.apiUrl}/users?tipo=personal`).subscribe({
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

    this.calcularDiasMes();
    this.cargarFeriados();
    this.reporteService.getTareoMensual(this.selectedYear, this.selectedMonth, sId, aId, uId).subscribe({
      next: (data) => {
        this.reporte = data;
        this.reporte.forEach(r => r._obsGuardada = r.observacion || '');
        this.loading = false;
      },
      error: (e) => {
        console.error(e);
        this.loading = false;
      }
    });
  }

  private calcularDiasMes(): void {
    const letras = ['D', 'L', 'M', 'M', 'J', 'V', 'S'];
    const y = Number(this.selectedYear);
    const m = Number(this.selectedMonth);
    const total = new Date(y, m, 0).getDate();
    this.diasMes = Array.from({ length: total }, (_, i) => {
      const dow = new Date(y, m - 1, i + 1).getDay();
      return { dia: i + 1, letra: letras[dow], domingo: dow === 0, feriado: null };
    });
  }

  // Clases de color para cada código del formato tareo
  claseCodigo(codigo: string): string {
    switch (codigo) {
      case '1': return 'bg-emerald-50 text-emerald-800';
      case '2': return 'bg-gray-100 text-gray-500';
      case '0': return 'bg-red-100 text-red-700 font-bold';
      case 'V': return 'bg-green-200 text-green-900 font-bold';
      case 'DM': case 'CITT': return 'bg-orange-100 text-orange-800 font-bold';
      case 'LS': return 'bg-violet-100 text-violet-800 font-bold';
      case 'F': return 'bg-yellow-100 text-yellow-800 font-bold';
      case 'J': return 'bg-cyan-100 text-cyan-800 font-bold';
      default: return 'text-gray-300';
    }
  }

  // Guarda la observación mensual al salir del campo (solo si cambió)
  guardarObservacion(r: ReporteTareo): void {
    const texto = (r.observacion || '').trim();
    if (texto === (r._obsGuardada || '')) return;
    this.guardandoObs[r.usuarioId] = 'guardando';
    this.reporteService.guardarObservacionTareo(r.usuarioId, Number(this.selectedYear), Number(this.selectedMonth), texto).subscribe({
      next: () => {
        r.observacion = texto;
        r._obsGuardada = texto;
        this.guardandoObs[r.usuarioId] = 'ok';
        setTimeout(() => { if (this.guardandoObs[r.usuarioId] === 'ok') delete this.guardandoObs[r.usuarioId]; }, 2000);
      },
      error: () => this.guardandoObs[r.usuarioId] = 'error'
    });
  }

  // --- FERIADOS ---
  cargarFeriados(): void {
    this.feriadoService.delAnio(Number(this.selectedYear)).subscribe({
      next: (lista) => {
        this.feriados = lista;
        this.marcarFeriadosEnElMes();
      },
      error: () => this.feriados = []
    });
  }

  private marcarFeriadosEnElMes(): void {
    const mes = String(this.selectedMonth).padStart(2, '0');
    for (const d of this.diasMes) {
      const fecha = `${this.selectedYear}-${mes}-${String(d.dia).padStart(2, '0')}`;
      d.feriado = this.feriados.find(f => f.fecha === fecha)?.descripcion ?? null;
    }
  }

  abrirFeriados(): void {
    this.nuevoFeriado = { fecha: '', descripcion: '' };
    this.showFeriados = true;
  }

  agregarFeriado(): void {
    const { fecha, descripcion } = this.nuevoFeriado;
    if (!fecha || !descripcion.trim()) {
      this.toast.aviso('Indica la fecha y el motivo del feriado.');
      return;
    }
    this.guardandoFeriado = true;
    this.feriadoService.crear(fecha, descripcion.trim()).subscribe({
      next: () => {
        this.guardandoFeriado = false;
        this.toast.exito('Feriado agregado.');
        this.nuevoFeriado = { fecha: '', descripcion: '' };
        this.alCambiarFeriados(fecha);
      },
      error: (e) => {
        this.guardandoFeriado = false;
        this.toast.errorHttp(e, 'No se pudo agregar el feriado.');
      }
    });
  }

  cargarFeriadosNacionales(): void {
    this.guardandoFeriado = true;
    this.feriadoService.cargarNacionales(Number(this.selectedYear)).subscribe({
      next: (msg) => {
        this.guardandoFeriado = false;
        this.toast.exito(msg);
        this.alCambiarFeriados();
      },
      error: (e) => {
        this.guardandoFeriado = false;
        this.toast.errorHttp(e, 'No se pudieron cargar los feriados nacionales.');
      }
    });
  }

  eliminarFeriado(f: Feriado): void {
    if (!confirm(`¿Quitar el feriado del ${f.fecha} (${f.descripcion})?`)) return;
    this.feriadoService.eliminar(f.id).subscribe({
      next: () => {
        this.toast.exito('Feriado quitado.');
        this.alCambiarFeriados(f.fecha);
      },
      error: (e) => this.toast.errorHttp(e, 'No se pudo quitar el feriado.')
    });
  }

  // Los feriados cambian el tareo (F en lugar de falta): se recalcula si afecta al mes en pantalla
  private alCambiarFeriados(fecha?: string): void {
    const mes = `${this.selectedYear}-${String(this.selectedMonth).padStart(2, '0')}`;
    if (!fecha || fecha.startsWith(mes)) {
      this.generarReporte();
    } else {
      this.cargarFeriados();
    }
  }

  exportarFormatoTareo(): void {
    const sId = this.selectedSedeId ? Number(this.selectedSedeId) : null;
    const aId = this.selectedAreaId ? Number(this.selectedAreaId) : null;
    const uId = this.selectedUsuarioId ? Number(this.selectedUsuarioId) : null;
    this.descargar(this.reporteService.exportarFormatoTareo(this.selectedYear, this.selectedMonth, sId, aId, uId),
      `formato_tareo_${this.selectedYear}_${this.selectedMonth}.xlsx`);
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

    this.descargar(peticion, nombre);
  }

  private descargar(peticion: Observable<Blob>, nombre: string): void {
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
        this.toast.error('No se pudo descargar el reporte.');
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
