import { Component, OnDestroy, OnInit, inject } from '@angular/core';
import { CommonModule } from '@angular/common';
import { FormsModule } from '@angular/forms';
import { HttpClient } from '@angular/common/http';
import { AsistenciaService, AusenciaRequest, CorreccionRequest, NuevaAsistenciaRequest } from '../../services/asistencia.service';
import { AsignacionTurnoService } from '../../services/asignacion-turno.service';
import { ToastService, mensajeDeError } from '../../services/toast.service';
import { environment } from '../../../environments/environment';
import {
  AsignacionTurno, Asistencia, AuditoriaAcceso, AuditoriaAsistencia, EstadoAsistencia, TipoAusencia, Usuario
} from '../../models/dominio';
import { haceDias, hoyLocal } from '../../helpers/fechas';

type Pestana = 'asistencias' | 'auditoria' | 'accesos';

@Component({
  selector: 'app-asistencias-manuales',
  standalone: true,
  imports: [CommonModule, FormsModule],
  templateUrl: './asistencias-manuales.component.html'
})
export class AsistenciasManualesComponent implements OnInit, OnDestroy {
  private readonly toast = inject(ToastService);
  private readonly asistenciaService = inject(AsistenciaService);
  private readonly asignacionService = inject(AsignacionTurnoService);
  private readonly http = inject(HttpClient);

  activeTab: Pestana = 'asistencias';

  asistencias: Asistencia[] = [];
  auditorias: AuditoriaAsistencia[] = [];
  auditoriasAccesos: AuditoriaAcceso[] = [];
  trabajadores: Usuario[] = [];

  loading = true;
  loadingAuditoria = false;
  loadingAccesos = false;

  // Filtros y paginación: los resuelve el servidor (por defecto, los últimos 30 días)
  filtroTexto = '';
  filtroEstado = '';
  filtroDesde = haceDias(30);
  filtroHasta = hoyLocal();
  pagina = 0;
  readonly tamanoPagina = 25;
  total = 0;
  totalPaginas = 0;
  private esperaTexto?: ReturnType<typeof setTimeout>;

  // Modal Corrección (Actualización)
  showModal = false;
  selectedAsistencia: Asistencia | null = null;
  form: CorreccionRequest = this.formCorreccionVacio();

  // Modal Nueva Asistencia Manual (RF17)
  showCreateModal = false;
  createForm: NuevaAsistenciaRequest = this.formNuevaVacio();
  // Turnos del trabajador en la fecha elegida (si hay varios, el supervisor elige a cuál corresponde)
  turnosDelDia: AsignacionTurno[] = [];

  // Registro de ausencias por rango (vacaciones, descanso médico, licencias...)
  showAusenciaModal = false;
  guardandoAusencia = false;
  ausenciaForm: AusenciaRequest = this.formAusenciaVacio();

  readonly estados: EstadoAsistencia[] = ['PUNTUAL', 'TARDANZA', 'FALTA', 'JUSTIFICADO'];
  readonly tiposAusencia: { codigo: TipoAusencia; nombre: string }[] = [
    { codigo: 'V', nombre: 'Vacaciones' },
    { codigo: 'DM', nombre: 'Descanso médico' },
    { codigo: 'CITT', nombre: 'Certificado de incapacidad temporal' },
    { codigo: 'LS', nombre: 'Licencia sin goce de haber' },
    { codigo: 'F', nombre: 'Feriado gozado' }
  ];

  // Sustento PDF que se adjunta en los modales de asistencia manual
  archivoSustento: File | null = null;
  errorArchivo = '';
  arrastrando = false;
  guardando = false;
  private readonly MAX_PDF = 5 * 1024 * 1024;

  message = '';
  isError = false;

  ngOnInit(): void {
    this.retrieveAsistencias();
    this.retrieveTrabajadores();
  }

  ngOnDestroy(): void {
    clearTimeout(this.esperaTexto);
  }

  // --- LISTADO PAGINADO ---
  retrieveAsistencias(): void {
    this.loading = true;
    this.asistenciaService.buscar({
      desde: this.filtroDesde, hasta: this.filtroHasta, estado: this.filtroEstado,
      texto: this.filtroTexto, pagina: this.pagina, tamano: this.tamanoPagina
    }).subscribe({
      next: (p) => {
        this.asistencias = p.contenido;
        this.total = p.total;
        this.totalPaginas = p.totalPaginas;
        this.loading = false;
      },
      error: (e) => {
        this.loading = false;
        this.toast.errorHttp(e, 'No se pudieron cargar las asistencias.');
      }
    });
  }

  /** Un filtro cambió: se vuelve a la primera página. */
  filtrar(): void {
    this.pagina = 0;
    this.retrieveAsistencias();
  }

  // El buscador espera a que se deje de escribir para no consultar en cada tecla
  filtrarTexto(): void {
    clearTimeout(this.esperaTexto);
    this.esperaTexto = setTimeout(() => this.filtrar(), 400);
  }

  irAPagina(p: number): void {
    if (p < 0 || p >= this.totalPaginas || p === this.pagina) return;
    this.pagina = p;
    this.retrieveAsistencias();
  }

  get rangoMostrado(): string {
    if (this.total === 0) return '0';
    const desde = this.pagina * this.tamanoPagina + 1;
    return `${desde}–${Math.min(desde + this.tamanoPagina - 1, this.total)}`;
  }

  retrieveTrabajadores(): void {
    this.http.get<Usuario[]>(`${environment.apiUrl}/users?tipo=personal`).subscribe({
      next: (data) => this.trabajadores = data,
      error: (e) => console.error(e)
    });
  }

  retrieveAuditoria(): void {
    this.loadingAuditoria = true;
    this.asistenciaService.getAuditoria().subscribe({
      next: (data) => {
        this.auditorias = data;
        this.loadingAuditoria = false;
      },
      error: (e) => {
        console.error('Error al cargar auditoría inmutable', e);
        this.loadingAuditoria = false;
      }
    });
  }

  retrieveAuditoriasAccesos(): void {
    this.loadingAccesos = true;
    this.http.get<AuditoriaAcceso[]>(`${environment.apiUrl}/auth/auditoria-accesos`).subscribe({
      next: (data) => {
        this.auditoriasAccesos = data;
        this.loadingAccesos = false;
      },
      error: (e) => {
        console.error('Error al cargar auditoría de accesos', e);
        this.loadingAccesos = false;
      }
    });
  }

  switchTab(tab: Pestana): void {
    this.activeTab = tab;
    if (tab === 'auditoria') {
      this.retrieveAuditoria();
    } else if (tab === 'accesos') {
      this.retrieveAuditoriasAccesos();
    }
  }

  // --- MODAL CORRECCIÓN ---
  openModal(asistencia: Asistencia): void {
    this.selectedAsistencia = asistencia;
    this.form = {
      horaEntrada: asistencia.horaEntrada || '',
      horaSalida: asistencia.horaSalida || '',
      estado: asistencia.estado || 'PUNTUAL',
      tipoAusencia: asistencia.tipoAusencia || null,
      observacion: asistencia.observacion || '',
      motivoCambio: ''
    };
    this.message = '';
    this.isError = false;
    this.quitarArchivo();
    this.showModal = true;
  }

  closeModal(): void {
    this.showModal = false;
    this.selectedAsistencia = null;
  }

  saveModificacion(): void {
    if (!this.selectedAsistencia) return;
    if (!this.form.motivoCambio.trim()) {
      this.isError = true;
      this.message = 'Debe ingresar un motivo de justificación (auditoría obligatoria).';
      return;
    }

    this.guardando = true;
    const id = this.selectedAsistencia.id;
    this.asistenciaService.updateManual(id, this.form).subscribe({
      next: (res) => {
        this.adjuntarSustento(id, res, () => {
          this.closeModal();
          this.retrieveAsistencias();
          if (this.activeTab === 'auditoria') {
            this.retrieveAuditoria();
          }
        });
      },
      error: (err) => {
        this.guardando = false;
        this.isError = true;
        this.message = mensajeDeError(err, 'Error al modificar la asistencia.');
      }
    });
  }

  // --- MODAL NUEVA ASISTENCIA MANUAL (RF17) ---
  openCreateModal(): void {
    this.createForm = this.formNuevaVacio();
    this.createForm.usuarioId = this.trabajadores[0]?.id ?? null;
    this.message = '';
    this.isError = false;
    this.quitarArchivo();
    this.showCreateModal = true;
    this.cargarTurnosDelDia();
  }

  closeCreateModal(): void {
    this.showCreateModal = false;
  }

  /** Turnos del trabajador en la fecha del formulario (para elegir a cuál corresponde el registro). */
  cargarTurnosDelDia(): void {
    this.turnosDelDia = [];
    this.createForm.asignacionId = null;
    const { usuarioId, fecha } = this.createForm;
    if (!usuarioId || !fecha) return;
    this.asignacionService.getByUsuario(usuarioId).subscribe({
      next: (asignaciones) => {
        this.turnosDelDia = asignaciones.filter(a => a.fecha === fecha)
          .sort((x, y) => x.turno.horaInicio.localeCompare(y.turno.horaInicio));
        if (this.turnosDelDia.length === 1) {
          this.createForm.asignacionId = this.turnosDelDia[0].id;
        }
      },
      error: () => this.turnosDelDia = []
    });
  }

  saveNuevaAsistencia(): void {
    if (!this.createForm.usuarioId) {
      this.toast.aviso('Debe seleccionar un trabajador.');
      return;
    }
    if (!this.createForm.fecha) {
      this.toast.aviso('Debe indicar la fecha.');
      return;
    }
    if (this.turnosDelDia.length > 1 && !this.createForm.asignacionId) {
      this.isError = true;
      this.message = 'Ese día el trabajador tiene varios turnos: elija a cuál corresponde este registro.';
      return;
    }
    if (!this.createForm.motivoJustificacion.trim()) {
      this.isError = true;
      this.message = 'El motivo de justificación es mandatorio para registro manual.';
      return;
    }

    this.guardando = true;
    this.asistenciaService.createManual(this.createForm).subscribe({
      next: (res) => {
        this.adjuntarSustento(res.id, res.mensaje, () => {
          this.closeCreateModal();
          this.retrieveAsistencias();
        });
      },
      error: (err) => {
        this.guardando = false;
        this.isError = true;
        this.message = mensajeDeError(err, 'Error al registrar la asistencia manual.');
      }
    });
  }

  // --- SUSTENTO PDF ---
  elegirArchivo(event: Event): void {
    const input = event.target as HTMLInputElement;
    this.validarArchivo(input.files?.[0] || null);
    input.value = '';
  }

  soltarArchivo(event: DragEvent): void {
    event.preventDefault();
    this.arrastrando = false;
    this.validarArchivo(event.dataTransfer?.files?.[0] || null);
  }

  private validarArchivo(archivo: File | null): void {
    this.errorArchivo = '';
    if (!archivo) return;
    const esPdf = archivo.type === 'application/pdf' || archivo.name.toLowerCase().endsWith('.pdf');
    if (!esPdf) {
      this.errorArchivo = 'Solo se aceptan archivos PDF.';
      return;
    }
    if (archivo.size > this.MAX_PDF) {
      this.errorArchivo = `El archivo pesa ${this.tamanoLegible(archivo.size)}; el máximo es 5 MB.`;
      return;
    }
    this.archivoSustento = archivo;
  }

  quitarArchivo(): void {
    this.archivoSustento = null;
    this.errorArchivo = '';
    this.arrastrando = false;
  }

  tamanoLegible(bytes: number): string {
    return bytes < 1024 * 1024 ? `${Math.max(1, Math.round(bytes / 1024))} KB` : `${(bytes / 1024 / 1024).toFixed(1)} MB`;
  }

  // Sube el PDF (si hay) después de guardar la asistencia y luego cierra el modal
  private adjuntarSustento(id: number, mensaje: string, alTerminar: () => void): void {
    if (!this.archivoSustento || !id) {
      this.guardando = false;
      this.toast.exito(mensaje);
      alTerminar();
      return;
    }
    this.asistenciaService.subirSustento(id, this.archivoSustento).subscribe({
      next: () => {
        this.guardando = false;
        this.toast.exito(mensaje + '\nSustento PDF adjuntado.');
        alTerminar();
      },
      error: (err) => {
        this.guardando = false;
        this.toast.aviso(mensaje + '\nPero el PDF no se pudo subir: ' + mensajeDeError(err, 'error desconocido')
          + '. Puedes adjuntarlo con "Corregir".');
        alTerminar();
      }
    });
  }

  verSustento(asistencia: Asistencia): void {
    this.asistenciaService.descargarSustento(asistencia.id).subscribe({
      next: (blob) => {
        const url = window.URL.createObjectURL(blob);
        window.open(url, '_blank');
        setTimeout(() => window.URL.revokeObjectURL(url), 60000);
      },
      error: () => this.toast.error('No se pudo abrir el sustento.')
    });
  }

  nombreTipo(codigo: string): string {
    return this.tiposAusencia.find(t => t.codigo === codigo)?.nombre || codigo;
  }

  // --- MODAL AUSENCIA POR RANGO ---
  openAusenciaModal(): void {
    this.ausenciaForm = this.formAusenciaVacio();
    this.message = '';
    this.isError = false;
    this.showAusenciaModal = true;
  }

  closeAusenciaModal(): void {
    this.showAusenciaModal = false;
  }

  saveAusencia(): void {
    if (this.ausenciaForm.hasta < this.ausenciaForm.desde) {
      this.isError = true;
      this.message = 'La fecha "Hasta" no puede ser anterior a "Desde".';
      return;
    }
    this.guardandoAusencia = true;
    this.asistenciaService.registrarAusencia(this.ausenciaForm).subscribe({
      next: (res) => {
        this.guardandoAusencia = false;
        this.toast.exito(res);
        this.closeAusenciaModal();
        this.retrieveAsistencias();
      },
      error: (err) => {
        this.guardandoAusencia = false;
        this.isError = true;
        this.message = mensajeDeError(err, 'Error al registrar la ausencia.');
      }
    });
  }

  // --- Formularios vacíos ---
  private formCorreccionVacio(): CorreccionRequest {
    return { horaEntrada: '', horaSalida: '', estado: 'PUNTUAL', tipoAusencia: null, observacion: '', motivoCambio: '' };
  }

  private formNuevaVacio(): NuevaAsistenciaRequest {
    return {
      usuarioId: null, asignacionId: null, fecha: hoyLocal(), horaEntrada: '07:00:00', horaSalida: '15:00:00',
      estado: 'PUNTUAL', tipoAusencia: null, observacion: '', motivoJustificacion: ''
    };
  }

  private formAusenciaVacio(): AusenciaRequest {
    const hoy = hoyLocal();
    return { usuarioId: null, tipoAusencia: 'V', desde: hoy, hasta: hoy, motivo: '', observacion: '' };
  }
}
