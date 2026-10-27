import { Component, OnInit } from '@angular/core';
import { CommonModule } from '@angular/common';
import { HttpClient } from '@angular/common/http';
import { RouterModule } from '@angular/router';
import { environment } from '../../../environments/environment';

@Component({
  selector: 'app-dashboard-home',
  standalone: true,
  imports: [CommonModule, RouterModule],
  templateUrl: './dashboard-home.component.html',
  styleUrl: './dashboard-home.component.css'
})
export class DashboardHomeComponent implements OnInit {
  totalTrabajadores = 0;
  asistenciasHoy = 0;
  tardanzasHoy = 0;
  sinAreaCount = 0;
  usuariosSinArea: any[] = [];

  loading = true;

  constructor(private http: HttpClient) {}

  ngOnInit(): void {
    this.cargarMetricas();
  }

  cargarMetricas(): void {
    this.loading = true;
    const hoyStr = new Date().toISOString().split('T')[0];

    // 1. Total Personal
    this.http.get<any[]>(`${environment.apiUrl}/users?tipo=personal`).subscribe({
      next: (users) => {
        this.totalTrabajadores = users.length;
      },
      error: () => {}
    });

    // 2. Personal Sin Área Asignada (RF05)
    this.http.get<any[]>(`${environment.apiUrl}/users/sin-area`).subscribe({
      next: (sinArea) => {
        this.usuariosSinArea = sinArea;
        this.sinAreaCount = sinArea.length;
      },
      error: () => {}
    });

    // 3. Asistencias y Tardanzas de Hoy
    this.http.get<any[]>(`${environment.apiUrl}/asistencias`).subscribe({
      next: (asistencias) => {
        const asistenciasDeHoy = asistencias.filter(a => a.fecha === hoyStr);
        this.asistenciasHoy = asistenciasDeHoy.length;
        this.tardanzasHoy = asistenciasDeHoy.filter(a => a.estado === 'TARDANZA').length;
        this.loading = false;
      },
      error: () => {
        this.loading = false;
      }
    });
  }
}
