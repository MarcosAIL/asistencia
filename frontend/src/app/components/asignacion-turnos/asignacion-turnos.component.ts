import { Component, OnInit } from '@angular/core';
import { CommonModule } from '@angular/common';
import { FormsModule } from '@angular/forms';
import { HttpClient } from '@angular/common/http';
import { AsignacionTurnoService } from '../../services/asignacion-turno.service';
import { TurnoService } from '../../services/turno.service';

@Component({
  selector: 'app-asignacion-turnos',
  standalone: true,
  imports: [CommonModule, FormsModule],
  templateUrl: './asignacion-turnos.component.html',
  styleUrls: ['./asignacion-turnos.component.css']
})
export class AsignacionTurnosComponent implements OnInit {
  asignaciones: any[] = [];
  usuarios: any[] = [];
  turnos: any[] = [];
  
  form: any = {
    usuarioId: null,
    turnoId: null,
    fecha: null
  };
  
  message = '';

  constructor(
    private asignacionService: AsignacionTurnoService,
    private turnoService: TurnoService,
    private http: HttpClient
  ) {}

  ngOnInit(): void {
    this.retrieveAsignaciones();
    this.retrieveUsuarios();
    this.retrieveTurnos();
  }

  retrieveAsignaciones(): void {
    this.asignacionService.getAll().subscribe({
      next: (data) => {
        this.asignaciones = data;
      },
      error: (e) => console.error(e)
    });
  }

  retrieveUsuarios(): void {
    this.http.get<any[]>('http://localhost:8080/api/users').subscribe({
      next: (data) => {
        this.usuarios = data;
      },
      error: (e) => console.error(e)
    });
  }

  retrieveTurnos(): void {
    this.turnoService.getAll().subscribe({
      next: (data) => {
        this.turnos = data;
      },
      error: (e) => console.error(e)
    });
  }

  saveAsignacion(): void {
    this.asignacionService.create(this.form).subscribe({
      next: (res) => {
        this.message = res;
        this.resetForm();
        this.retrieveAsignaciones();
      },
      error: (e) => console.error(e)
    });
  }

  deleteAsignacion(id: number): void {
    if(confirm('¿Estás seguro de eliminar esta asignación?')) {
      this.asignacionService.delete(id).subscribe({
        next: (res) => {
          this.message = res;
          this.retrieveAsignaciones();
        },
        error: (e) => console.error(e)
      });
    }
  }

  resetForm(): void {
    this.form = {
      usuarioId: null,
      turnoId: null,
      fecha: null
    };
  }
}
