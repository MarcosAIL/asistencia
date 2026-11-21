import { Component, OnInit } from '@angular/core';
import { CommonModule } from '@angular/common';
import { HttpClient } from '@angular/common/http';
import { RouterModule } from '@angular/router';
import { environment } from '../../../environments/environment';
import { Asistencia, Pagina, Usuario } from '../../models/dominio';
import { hoyLocal } from '../../helpers/fechas';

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
  usuariosSinArea: Usuario[] = [];

  loading = true;

  constructor(private http: HttpClient) {}

  ngOnInit(): void {
    this.cargarMetricas();
  }

  cargarMetricas(): void {
    this.loading = true;
    const hoy = hoyLocal();

    // 1. Total Personal
    this.http.get<Usuario[]>(`${environment.apiUrl}/users?tipo=personal`).subscribe({
      next: (users) => this.totalTrabajadores = users.length,
      error: () => {}
    });

    // 2. Personal Sin Área Asignada (RF05)
    this.http.get<Usuario[]>(`${environment.apiUrl}/users/sin-area`).subscribe({
      next: (sinArea) => {
        this.usuariosSinArea = sinArea;
        this.sinAreaCount = sinArea.length;
      },
      error: () => {}
    });

    // 3. Asistencias y tardanzas de hoy: solo se pide el total (una fila), no todo el historial
    const base = `${environment.apiUrl}/asistencias?desde=${hoy}&hasta=${hoy}&tamano=1`;
    this.http.get<Pagina<Asistencia>>(`${base}&estado=TARDANZA`).subscribe({
      next: (p) => this.tardanzasHoy = p.total,
      error: () => {}
    });
    this.http.get<Pagina<Asistencia>>(base).subscribe({
      next: (p) => {
        this.asistenciasHoy = p.total;
        this.loading = false;
      },
      error: () => this.loading = false
    });
  }
}
