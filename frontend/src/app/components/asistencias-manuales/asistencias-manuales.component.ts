import { Component, OnInit } from '@angular/core';
import { CommonModule } from '@angular/common';
import { FormsModule } from '@angular/forms';
import { HttpClient } from '@angular/common/http';
import { AsistenciaService } from '../../services/asistencia.service';
import { environment } from '../../../environments/environment';

@Component({
  selector: 'app-asistencias-manuales',
  standalone: true,
  imports: [CommonModule, FormsModule],
  templateUrl: './asistencias-manuales.component.html'
})
export class AsistenciasManualesComponent implements OnInit {
  activeTab: 'asistencias' | 'auditoria' | 'accesos' = 'asistencias';

  asistencias: any[] = [];
  auditorias: any[] = [];
  auditoriasAccesos: any[] = [];
  trabajadores: any[] = [];
  
  loading = true;
  loadingAuditoria = false;
  loadingAccesos = false;

  // Filtros
  filtroTexto = '';
  filtroEstado = '';

  // Modal Corrección (Actualización)
  showModal = false;
  selectedAsistencia: any = null;
  form: any = {
    horaEntrada: '',
    horaSalida: '',
    estado: 'PUNTUAL',
    motivoCambio: ''
  };

  // Modal Nueva Asistencia Manual (RF17)
  showCreateModal = false;
  createForm: any = {
    usuarioId: null,
    fecha: new Date().toISOString().split('T')[0],
    horaEntrada: '07:00:00',
    horaSalida: '15:00:00',
    estado: 'PUNTUAL',
    motivoJustificacion: ''
  };

  // Registro de ausencias por rango (vacaciones, descanso médico, licencias...)
  showAusenciaModal = false;
  guardandoAusencia = false;
  ausenciaForm: any = {};

  tiposAusencia = [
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

  constructor(
    private asistenciaService: AsistenciaService,
    private http: HttpClient
  ) {}

  ngOnInit(): void {
    this.retrieveAsistencias();
    this.retrieveTrabajadores();
  }

  retrieveAsistencias(): void {
    this.loading = true;
    this.asistenciaService.getAll().subscribe({
      next: (data) => {
        this.asistencias = data;
        this.loading = false;
      },
      error: (e) => {
        console.error(e);
        this.loading = false;
      }
    });
  }

  retrieveTrabajadores(): void {
    this.http.get<any[]>(`${environment.apiUrl}/users?tipo=personal`).subscribe({
      next: (data) => {
        this.trabajadores = data;
      },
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
    this.http.get<any[]>(`${environment.apiUrl}/auth/auditoria-accesos`).subscribe({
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

  switchTab(tab: 'asistencias' | 'auditoria' | 'accesos'): void {
    this.activeTab = tab;
    if (tab === 'auditoria') {
      this.retrieveAuditoria();
    } else if (tab === 'accesos') {
      this.retrieveAuditoriasAccesos();
    }
  }

  // --- MODAL CORRECCIÓN ---
  openModal(asistencia: any): void {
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
    if (!this.form.motivoCambio || this.form.motivoCambio.trim() === '') {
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
        this.message = err.error || 'Error al modificar la asistencia.';
      }
    });
  }

  // --- MODAL NUEVA ASISTENCIA MANUAL (RF17) ---
  openCreateModal(): void {
    this.createForm = {
      usuarioId: this.trabajadores[0]?.id || null,
      fecha: new Date().toISOString().split('T')[0],
      horaEntrada: '07:00:00',
      horaSalida: '15:00:00',
      estado: 'PUNTUAL',
      tipoAusencia: null,
      observacion: '',
      motivoJustificacion: ''
    };
    this.message = '';
    this.isError = false;
    this.quitarArchivo();
    this.showCreateModal = true;
  }

  closeCreateModal(): void {
    this.showCreateModal = false;
  }

  saveNuevaAsistencia(): void {
    if (!this.createForm.usuarioId) {
      alert('Debe seleccionar un trabajador.');
      return;
    }
    if (!this.createForm.fecha) {
      alert('Debe indicar la fecha.');
      return;
    }
    if (!this.createForm.motivoJustificacion || this.createForm.motivoJustificacion.trim() === '') {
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
        this.message = err.error || 'Error al registrar la asistencia manual.';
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
      alert(mensaje);
      alTerminar();
      return;
    }
    this.asistenciaService.subirSustento(id, this.archivoSustento).subscribe({
      next: () => {
        this.guardando = false;
        alert(mensaje + '\nSustento PDF adjuntado.');
        alTerminar();
      },
      error: (err) => {
        this.guardando = false;
        alert(mensaje + '\nPero el PDF no se pudo subir: ' + (err.error || 'error desconocido') + '. Puedes adjuntarlo con "Corregir".');
        alTerminar();
      }
    });
  }

  verSustento(asistencia: any): void {
    this.asistenciaService.descargarSustento(asistencia.id).subscribe({
      next: (blob) => {
        const url = window.URL.createObjectURL(blob);
        window.open(url, '_blank');
        setTimeout(() => window.URL.revokeObjectURL(url), 60000);
      },
      error: () => alert('No se pudo abrir el sustento.')
    });
  }

  nombreTipo(codigo: string): string {
    return this.tiposAusencia.find(t => t.codigo === codigo)?.nombre || codigo;
  }

  // --- MODAL AUSENCIA POR RANGO ---
  openAusenciaModal(): void {
    const hoy = new Date().toISOString().split('T')[0];
    this.ausenciaForm = {
      usuarioId: null,
      tipoAusencia: 'V',
      desde: hoy,
      hasta: hoy,
      motivo: '',
      observacion: ''
    };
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
        alert(res);
        this.closeAusenciaModal();
        this.retrieveAsistencias();
      },
      error: (err) => {
        this.guardandoAusencia = false;
        this.isError = true;
        this.message = err.error || 'Error al registrar la ausencia.';
      }
    });
  }

  get asistenciasFiltradas(): any[] {
    return this.asistencias.filter(a => {
      const cumpleEstado = !this.filtroEstado || a.estado === this.filtroEstado;
      const texto = this.filtroTexto.toLowerCase();
      const nombreCompleto = `${a.usuario?.nombres || ''} ${a.usuario?.apellidos || ''} ${a.usuario?.dni || ''}`.toLowerCase();
      const cumpleTexto = !this.filtroTexto || nombreCompleto.includes(texto) || (a.fecha && a.fecha.includes(texto));
      return cumpleEstado && cumpleTexto;
    });
  }
}
