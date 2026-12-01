import { Rol, Usuario } from '../../models/dominio';
import { ToastService } from '../../services/toast.service';
import { Component, inject } from '@angular/core';
import { CommonModule } from '@angular/common';
import { HttpClient } from '@angular/common/http';
import { FormsModule } from '@angular/forms';
import { environment } from '../../../environments/environment';

interface FormUsuarioSistema {
  nombres: string;
  apellidos: string;
  dni: string;
  telefono: string;
  username: string;
  password: string;
  roles: Rol[];
}

@Component({
  selector: 'app-users',
  standalone: true,
  imports: [CommonModule, FormsModule],
  templateUrl: './users.component.html',
  styleUrl: './users.component.css'
})
export class UsersComponent {
  private readonly toast = inject(ToastService);
  users: Usuario[] = [];
  rolesList: Rol[] = [];
  loading = true;
  error = '';
  
  showModal = false;
  nuevoUsuario: FormUsuarioSistema = {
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
    this.http.get<Usuario[]>(`${environment.apiUrl}/users?tipo=sistema`).subscribe({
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
    this.http.get<Rol[]>(`${environment.apiUrl}/roles`).subscribe({
      next: (data) => {
        this.rolesList = data.filter((r) => r.nombre === 'ROLE_ADMIN' || r.nombre === 'ROLE_SUPERVISOR');
      },
      error: (err) => {
        console.error('Error cargando roles', err);
      }
    });
  }

  openModal(user?: Usuario): void {
    if (user) {
      this.isEditMode = true;
      this.editingUserId = user.id;
      this.usuarioOriginal = user;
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

  // Cuenta bloqueada por intentos fallidos de login (se desbloquea al guardar el usuario)
  estaBloqueado(user: { bloqueadoHasta?: string | null }): boolean {
    return !!user.bloqueadoHasta && new Date(user.bloqueadoHasta).getTime() > Date.now();
  }

  // Usuario que se está editando: sus datos de trabajo (áreas, descanso, contrato...) se gestionan en
  // Personal y se reenvían tal cual para no borrarlos al guardar desde esta pantalla
  private usuarioOriginal: Usuario | null = null;

  private datosLaborales(u: Usuario | null): Record<string, unknown> {
    if (!u) return {};
    return {
      diaDescanso: u.diaDescanso ?? null,
      fechaIngreso: u.fechaIngreso ?? null,
      tipoContrato: u.tipoContrato ?? null,
      banco: u.banco ?? null,
      numeroCuenta: u.numeroCuenta ?? null,
      regimenPensionario: u.regimenPensionario ?? null,
      areas: (u.areas ?? []).map((a) => ({ id: a.id }))
    };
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
      const cuerpo = { ...this.datosLaborales(this.usuarioOriginal), ...this.nuevoUsuario };
      this.http.put(`${environment.apiUrl}/users/${this.editingUserId}`, cuerpo, { responseType: 'text' }).subscribe({
        next: (msg) => {
          this.closeModal();
          this.fetchUsers();
        },
        error: (err) => {
          this.toast.errorHttp(err, 'Error al actualizar el usuario');
        }
      });
    } else {
      this.http.post(`${environment.apiUrl}/users`, this.nuevoUsuario, { responseType: 'text' }).subscribe({
        next: (msg) => {
          this.closeModal();
          this.fetchUsers();
        },
        error: (err) => {
          this.toast.errorHttp(err, 'Error al guardar el usuario');
        }
      });
    }
  }

  toggleStatus(user: Usuario): void {
    this.http.put(`${environment.apiUrl}/users/${user.id}/status`, !user.activo).subscribe({
      next: () => {
        user.activo = !user.activo;
      },
      error: (err) => {
        this.toast.error('Error al cambiar el estado');
      }
    });
  }

  deleteUser(user: Usuario): void {
    if (confirm(`¿Estás seguro de que deseas eliminar al usuario ${user.username}?`)) {
      this.http.delete(`${environment.apiUrl}/users/${user.id}`, { responseType: 'text' }).subscribe({
        next: () => {
          this.fetchUsers();
        },
        error: (err) => {
          this.toast.error('Error al eliminar el usuario');
        }
      });
    }
  }
}
