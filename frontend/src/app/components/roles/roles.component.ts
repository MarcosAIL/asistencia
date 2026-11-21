import { Privilegio, Rol } from '../../models/dominio';
import { ToastService } from '../../services/toast.service';
import { Component, inject } from '@angular/core';
import { CommonModule } from '@angular/common';
import { HttpClient } from '@angular/common/http';
import { FormsModule } from '@angular/forms';
import { environment } from '../../../environments/environment';

@Component({
  selector: 'app-roles',
  standalone: true,
  imports: [CommonModule, FormsModule],
  templateUrl: './roles.component.html',
  styleUrl: './roles.component.css'
})
export class RolesComponent {
  private readonly toast = inject(ToastService);
  roles: Rol[] = [];
  loading = true;
  error = '';
  
  showModal = false;
  nuevoRol = {
    nombre: 'ROLE_'
  };

  showPermissionsModal = false;
  selectedRole: Rol | null = null;
  privilegiosList: Privilegio[] = [];
  selectedPrivileges: number[] = [];

  constructor(private http: HttpClient) {}

  ngOnInit(): void {
    this.fetchRoles();
    this.fetchPrivilegios();
  }

  fetchRoles(): void {
    this.loading = true;
    this.http.get<Rol[]>(`${environment.apiUrl}/roles`).subscribe({
      next: (data) => {
        this.roles = data;
        this.loading = false;
      },
      error: (err) => {
        this.error = 'No se pudieron cargar los roles.';
        this.loading = false;
      }
    });
  }

  fetchPrivilegios(): void {
    this.http.get<Privilegio[]>(`${environment.apiUrl}/roles/privilegios`).subscribe({
      next: (data) => {
        this.privilegiosList = data;
      },
      error: (err) => {
        console.error('Error cargando privilegios', err);
      }
    });
  }

  openModal(): void {
    this.nuevoRol = { nombre: 'ROLE_' };
    this.showModal = true;
  }

  closeModal(): void {
    this.showModal = false;
  }

  saveRol(): void {
    if (!this.nuevoRol.nombre || this.nuevoRol.nombre === 'ROLE_') return;
    
    // Ensure uppercase format
    this.nuevoRol.nombre = this.nuevoRol.nombre.toUpperCase();
    if (!this.nuevoRol.nombre.startsWith('ROLE_')) {
      this.nuevoRol.nombre = 'ROLE_' + this.nuevoRol.nombre;
    }

    this.http.post(`${environment.apiUrl}/roles`, this.nuevoRol, { responseType: 'text' }).subscribe({
      next: (msg) => {
        this.closeModal();
        this.fetchRoles();
      },
      error: (err) => {
        this.toast.errorHttp(err, 'Error al guardar el rol');
      }
    });
  }

  openPermissionsModal(rol: Rol): void {
    this.selectedRole = rol;
    this.selectedPrivileges = rol.privilegios ? rol.privilegios.map((p) => p.id) : [];
    this.showPermissionsModal = true;
  }

  closePermissionsModal(): void {
    this.showPermissionsModal = false;
    this.selectedRole = null;
  }

  togglePrivilege(privilegioId: number, event: Event): void {
    if ((event.target as HTMLInputElement).checked) {
      if (!this.selectedPrivileges.includes(privilegioId)) {
        this.selectedPrivileges.push(privilegioId);
      }
    } else {
      this.selectedPrivileges = this.selectedPrivileges.filter(id => id !== privilegioId);
    }
  }

  savePermissions(): void {
    if (!this.selectedRole) return;
    
    this.http.put(`${environment.apiUrl}/roles/${this.selectedRole.id}/privilegios`, this.selectedPrivileges, { responseType: 'text' }).subscribe({
      next: (msg) => {
        this.closePermissionsModal();
        this.fetchRoles();
      },
      error: (err) => {
        this.toast.errorHttp(err, 'Error al actualizar permisos');
      }
    });
  }
}
