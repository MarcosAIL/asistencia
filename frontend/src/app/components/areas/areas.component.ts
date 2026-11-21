import { Sede } from '../../models/dominio';
import { ToastService } from '../../services/toast.service';
import { Component, OnInit, inject } from '@angular/core';
import { CommonModule } from '@angular/common';
import { HttpClient } from '@angular/common/http';
import { FormsModule } from '@angular/forms';
import { AreaService, Area, AreaRequest } from '../../services/area.service';
import { environment } from '../../../environments/environment';

@Component({
  selector: 'app-areas',
  standalone: true,
  imports: [CommonModule, FormsModule],
  templateUrl: './areas.component.html'
})
export class AreasComponent implements OnInit {
  private readonly toast = inject(ToastService);
  areas: Area[] = [];
  sedes: Sede[] = [];
  filtroSedeId: number | null = null;
  loading = true;
  error = '';

  showModal = false;
  isEditMode = false;
  editingAreaId: number | null = null;

  nuevaArea: AreaRequest = {
    nombre: '',
    sedeId: 0
  };

  constructor(
    private areaService: AreaService,
    private http: HttpClient
  ) {}

  ngOnInit(): void {
    this.cargarSedes();
    this.cargarAreas();
  }

  cargarSedes(): void {
    this.http.get<Sede[]>(`${environment.apiUrl}/sedes`).subscribe({
      next: (data) => {
        this.sedes = data;
      },
      error: () => {
        console.error('Error al cargar sedes');
      }
    });
  }

  cargarAreas(): void {
    this.loading = true;
    this.areaService.getAreas(this.filtroSedeId || undefined).subscribe({
      next: (data) => {
        this.areas = data;
        this.loading = false;
      },
      error: () => {
        this.error = 'No se pudieron cargar las áreas de trabajo.';
        this.loading = false;
      }
    });
  }

  onFiltroChange(): void {
    this.cargarAreas();
  }

  openModal(area?: Area): void {
    if (area && area.id) {
      this.isEditMode = true;
      this.editingAreaId = area.id;
      this.nuevaArea = {
        nombre: area.nombre,
        sedeId: area.sede ? area.sede.id : (this.sedes[0]?.id || 0)
      };
    } else {
      this.isEditMode = false;
      this.editingAreaId = null;
      this.nuevaArea = {
        nombre: '',
        sedeId: this.filtroSedeId || (this.sedes[0]?.id || 0)
      };
    }
    this.showModal = true;
  }

  closeModal(): void {
    this.showModal = false;
  }

  saveArea(): void {
    if (!this.nuevaArea.nombre.trim() || !this.nuevaArea.sedeId) {
      this.toast.aviso('Por favor complete el nombre y seleccione una sede.');
      return;
    }

    if (this.isEditMode && this.editingAreaId) {
      this.areaService.updateArea(this.editingAreaId, this.nuevaArea).subscribe({
        next: () => {
          this.closeModal();
          this.cargarAreas();
        },
        error: (err) => {
          this.toast.errorHttp(err, 'Error al actualizar el área.');
        }
      });
    } else {
      this.areaService.createArea(this.nuevaArea).subscribe({
        next: () => {
          this.closeModal();
          this.cargarAreas();
        },
        error: (err) => {
          this.toast.errorHttp(err, 'Error al crear el área.');
        }
      });
    }
  }

  deleteArea(area: Area): void {
    if (!area.id) return;
    if (confirm(`¿Estás seguro de que deseas eliminar el área "${area.nombre}"?`)) {
      this.areaService.deleteArea(area.id).subscribe({
        next: () => {
          this.cargarAreas();
        },
        error: () => {
          this.toast.error('Error al eliminar el área. Podría tener personal o turnos asignados.');
        }
      });
    }
  }
}
