import { Sede } from '../../models/dominio';
import { ToastService } from '../../services/toast.service';
import { Component, inject } from '@angular/core';
import { CommonModule } from '@angular/common';
import { HttpClient } from '@angular/common/http';
import { FormsModule } from '@angular/forms';
import { environment } from '../../../environments/environment';

@Component({
  selector: 'app-sedes',
  standalone: true,
  imports: [CommonModule, FormsModule],
  templateUrl: './sedes.component.html',
  styleUrl: './sedes.component.css'
})
export class SedesComponent {
  private readonly toast = inject(ToastService);
  sedes: Sede[] = [];
  loading = true;
  error = '';
  
  showModal = false;
  isEditMode = false;
  editingSedeId: number | null = null;
  
  nuevaSede = {
    nombre: '',
    ciudad: '',
    provincia: '',
    direccion: '',
    latitud: null as number | null,
    longitud: null as number | null,
    radioPermitido: 100 as number | null,
    toleranciaMinutos: 0 as number | null
  };

  provinciasSanMartin = [
    'Moyobamba',
    'Rioja',
    'Lamas',
    'San Martín',
    'El Dorado',
    'Picota',
    'Bellavista',
    'Huallaga',
    'Mariscal Cáceres',
    'Tocache'
  ];

  constructor(private http: HttpClient) {}

  ngOnInit(): void {
    this.fetchSedes();
  }

  fetchSedes(): void {
    this.http.get<Sede[]>(`${environment.apiUrl}/sedes`).subscribe({
      next: (data) => {
        this.sedes = data;
        this.loading = false;
      },
      error: (err) => {
        this.error = 'No se pudieron cargar las sedes.';
        this.loading = false;
      }
    });
  }

  capturarUbicacionActual(): void {
    if (navigator.geolocation) {
      navigator.geolocation.getCurrentPosition(
        (pos) => {
          this.nuevaSede.latitud = Number(pos.coords.latitude.toFixed(6));
          this.nuevaSede.longitud = Number(pos.coords.longitude.toFixed(6));
        },
        (err) => this.toast.error('No se pudo obtener la ubicación GPS: ' + err.message),
        { enableHighAccuracy: true }
      );
    } else {
      this.toast.aviso('La geolocalización no es soportada por este navegador.');
    }
  }

  openModal(sede?: Sede): void {
    if (sede) {
      this.isEditMode = true;
      this.editingSedeId = sede.id;
      this.nuevaSede = {
        nombre: sede.nombre,
        ciudad: sede.ciudad || '',
        provincia: sede.provincia || '',
        direccion: sede.direccion || '',
        latitud: sede.latitud !== undefined ? sede.latitud : null,
        longitud: sede.longitud !== undefined ? sede.longitud : null,
        radioPermitido: sede.radioPermitido !== undefined ? sede.radioPermitido : 100,
        toleranciaMinutos: sede.toleranciaMinutos ?? 0
      };
    } else {
      this.isEditMode = false;
      this.editingSedeId = null;
      this.nuevaSede = {
        nombre: '',
        ciudad: '',
        provincia: '',
        direccion: '',
        latitud: null,
        longitud: null,
        radioPermitido: 100,
        toleranciaMinutos: 0
      };
    }
    this.showModal = true;
  }

  closeModal(): void {
    this.showModal = false;
  }

  saveSede(): void {
    if (!this.nuevaSede.nombre) return;
    
    if (this.isEditMode && this.editingSedeId) {
      this.http.put(`${environment.apiUrl}/sedes/${this.editingSedeId}`, this.nuevaSede, { responseType: 'text' }).subscribe({
        next: (msg) => {
          this.closeModal();
          this.fetchSedes();
        },
        error: (err) => {
          this.toast.error('Error al actualizar la sede');
        }
      });
    } else {
      this.http.post(`${environment.apiUrl}/sedes`, this.nuevaSede, { responseType: 'text' }).subscribe({
        next: (msg) => {
          this.closeModal();
          this.fetchSedes();
        },
        error: (err) => {
          this.toast.error('Error al guardar la sede');
        }
      });
    }
  }

  deleteSede(sede: Sede): void {
    if (confirm(`¿Estás seguro de que deseas eliminar la sede ${sede.nombre}?`)) {
      this.http.delete(`${environment.apiUrl}/sedes/${sede.id}`, { responseType: 'text' }).subscribe({
        next: () => {
          this.fetchSedes();
        },
        error: (err) => {
          this.toast.error('Error al eliminar la sede');
        }
      });
    }
  }
}
