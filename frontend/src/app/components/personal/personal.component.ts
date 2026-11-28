import { Area, Categoria, Rol, Usuario } from '../../models/dominio';
import { ToastService } from '../../services/toast.service';
import { Component, OnInit, inject } from '@angular/core';
import { CommonModule } from '@angular/common';
import { HttpClient } from '@angular/common/http';
import { FormsModule } from '@angular/forms';
import { environment } from '../../../environments/environment';
import { AuthService } from '../../services/auth.service';

// Respuesta del servidor al importar el Excel de personal
interface ResultadoImportacion {
  importado: boolean;
  filasLeidas: number;
  creados: number;
  actualizados: number;
  errores: { fila: number; mensaje: string }[];
}

// Formulario de alta/edición de trabajador (se envía tal cual al backend)
interface FormTrabajador {
  nombres: string;
  apellidos: string;
  dni: string;
  telefono: string;
  username: string;
  password: string;
  roles: Rol[];
  categoria?: { id: number } | null;
  areas?: { id: number }[];
  diaDescanso?: string;
  tipoContrato?: string;
  fechaIngreso?: string | null;
  banco?: string;
  numeroCuenta?: string;
  regimenPensionario?: string | null;
}

@Component({
  selector: 'app-personal',
  standalone: true,
  imports: [CommonModule, FormsModule],
  templateUrl: './personal.component.html',
  styleUrl: './personal.component.css'
})
export class PersonalComponent implements OnInit {
  private readonly toast = inject(ToastService);
  users: Usuario[] = [];
  rolesList: Rol[] = [];
  categoriasList: Categoria[] = [];
  areasList: Area[] = [];
  loading = true;
  error = '';
  
  showModal = false;
  nuevoUsuario: FormTrabajador = {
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

  // ---- Carga masiva por Excel ----
  importando = false;
  resultadoImportacion: ResultadoImportacion | null = null;

  descargarPlantilla(): void {
    this.descargar('users/plantilla', 'plantilla-personal.xlsx');
  }

  exportarPersonal(): void {
    this.descargar('users/exportar', 'personal.xlsx');
  }

  private descargar(ruta: string, nombre: string): void {
    this.http.get(`${environment.apiUrl}/${ruta}`, { responseType: 'blob' }).subscribe({
      next: (blob) => {
        const url = URL.createObjectURL(blob);
        const enlace = document.createElement('a');
        enlace.href = url;
        enlace.download = nombre;
        enlace.click();
        URL.revokeObjectURL(url);
      },
      error: () => this.toast.error('No se pudo descargar el archivo. Revisa tu conexión e inténtalo de nuevo.')
    });
  }

  alElegirArchivo(evento: Event): void {
    const input = evento.target as HTMLInputElement;
    const archivo = input.files?.[0];
    input.value = ''; // permite volver a elegir el mismo archivo después de corregirlo
    if (!archivo) return;
    if (!archivo.name.toLowerCase().endsWith('.xlsx')) {
      this.toast.error('El archivo debe ser Excel (.xlsx). Usa la plantilla del sistema.');
      return;
    }
    const datos = new FormData();
    datos.append('archivo', archivo);
    this.importando = true;
    this.resultadoImportacion = null;
    this.http.post<ResultadoImportacion>(`${environment.apiUrl}/users/importar`, datos).subscribe({
      next: (res) => {
        this.importando = false;
        this.resultadoImportacion = res;
        if (res.importado) {
          this.toast.exito(`Importación lista: ${res.creados} nuevos y ${res.actualizados} actualizados.`);
          this.fetchUsers();
        }
      },
      error: (err) => {
        this.importando = false;
        this.toast.errorHttp(err, 'No se pudo importar el archivo. Inténtalo de nuevo.');
      }
    });
  }

  cerrarResultado(): void {
    this.resultadoImportacion = null;
  }

  fetchUsers(): void {
    this.http.get<Usuario[]>(`${environment.apiUrl}/users?tipo=personal`).subscribe({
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
    this.http.get<Rol[]>(`${environment.apiUrl}/roles`).subscribe({
      next: (data) => {
        // Filtrar para ocultar roles administrativos
        this.rolesList = data.filter((r) => r.nombre !== 'ROLE_ADMIN' && r.nombre !== 'ROLE_SUPERVISOR');
      },
      error: (err) => {
        console.error('Error cargando roles', err);
      }
    });
  }

  fetchCategorias(): void {
    this.http.get<Categoria[]>(`${environment.apiUrl}/categorias`).subscribe({
      next: (data) => {
        this.categoriasList = data;
      },
      error: (err) => {
        console.error('Error cargando categorías', err);
      }
    });
  }

  fetchAreas(): void {
    this.http.get<Area[]>(`${environment.apiUrl}/areas`).subscribe({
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

  openModal(user?: Usuario): void {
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
        diaDescanso: user.diaDescanso || (user.roles?.some((r) => r.nombre === 'ROLE_VOLANTE') ? 'MARTES' : 'DOMINGO'),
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
      this.selectedAreaIds = user.areas ? user.areas.map((a) => a.id) : [];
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

  // Cuenta bloqueada por intentos fallidos de login (se desbloquea al guardar el usuario)
  estaBloqueado(user: { bloqueadoHasta?: string | null }): boolean {
    return !!user.bloqueadoHasta && new Date(user.bloqueadoHasta).getTime() > Date.now();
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
          this.toast.errorHttp(err, 'Error al actualizar el trabajador');
        }
      });
    } else {
      this.http.post(`${environment.apiUrl}/users`, this.nuevoUsuario, { responseType: 'text' }).subscribe({
        next: (msg) => {
          this.closeModal();
          this.fetchUsers();
        },
        error: (err) => {
          this.toast.errorHttp(err, 'Error al guardar el trabajador');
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
    if (confirm(`¿Estás seguro de que deseas eliminar al trabajador ${user.nombres}?`)) {
      this.http.delete(`${environment.apiUrl}/users/${user.id}`, { responseType: 'text' }).subscribe({
        next: () => {
          this.fetchUsers();
        },
        error: (err) => {
          this.toast.error('Error al eliminar el trabajador');
        }
      });
    }
  }
}
