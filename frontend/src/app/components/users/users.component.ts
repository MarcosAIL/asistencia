import { Component } from '@angular/core';
import { CommonModule } from '@angular/common';
import { HttpClient } from '@angular/common/http';
import { FormsModule } from '@angular/forms';
import { environment } from '../../../environments/environment';

@Component({
  selector: 'app-users',
  standalone: true,
  imports: [CommonModule, FormsModule],
  templateUrl: './users.component.html',
  styleUrl: './users.component.css'
})
export class UsersComponent {
  users: any[] = [];
  rolesList: any[] = [];
  loading = true;
  error = '';
  
  showModal = false;
  nuevoUsuario: any = {
    nombres: '',
    apellidos: '',
    dni: '',
    telefono: '',
    username: '',
    password: '',
    roles: []
  };
  selectedRoleId: string = '';

  isEditMode = false;
  editingUserId: number | null = null;

  constructor(private http: HttpClient) {}

  ngOnInit(): void {
    this.fetchUsers();
    this.fetchRoles();
  }

  fetchUsers(): void {
    this.http.get<any[]>(`${environment.apiUrl}/users?tipo=sistema`).subscribe({
      next: (data) => {
        this.users = data;
        this.loading = false;
      },
      error: (err) => {
        this.error = 'No se pudieron cargar los usuarios.';
        this.loading = false;
      }
    });
  }

  fetchRoles(): void {
    this.http.get<any[]>(`${environment.apiUrl}/roles`).subscribe({
      next: (data) => {
        this.rolesList = data.filter((r: any) => r.nombre === 'ROLE_ADMIN' || r.nombre === 'ROLE_SUPERVISOR');
      },
      error: (err) => {
        console.error('Error cargando roles', err);
      }
    });
  }

  openModal(user?: any): void {
    if (user) {
      this.isEditMode = true;
      this.editingUserId = user.id;
      this.nuevoUsuario = {
        nombres: user.nombres,
        apellidos: user.apellidos,
        dni: user.dni || '',
        telefono: user.telefono || '',
        username: user.username,
        password: '', // Leave blank for edit
        roles: [...user.roles]
      };
      if (user.roles && user.roles.length > 0) {
        this.selectedRoleId = user.roles[0].id.toString();
      } else {
        this.selectedRoleId = '';
      }
    } else {
      this.isEditMode = false;
      this.editingUserId = null;
      this.nuevoUsuario = {
        nombres: '',
        apellidos: '',
        dni: '',
        telefono: '',
        username: '',
        password: '',
        roles: []
      };
      this.selectedRoleId = '';
    }
    this.showModal = true;
  }

  closeModal(): void {
    this.showModal = false;
  }

  saveUser(): void {
    if (this.selectedRoleId) {
      const rolSeleccionado = this.rolesList.find(r => r.id.toString() === this.selectedRoleId);
      if (rolSeleccionado) {
        this.nuevoUsuario.roles = [rolSeleccionado];
      }
    } else {
      this.nuevoUsuario.roles = [];
    }

    if (this.isEditMode && this.editingUserId) {
      this.http.put(`${environment.apiUrl}/users/${this.editingUserId}`, this.nuevoUsuario, { responseType: 'text' }).subscribe({
        next: (msg) => {
          this.closeModal();
          this.fetchUsers();
        },
        error: (err) => {
          alert(err.error || 'Error al actualizar el usuario');
        }
      });
    } else {
      this.http.post(`${environment.apiUrl}/users`, this.nuevoUsuario, { responseType: 'text' }).subscribe({
        next: (msg) => {
          this.closeModal();
          this.fetchUsers();
        },
        error: (err) => {
          alert(err.error || 'Error al guardar el usuario');
        }
      });
    }
  }

  toggleStatus(user: any): void {
    this.http.put(`${environment.apiUrl}/users/${user.id}/status`, !user.activo).subscribe({
      next: () => {
        user.activo = !user.activo;
      },
      error: (err) => {
        alert('Error al cambiar el estado');
      }
    });
  }

  deleteUser(user: any): void {
    if (confirm(`¿Estás seguro de que deseas eliminar al usuario ${user.username}?`)) {
      this.http.delete(`${environment.apiUrl}/users/${user.id}`, { responseType: 'text' }).subscribe({
        next: () => {
          this.fetchUsers();
        },
        error: (err) => {
          alert('Error al eliminar el usuario');
        }
      });
    }
  }
}
