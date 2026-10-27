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
      motivoCambio: ''
    };
    this.message = '';
    this.isError = false;
    this.showModal = true;
  }

  closeModal(): void {
    this.showModal = false;
    this.selectedAsistencia = null;
  }

  saveModificacion(): void {
    if (!this.form.motivoCambio || this.form.motivoCambio.trim() === '') {
      this.isError = true;
      this.message = 'Debe ingresar un motivo de justificación (Auditoría obligatoria RF18).';
      return;
    }

    this.asistenciaService.updateManual(this.selectedAsistencia.id, this.form).subscribe({
      next: (res) => {
        alert(res);
        this.closeModal();
        this.retrieveAsistencias();
        if (this.activeTab === 'auditoria') {
          this.retrieveAuditoria();
        }
      },
      error: (err) => {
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
      motivoJustificacion: ''
    };
    this.message = '';
    this.isError = false;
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
      this.message = 'El motivo de justificación es mandatorio para registro manual (RF17/RF18).';
      return;
    }

    this.asistenciaService.createManual(this.createForm).subscribe({
      next: (res) => {
        alert(res);
        this.closeCreateModal();
        this.retrieveAsistencias();
      },
      error: (err) => {
        this.isError = true;
        this.message = err.error || 'Error al registrar la asistencia manual.';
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
