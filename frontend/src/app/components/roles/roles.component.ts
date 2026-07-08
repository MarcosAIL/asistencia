import { Component } from '@angular/core';
import { CommonModule } from '@angular/common';
import { HttpClient } from '@angular/common/http';
import { FormsModule } from '@angular/forms';

@Component({
  selector: 'app-roles',
  standalone: true,
  imports: [CommonModule, FormsModule],
  templateUrl: './roles.component.html',
  styleUrl: './roles.component.css'
})
export class RolesComponent {
  roles: any[] = [];
  loading = true;
  error = '';
  
  showModal = false;
  nuevoRol = {
    nombre: 'ROLE_'
  };

  showPermissionsModal = false;
  selectedRole: any = null;
  privilegiosList: any[] = [];
  selectedPrivileges: number[] = [];

  constructor(private http: HttpClient) {}

  ngOnInit(): void {
    this.fetchRoles();
    this.fetchPrivilegios();
  }

  fetchRoles(): void {
    this.loading = true;
    this.http.get<any[]>('http://localhost:8080/api/roles').subscribe({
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
    this.http.get<any[]>('http://localhost:8080/api/roles/privilegios').subscribe({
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

    this.http.post('http://localhost:8080/api/roles', this.nuevoRol, { responseType: 'text' }).subscribe({
      next: (msg) => {
        this.closeModal();
        this.fetchRoles();
      },
      error: (err) => {
        alert(err.error || 'Error al guardar el rol');
      }
    });
  }

  openPermissionsModal(rol: any): void {
    this.selectedRole = rol;
    this.selectedPrivileges = rol.privilegios ? rol.privilegios.map((p: any) => p.id) : [];
    this.showPermissionsModal = true;
  }

  closePermissionsModal(): void {
    this.showPermissionsModal = false;
    this.selectedRole = null;
  }

  togglePrivilege(privilegioId: number, event: any): void {
    if (event.target.checked) {
      if (!this.selectedPrivileges.includes(privilegioId)) {
        this.selectedPrivileges.push(privilegioId);
      }
    } else {
      this.selectedPrivileges = this.selectedPrivileges.filter(id => id !== privilegioId);
    }
  }

  savePermissions(): void {
    if (!this.selectedRole) return;
    
    this.http.put(`http://localhost:8080/api/roles/${this.selectedRole.id}/privilegios`, this.selectedPrivileges, { responseType: 'text' }).subscribe({
      next: (msg) => {
        this.closePermissionsModal();
        this.fetchRoles();
      },
      error: (err) => {
        alert(err.error || 'Error al actualizar permisos');
      }
    });
  }

  showNewPrivilegeModal = false;
  nuevoPrivilegio = { nombre: '', descripcion: '' };

  openNewPrivilegeModal(): void {
    this.nuevoPrivilegio = { nombre: '', descripcion: '' };
    this.showNewPrivilegeModal = true;
  }
  
  closeNewPrivilegeModal(): void {
    this.showNewPrivilegeModal = false;
  }
  
  savePrivilege(): void {
    if (!this.nuevoPrivilegio.nombre) return;
    this.nuevoPrivilegio.nombre = this.nuevoPrivilegio.nombre.toUpperCase();
    this.http.post('http://localhost:8080/api/roles/privilegios', this.nuevoPrivilegio, { responseType: 'text' }).subscribe({
      next: (msg) => {
        this.closeNewPrivilegeModal();
        this.fetchPrivilegios();
      },
      error: (err) => {
        alert(err.error || 'Error al guardar el permiso');
      }
    });
  }
}
