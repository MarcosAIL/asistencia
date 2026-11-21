import { Turno } from '../../models/dominio';
import { Component, OnInit } from '@angular/core';
import { CommonModule } from '@angular/common';
import { FormsModule } from '@angular/forms';
import { TurnoService } from '../../services/turno.service';

interface FormTurno {
  nombre: string | null;
  horaInicio: string | null;
  horaFin: string | null;
  esNocturno: boolean;
}

@Component({
  selector: 'app-turnos',
  standalone: true,
  imports: [CommonModule, FormsModule],
  templateUrl: './turnos.component.html',
  styleUrls: ['./turnos.component.css']
})
export class TurnosComponent implements OnInit {
  turnos: Turno[] = [];
  form: FormTurno = {
    nombre: null,
    horaInicio: null,
    horaFin: null,
    esNocturno: false
  };
  isEdit = false;
  currentId: number | null = null;
  message = '';

  constructor(private turnoService: TurnoService) {}

  ngOnInit(): void {
    this.retrieveTurnos();
  }

  retrieveTurnos(): void {
    this.turnoService.getAll().subscribe({
      next: (data) => {
        this.turnos = data;
      },
      error: (e) => console.error(e)
    });
  }

  saveTurno(): void {
    const data = {
      nombre: this.form.nombre ?? '',
      horaInicio: this.form.horaInicio ?? '',
      horaFin: this.form.horaFin ?? '',
      esNocturno: this.form.esNocturno
    };

    if (this.isEdit && this.currentId) {
      this.turnoService.update(this.currentId, data).subscribe({
        next: (res) => {
          this.message = res;
          this.resetForm();
          this.retrieveTurnos();
        },
        error: (e) => console.error(e)
      });
    } else {
      this.turnoService.create(data).subscribe({
        next: (res) => {
          this.message = res;
          this.resetForm();
          this.retrieveTurnos();
        },
        error: (e) => console.error(e)
      });
    }
  }

  editTurno(turno: Turno): void {
    this.isEdit = true;
    this.currentId = turno.id;
    this.form.nombre = turno.nombre;
    this.form.horaInicio = turno.horaInicio;
    this.form.horaFin = turno.horaFin;
    this.form.esNocturno = !!turno.esNocturno;
  }

  deleteTurno(id: number): void {
    if(confirm('¿Estás seguro de eliminar este turno?')) {
      this.turnoService.delete(id).subscribe({
        next: (res) => {
          this.message = res;
          this.retrieveTurnos();
        },
        error: (e) => console.error(e)
      });
    }
  }

  resetForm(): void {
    this.isEdit = false;
    this.currentId = null;
    this.form = {
      nombre: null,
      horaInicio: null,
      horaFin: null,
      esNocturno: false
    };
  }
}
