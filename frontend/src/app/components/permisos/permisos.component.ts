import { Privilegio } from '../../models/dominio';
import { ToastService } from '../../services/toast.service';
import { Component, OnInit, inject } from '@angular/core';
import { CommonModule } from '@angular/common';
import { HttpClient } from '@angular/common/http';
import { FormsModule } from '@angular/forms';
import { environment } from '../../../environments/environment';

@Component({
  selector: 'app-permisos',
  standalone: true,
  imports: [CommonModule, FormsModule],
  templateUrl: './permisos.component.html',
  styleUrl: './permisos.component.css'
})
export class PermisosComponent implements OnInit {
  private readonly toast = inject(ToastService);
  permisos: Privilegio[] = [];
  loading = true;
  error = '';

  showModal = false;
  nuevoPermiso = {
    nombre: '',
    descripcion: '',
    url: ''
  };

  constructor(private http: HttpClient) {}

  ngOnInit(): void {
    this.fetchPermisos();
  }

  fetchPermisos(): void {
    this.loading = true;
    this.http.get<Privilegio[]>(`${environment.apiUrl}/roles/privilegios`).subscribe({
      next: (data) => {
        this.permisos = data;
        this.loading = false;
      },
      error: (err) => {
        this.error = 'No se pudieron cargar los permisos.';
        this.loading = false;
      }
    });
  }

  openModal(): void {
    this.nuevoPermiso = { nombre: '', descripcion: '', url: '' };
    this.showModal = true;
  }

  closeModal(): void {
    this.showModal = false;
  }

  savePermiso(): void {
    if (!this.nuevoPermiso.nombre) return;
    this.nuevoPermiso.nombre = this.nuevoPermiso.nombre.toUpperCase();
    this.http.post(`${environment.apiUrl}/roles/privilegios`, this.nuevoPermiso, { responseType: 'text' }).subscribe({
      next: (msg) => {
        this.closeModal();
        this.fetchPermisos();
      },
      error: (err) => {
        this.toast.errorHttp(err, 'Error al guardar el permiso');
      }
    });
  }
}
