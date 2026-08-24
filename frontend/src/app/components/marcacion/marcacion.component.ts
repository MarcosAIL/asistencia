import { Component, OnInit } from '@angular/core';
import { CommonModule } from '@angular/common';
import { FormsModule } from '@angular/forms';
import { MarcacionService } from '../../services/marcacion.service';

@Component({
  selector: 'app-marcacion',
  standalone: true,
  imports: [CommonModule, FormsModule],
  templateUrl: './marcacion.component.html',
  styleUrls: ['./marcacion.component.css']
})
export class MarcacionComponent implements OnInit {
  qrToken: string = '';
  tipo: string = 'ENTRADA';
  
  latitud: number | null = null;
  longitud: number | null = null;
  ubicacionObtenida = false;
  obteniendoUbicacion = false;
  
  message = '';
  isError = false;

  constructor(private marcacionService: MarcacionService) {}

  ngOnInit(): void {
    this.obtenerUbicacion();
  }

  obtenerUbicacion(): void {
    if (navigator.geolocation) {
      this.obteniendoUbicacion = true;
      navigator.geolocation.getCurrentPosition(
        (position) => {
          this.latitud = position.coords.latitude;
          this.longitud = position.coords.longitude;
          this.ubicacionObtenida = true;
          this.obteniendoUbicacion = false;
        },
        (error) => {
          this.isError = true;
          this.message = 'Error obteniendo ubicación. Asegúrate de dar permisos de GPS.';
          this.obteniendoUbicacion = false;
        }
      );
    } else {
      this.isError = true;
      this.message = 'Geolocalización no es soportada por este navegador.';
    }
  }

  registrar(): void {
    this.message = '';
    this.isError = false;

    if (!this.ubicacionObtenida || this.latitud === null || this.longitud === null) {
      this.isError = true;
      this.message = 'No se puede marcar sin coordenadas GPS válidas.';
      return;
    }
    
    if (!this.qrToken) {
      this.isError = true;
      this.message = 'Por favor ingresa o escanea un token QR.';
      return;
    }

    this.marcacionService.marcar(this.qrToken, this.latitud, this.longitud, this.tipo).subscribe({
      next: (res) => {
        this.isError = false;
        this.message = res;
        this.qrToken = ''; // Reset for next scan
      },
      error: (err) => {
        this.isError = true;
        this.message = err.error || 'Error desconocido al registrar marcación.';
      }
    });
  }
}
