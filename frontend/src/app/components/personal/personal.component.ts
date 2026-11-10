import { Component, OnInit } from '@angular/core';
import { CommonModule } from '@angular/common';
import { HttpClient } from '@angular/common/http';
import { FormsModule } from '@angular/forms';
import { environment } from '../../../environments/environment';
import { AuthService } from '../../services/auth.service';

@Component({
  selector: 'app-personal',
  standalone: true,
  imports: [CommonModule, FormsModule],
  templateUrl: './personal.component.html',
  styleUrl: './personal.component.css'
})
export class PersonalComponent implements OnInit {
  users: any[] = [];
  rolesList: any[] = [];
  categoriasList: any[] = [];
  areasList: any[] = [];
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
    roles: [],
    categoria: null,
    areas: []
  };
  selectedRoleId: string = '';
  selectedCategoriaId: string = '';
  selectedAreaIds: number[] = [];

  diasSemana = [
    { value: 'LUNES', label: 'Lunes' },
    { value: 'MARTES', label: 'Martes (típico de volante)' },
    { value: 'MIERCOLES', label: 'Miércoles' },
    { value: 'JUEVES', label: 'Jueves' },
    { value: 'VIERNES', label: 'Viernes' },
    { value: 'SABADO', label: 'Sábado' },
    { value: 'DOMINGO', label: 'Domingo (Típico 6x1)' }
  ];

  regimenes = ['ONP', 'INTEGRA', 'PRIMA', 'PROFUTURO', 'HABITAT'];

  isEditMode = false;
  editingUserId: number | null = null;

  // Eliminar trabajadores es exclusivo del ADMIN; el supervisor solo registra y edita
  esAdmin = false;

  constructor(private http: HttpClient, private authService: AuthService) {
    this.esAdmin = this.authService.hasRole('ROLE_ADMIN');
  }

  ngOnInit(): void {
    this.fetchUsers();
    this.fetchRoles();
    this.fetchCategorias();
    this.fetchAreas();
  }

  fetchUsers(): void {
    this.http.get<any[]>(`${environment.apiUrl}/users?tipo=personal`).subscribe({
      next: (data) => {
        this.users = data;
        this.loading = false;
      },
      error: (err) => {
        this.error = 'No se pudieron cargar los trabajadores.';
        this.loading = false;
      }
    });
  }

  fetchRoles(): void {
    this.http.get<any[]>(`${environment.apiUrl}/roles`).subscribe({
      next: (data) => {
        // Filtrar para ocultar roles administrativos
        this.rolesList = data.filter((r: any) => r.nombre !== 'ROLE_ADMIN' && r.nombre !== 'ROLE_SUPERVISOR');
      },
      error: (err) => {
        console.error('Error cargando roles', err);
      }
    });
  }

  fetchCategorias(): void {
    this.http.get<any[]>(`${environment.apiUrl}/categorias`).subscribe({
      next: (data) => {
        this.categoriasList = data;
      },
      error: (err) => {
        console.error('Error cargando categorías', err);
      }
    });
  }

  fetchAreas(): void {
    this.http.get<any[]>(`${environment.apiUrl}/areas`).subscribe({
      next: (data) => {
        this.areasList = data;
      },
      error: (err) => {
        console.error('Error cargando áreas', err);
      }
    });
  }

  toggleArea(areaId: number): void {
    const idx = this.selectedAreaIds.indexOf(areaId);
    if (idx > -1) {
      this.selectedAreaIds.splice(idx, 1);
    } else {
      this.selectedAreaIds.push(areaId);
    }
  }

  isAreaSelected(areaId: number): boolean {
    return this.selectedAreaIds.includes(areaId);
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
        roles: [...user.roles],
        diaDescanso: user.diaDescanso || (user.roles?.some((r: any) => r.nombre === 'ROLE_VOLANTE') ? 'MARTES' : 'DOMINGO'),
        tipoContrato: user.tipoContrato || 'PLANILLA',
        fechaIngreso: user.fechaIngreso || null,
        banco: user.banco || '',
        numeroCuenta: user.numeroCuenta || '',
        regimenPensionario: user.regimenPensionario || null
      };
      if (user.roles && user.roles.length > 0) {
        this.selectedRoleId = user.roles[0].id.toString();
      } else {
        this.selectedRoleId = '';
      }
      this.selectedCategoriaId = user.categoria ? user.categoria.id.toString() : '';
      this.selectedAreaIds = user.areas ? user.areas.map((a: any) => a.id) : [];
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
        roles: [],
        diaDescanso: 'DOMINGO',
        tipoContrato: 'PLANILLA',
        fechaIngreso: null,
        banco: '',
        numeroCuenta: '',
        regimenPensionario: null
      };
      this.selectedRoleId = '';
      this.selectedCategoriaId = '';
      this.selectedAreaIds = [];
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

    // Vincular Categoría
    if (this.selectedCategoriaId) {
      this.nuevoUsuario.categoria = { id: Number(this.selectedCategoriaId) };
    } else {
      this.nuevoUsuario.categoria = null;
    }

    if (!this.nuevoUsuario.fechaIngreso) this.nuevoUsuario.fechaIngreso = null;
    if (this.nuevoUsuario.tipoContrato === 'RH') this.nuevoUsuario.regimenPensionario = null;

    // Vincular Áreas
    this.nuevoUsuario.areas = this.selectedAreaIds.map(id => ({ id }));

    if (this.isEditMode && this.editingUserId) {
      this.http.put(`${environment.apiUrl}/users/${this.editingUserId}`, this.nuevoUsuario, { responseType: 'text' }).subscribe({
        next: (msg) => {
          this.closeModal();
          this.fetchUsers();
        },
        error: (err) => {
          alert(err.error || 'Error al actualizar el trabajador');
        }
      });
    } else {
      this.http.post(`${environment.apiUrl}/users`, this.nuevoUsuario, { responseType: 'text' }).subscribe({
        next: (msg) => {
          this.closeModal();
          this.fetchUsers();
        },
        error: (err) => {
          alert(err.error || 'Error al guardar el trabajador');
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
    if (confirm(`¿Estás seguro de que deseas eliminar al trabajador ${user.nombres}?`)) {
      this.http.delete(`${environment.apiUrl}/users/${user.id}`, { responseType: 'text' }).subscribe({
        next: () => {
          this.fetchUsers();
        },
        error: (err) => {
          alert('Error al eliminar el trabajador');
        }
      });
    }
  }
}
