import { Component, OnInit } from '@angular/core';
import { CommonModule } from '@angular/common';
import { IncidenciaService } from '../../services/incidencia.service';

@Component({
  selector: 'app-incidencias',
  standalone: true,
  imports: [CommonModule],
  templateUrl: './incidencias.component.html'
})
export class IncidenciasComponent implements OnInit {
  incidencias: any[] = [];
  loading = true;

  constructor(private incidenciaService: IncidenciaService) {}

  ngOnInit(): void {
    this.retrieveIncidencias();
  }

  retrieveIncidencias(): void {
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
}
