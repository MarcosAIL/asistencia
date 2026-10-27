import { Component, OnInit, OnDestroy } from '@angular/core';
import { CommonModule } from '@angular/common';
import { FormsModule } from '@angular/forms';
import { RouterModule, Router } from '@angular/router';
import { AuthService } from '../../services/auth.service';
import { MarcacionService } from '../../services/marcacion.service';
import { Html5Qrcode } from 'html5-qrcode';

@Component({
  selector: 'app-marcacion',
  standalone: true,
  imports: [CommonModule, FormsModule, RouterModule],
  templateUrl: './marcacion.component.html',
  styleUrls: ['./marcacion.component.css']
})
export class MarcacionComponent implements OnInit, OnDestroy {
  qrToken: string = '';
  tipo: string = 'ENTRADA';
  
  latitud: number | null = null;
  longitud: number | null = null;
  ubicacionObtenida = false;
  obteniendoUbicacion = false;
  
  message = '';
  isError = false;
  enviando = false; // evita el doble envío mientras la marcación está en curso

  // Escáner de Cámara (RF11)
  html5QrCode: Html5Qrcode | null = null;
  isScanning = false;
  cameraError = '';

  constructor(
    private marcacionService: MarcacionService,
    public authService: AuthService,
    private router: Router
  ) {}

  cerrarSesion(): void {
    this.detenerEscaner();
    this.authService.logout();
    this.router.navigate(['/login']);
  }

  ngOnInit(): void {
    this.obtenerUbicacion();
  }

  ngOnDestroy(): void {
    this.detenerEscaner();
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
          this.message = 'Error obteniendo ubicación. Asegúrate de dar permisos de GPS al navegador.';
          this.obteniendoUbicacion = false;
        },
        { enableHighAccuracy: true }
      );
    } else {
      this.isError = true;
      this.message = 'Geolocalización no es soportada por este navegador.';
    }
  }

  iniciarEscaner(): void {
    this.cameraError = '';
    this.isScanning = true;

    // Pequeño timeout para asegurar que el elemento #reader exista en el DOM
    setTimeout(() => {
      try {
        this.html5QrCode = new Html5Qrcode('reader');
        this.html5QrCode.start(
          { facingMode: 'environment' },
          {
            fps: 10,
            qrbox: { width: 250, height: 250 }
          },
          (decodedText) => {
            this.qrToken = decodedText;
            this.detenerEscaner();
            this.message = '¡Código QR escaneado con éxito! Presiona Registrar para confirmar.';
            this.isError = false;
          },
          () => {
            // Error de frame continuo de escaneo, no es necesario registrar
          }
        ).catch((err) => {
          this.isScanning = false;
          this.cameraError = 'No se pudo acceder a la cámara: ' + (err.message || err);
        });
      } catch (err: any) {
        this.isScanning = false;
        this.cameraError = 'Error al inicializar cámara: ' + (err.message || err);
      }
    }, 200);
  }

  detenerEscaner(): void {
    if (this.html5QrCode && this.isScanning) {
      this.html5QrCode.stop().then(() => {
        this.isScanning = false;
        try {
          this.html5QrCode?.clear();
        } catch (_) {}
      }).catch(() => {
        this.isScanning = false;
      });
    } else {
      this.isScanning = false;
    }
  }

  registrar(): void {
    if (this.enviando) return;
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

    // Rate Limiting de Dispositivo (5 minutos)
    const lastMarkTime = localStorage.getItem('last_mark_time');
    if (lastMarkTime) {
      const now = new Date().getTime();
      const diffMs = now - parseInt(lastMarkTime, 10);
      const diffMins = diffMs / (1000 * 60);
      
      if (diffMins < 5) {
        this.isError = true;
        this.message = `Por medidas antifraude, debes esperar ${Math.ceil(5 - diffMins)} minutos para volver a registrar una asistencia desde este dispositivo.`;
        return;
      }
    }

    this.enviando = true;
    this.marcacionService.marcar(this.qrToken, this.latitud, this.longitud, this.tipo).subscribe({
      next: (res) => {
        this.enviando = false;
        this.isError = false;
        this.message = res;
        this.qrToken = ''; // Reset for next scan
        localStorage.setItem('last_mark_time', new Date().getTime().toString()); // Guarda huella de tiempo
      },
      error: (err) => {
        this.enviando = false;
        this.isError = true;
        this.message = err.error || 'Error desconocido al registrar marcación.';
      }
    });
  }
}
