import { UsuarioSesion } from '../../models/dominio';
import { Component, OnInit, OnDestroy } from '@angular/core';
import { CommonModule } from '@angular/common';
import { RouterModule, Router } from '@angular/router';
import { AuthService } from '../../services/auth.service';
import { IncidenciaService, Incidencia } from '../../services/incidencia.service';

@Component({
  selector: 'app-dashboard',
  standalone: true,
  imports: [CommonModule, RouterModule],
  templateUrl: './dashboard.component.html',
  styleUrl: './dashboard.component.css'
})
export class DashboardComponent implements OnInit, OnDestroy {
  currentUser: UsuarioSesion | null = null;
  totalAlertas: number = 0;
  alertasRecientes: Incidencia[] = [];
  mostrarDropdownAlertas: boolean = false;
  // Menú lateral abierto (solo se usa en el celular)
  menuAbierto = false;
  private timerAlertas?: ReturnType<typeof setInterval>;

  constructor(
    private authService: AuthService,
    private incidenciaService: IncidenciaService,
    private router: Router
  ) { }

  ngOnInit(): void {
    this.currentUser = this.authService.getUser();
    if (!this.currentUser) {
      this.router.navigate(['/login']);
      return;
    }
    if (this.isSupervisorOrAdmin()) {
      this.cargarAlertas();
      this.timerAlertas = setInterval(() => this.cargarAlertas(), 30000);
    }
  }

  ngOnDestroy(): void {
    if (this.timerAlertas) {
      clearInterval(this.timerAlertas);
    }
  }

  cargarAlertas(): void {
    this.incidenciaService.getResumen().subscribe({
      next: (res) => {
        this.totalAlertas = res.totalPendientes;
        this.alertasRecientes = res.ultimas || [];
      },
      error: (e) => console.error('Error al consultar alertas en dashboard', e)
    });
  }

  toggleDropdownAlertas(): void {
    this.mostrarDropdownAlertas = !this.mostrarDropdownAlertas;
  }

  cerrarMenu(): void {
    this.menuAbierto = false;
  }

  cerrarDropdownAlertas(): void {
    this.mostrarDropdownAlertas = false;
  }

  hasRole(role: string): boolean {
    if (!this.currentUser || !this.currentUser.roles) return false;
    return this.currentUser.roles.includes(role);
  }

  isSupervisorOrAdmin(): boolean {
    return this.hasRole('ROLE_ADMIN') || this.hasRole('ROLE_SUPERVISOR');
  }

  isAdmin(): boolean {
    return this.hasRole('ROLE_ADMIN');
  }

  cambiarPassword(): void {
    this.menuAbierto = false;
    this.authService.abrirCambioPassword();
  }

  logout(): void {
    this.authService.logout();
    this.router.navigate(['/login']);
  }
}
