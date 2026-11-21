import { Component, HostListener, OnInit, OnDestroy } from '@angular/core';
import { CommonModule } from '@angular/common';
import { FormsModule } from '@angular/forms';
import { HttpErrorResponse } from '@angular/common/http';
import { RouterModule, Router } from '@angular/router';
import { Subscription, timeout } from 'rxjs';
import { AuthService } from '../../services/auth.service';
import { MarcacionService } from '../../services/marcacion.service';
import {
  EstadoEnvio,
  MarcacionPendiente,
  MarcacionesPendientesService,
  ResultadoEnvio
} from '../../services/marcaciones-pendientes.service';
import { Html5Qrcode } from 'html5-qrcode';

const SEGUNDOS_ESPERA_SERVIDOR = 15; // con señal débil, pasado este tiempo la marcación se guarda en el celular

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
  horaEscaneo: number | null = null; // reloj del celular al escanear, para la marcación sin conexión

  latitud: number | null = null;
  longitud: number | null = null;
  ubicacionObtenida = false;
  obteniendoUbicacion = false;

  message = '';
  isError = false;
  enviando = false; // evita el doble envío mientras la marcación está en curso

  // Marcación sin conexión
  enLinea = navigator.onLine;
  pendientes: MarcacionPendiente[] = [];
  resultados: ResultadoEnvio[] = [];
  estadoEnvio: EstadoEnvio = 'inactivo';

  // Escáner de Cámara (RF11)
  html5QrCode: Html5Qrcode | null = null;
  isScanning = false;
  cameraError = '';

  private seguimientoGps: number | null = null;
  private suscripciones = new Subscription();

  constructor(
    private marcacionService: MarcacionService,
    private pendientesService: MarcacionesPendientesService,
    public authService: AuthService,
    private router: Router
  ) {}

  @HostListener('window:online')
  alConectarse(): void {
    this.enLinea = true;
  }

  @HostListener('window:offline')
  alDesconectarse(): void {
    this.enLinea = false;
  }

  cerrarSesion(): void {
    if (this.pendientes.length > 0 && !confirm(
      `Tienes ${this.pendientes.length} marcación(es) guardada(s) sin enviar. Se enviarán cuando vuelvas a iniciar sesión con señal. ¿Cerrar sesión de todos modos?`)) {
      return;
    }
    this.detenerEscaner();
    this.authService.logout();
    this.pendientesService.refrescar();
    this.router.navigate(['/login']);
  }

  // Sesión vencida: hay que volver a iniciar sesión (con señal) para enviar lo guardado
  iniciarSesionDeNuevo(): void {
    this.detenerEscaner();
    this.authService.logout();
    this.router.navigate(['/login']);
  }

  ngOnInit(): void {
    this.obtenerUbicacion();
    this.suscripciones.add(this.pendientesService.pendientes$.subscribe(p => this.pendientes = p));
    this.suscripciones.add(this.pendientesService.resultados$.subscribe(r => this.resultados = r));
    this.suscripciones.add(this.pendientesService.estado$.subscribe(e => this.estadoEnvio = e));
    this.pendientesService.refrescar();
    this.pendientesService.enviarPendientes();
  }

  ngOnDestroy(): void {
    this.detenerEscaner();
    this.suscripciones.unsubscribe();
    if (this.seguimientoGps !== null) navigator.geolocation.clearWatch(this.seguimientoGps);
  }

  enviarAhora(): void {
    this.pendientesService.enviarPendientes();
  }

  // El GPS del celular funciona sin internet, pero sin datos tarda más en ubicarse:
  // se sigue la posición todo el tiempo para tenerla lista al escanear.
  obtenerUbicacion(): void {
    if (navigator.geolocation) {
      this.obteniendoUbicacion = true;
      if (this.seguimientoGps !== null) navigator.geolocation.clearWatch(this.seguimientoGps);
      this.seguimientoGps = navigator.geolocation.watchPosition(
        (position) => {
          this.latitud = position.coords.latitude;
          this.longitud = position.coords.longitude;
          this.ubicacionObtenida = true;
          this.obteniendoUbicacion = false;
        },
        () => {
          if (this.ubicacionObtenida) return; // se conserva la última posición conocida
          this.isError = true;
          this.message = 'Error obteniendo ubicación. Activa el GPS y da permiso de ubicación a la app.';
          this.obteniendoUbicacion = false;
        },
        { enableHighAccuracy: true, maximumAge: 30_000, timeout: 60_000 }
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
            this.horaEscaneo = Date.now();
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
      } catch (err: unknown) {
        this.isScanning = false;
        this.cameraError = 'Error al inicializar cámara: ' + (err instanceof Error ? err.message : String(err));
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

    if (!navigator.onLine) {
      this.guardarSinConexion();
      return;
    }

    this.enviando = true;
    this.marcacionService.marcar(this.qrToken, this.latitud, this.longitud, this.tipo)
      .pipe(timeout(SEGUNDOS_ESPERA_SERVIDOR * 1000))
      .subscribe({
        next: (res) => {
          this.enviando = false;
          this.isError = false;
          this.message = res;
          this.limpiarEscaneo();
          localStorage.setItem('last_mark_time', new Date().getTime().toString()); // Guarda huella de tiempo
        },
        error: (err: HttpErrorResponse) => {
          this.enviando = false;
          // Sin respuesta del servidor (señal débil, timeout o servidor caído): se guarda en el celular
          if (!err.status || err.status >= 502) {
            this.guardarSinConexion();
            return;
          }
          this.isError = true;
          this.message = err.error || 'Error desconocido al registrar marcación.';
        }
      });
  }

  private guardarSinConexion(): void {
    const horaEscaneo = this.horaEscaneo ?? Date.now();
    try {
      this.pendientesService.guardar({
        qrToken: this.qrToken,
        tipo: this.tipo,
        latitud: this.latitud!,
        longitud: this.longitud!,
        horaEscaneo
      });
    } catch {
      this.isError = true;
      this.message = 'No se pudo guardar la marcación en el celular. Libera espacio o márcala cuando tengas señal.';
      return;
    }
    const hora = new Date(horaEscaneo).toLocaleTimeString('es-PE', { hour: '2-digit', minute: '2-digit' });
    this.isError = false;
    this.message = `Sin conexión: tu ${this.tipo} de las ${hora} quedó guardada en el celular. Se enviará sola cuando tengas señal; no cierres sesión.`;
    this.limpiarEscaneo();
    localStorage.setItem('last_mark_time', new Date().getTime().toString());
  }

  private limpiarEscaneo(): void {
    this.qrToken = ''; // Reset for next scan
    this.horaEscaneo = null;
  }
}
