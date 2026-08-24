import { Component, OnInit } from '@angular/core';
import { CommonModule } from '@angular/common';
import { FormsModule } from '@angular/forms';
import { AsistenciaService } from '../../services/asistencia.service';

@Component({
  selector: 'app-asistencias-manuales',
  standalone: true,
  imports: [CommonModule, FormsModule],
  templateUrl: './asistencias-manuales.component.html'
})
export class AsistenciasManualesComponent implements OnInit {
  asistencias: any[] = [];
  loading = true;

  showModal = false;
  selectedAsistencia: any = null;
  form: any = {
    horaEntrada: '',
    horaSalida: '',
    estado: '',
    motivoCambio: ''
  };
  
  message = '';
  isError = false;

  constructor(private asistenciaService: AsistenciaService) {}

  ngOnInit(): void {
    this.retrieveAsistencias();
  }

  retrieveAsistencias(): void {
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

  openModal(asistencia: any): void {
    this.selectedAsistencia = asistencia;
    this.form = {
      horaEntrada: asistencia.horaEntrada,
      horaSalida: asistencia.horaSalida,
      estado: asistencia.estado,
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
      this.message = 'Debe ingresar un motivo de justificación (Auditoría obligatoria).';
      return;
    }

    this.asistenciaService.updateManual(this.selectedAsistencia.id, this.form).subscribe({
      next: (res) => {
        alert(res);
        this.closeModal();
        this.retrieveAsistencias();
      },
      error: (err) => {
        this.isError = true;
        this.message = err.error || 'Error al modificar la asistencia.';
      }
    });
  }
}
