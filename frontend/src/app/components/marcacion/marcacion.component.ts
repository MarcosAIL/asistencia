import { Component, HostListener, OnInit, OnDestroy } from '@angular/core';
import { CommonModule } from '@angular/common';
import { FormsModule } from '@angular/forms';
import { HttpErrorResponse } from '@angular/common/http';
import { RouterModule, Router } from '@angular/router';
import { Subscription, timeout } from 'rxjs';
import { AuthService } from '../../services/auth.service';
import { MarcacionService, PREFIJO_QR_SEDE } from '../../services/marcacion.service';
import {
  EstadoEnvio,
  MarcacionPendiente,
  MarcacionesPendientesService,
  ResultadoEnvio
} from '../../services/marcaciones-pendientes.service';
import { Html5Qrcode } from 'html5-qrcode';

const SEGUNDOS_ESPERA_SERVIDOR = 15; // con señal débil, pasado este tiempo se pasa al modo sin conexión
const MINUTOS_ENTRE_MARCACIONES = 5;

/**
 * Marcación del trabajador.
 * - Con internet: elige Entrada o Salida y toca "Marcar asistencia"; el servidor valida su ubicación GPS.
 * - Sin internet: escanea con la cámara el QR impreso de su sede. La marcación queda guardada en el
 *   celular y se envía sola al recuperar la señal. Solo se acepta la cámara: no hay opción de subir
 *   una imagen ni de escribir el código.
 */
@Component({
  selector: 'app-marcacion',
  standalone: true,
  imports: [CommonModule, FormsModule, RouterModule],
  templateUrl: './marcacion.component.html',
  styleUrls: ['./marcacion.component.css']
})
export class MarcacionComponent implements OnInit, OnDestroy {
  tipo: string = 'ENTRADA';

  latitud: number | null = null;
  longitud: number | null = null;
  ubicacionObtenida = false;
  obteniendoUbicacion = false;

  message = '';
  isError = false;
  enviando = false; // evita el doble envío mientras la marcación está en curso

  // Sin conexión: el navegador avisa que no hay red, o el servidor no respondió
  enLinea = navigator.onLine;
  servidorSinRespuesta = false;
  pendientes: MarcacionPendiente[] = [];
  resultados: ResultadoEnvio[] = [];
  estadoEnvio: EstadoEnvio = 'inactivo';

  // Escáner del QR impreso (solo cámara)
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

  get sinConexion(): boolean {
    return !this.enLinea || this.servidorSinRespuesta;
  }

  @HostListener('window:online')
  alConectarse(): void {
    this.enLinea = true;
    this.servidorSinRespuesta = false;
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

  // Volver a intentar con internet después de que el servidor no respondió
  reintentarEnLinea(): void {
    this.servidorSinRespuesta = false;
    this.message = '';
  }

  // El GPS del celular funciona sin internet, pero sin datos tarda más en ubicarse:
  // se sigue la posición todo el tiempo para tenerla lista al marcar.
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
          this.obteniendoUbicacion = false;
          if (!this.sinConexion) {
            this.isError = true;
            this.message = 'Error obteniendo ubicación. Activa el GPS y da permiso de ubicación a la app.';
          }
        },
        { enableHighAccuracy: true, maximumAge: 30_000, timeout: 60_000 }
      );
    } else {
      this.isError = true;
      this.message = 'Geolocalización no es soportada por este navegador.';
    }
  }

  // Antifraude del dispositivo: una marcación cada 5 minutos
  private esperaPendiente(): boolean {
    const ultima = localStorage.getItem('last_mark_time');
    if (!ultima) return false;
    const minutos = (Date.now() - parseInt(ultima, 10)) / 60_000;
    if (minutos >= MINUTOS_ENTRE_MARCACIONES) return false;
    this.isError = true;
    this.message = `Por medidas antifraude, debes esperar ${Math.ceil(MINUTOS_ENTRE_MARCACIONES - minutos)} minutos para volver a registrar una asistencia desde este dispositivo.`;
    return true;
  }

  // ---------- Con internet: botón + GPS ----------

  marcarAsistencia(): void {
    if (this.enviando) return;
    this.message = '';
    this.isError = false;

    if (!this.ubicacionObtenida || this.latitud === null || this.longitud === null) {
      this.isError = true;
      this.message = 'Aún no se obtiene tu ubicación GPS. Activa el GPS y espera unos segundos.';
      return;
    }
    if (this.esperaPendiente()) return;

    this.enviando = true;
    this.marcacionService.marcar(this.tipo, this.latitud, this.longitud)
      .pipe(timeout(SEGUNDOS_ESPERA_SERVIDOR * 1000))
      .subscribe({
        next: (res) => {
          this.enviando = false;
          this.isError = false;
          this.message = res;
          localStorage.setItem('last_mark_time', Date.now().toString());
        },
        error: (err: HttpErrorResponse) => {
          this.enviando = false;
          // Sin respuesta del servidor (señal débil, timeout o servidor caído): se marca con el QR impreso
          if (!err.status || err.status >= 502) {
            this.servidorSinRespuesta = true;
            this.isError = true;
            this.message = 'No hay conexión con el servidor. Escanea el QR impreso de tu sede para guardar la marcación en el celular.';
            return;
          }
          this.isError = true;
          this.message = (typeof err.error === 'string' && err.error) || 'Error desconocido al registrar marcación.';
        }
      });
  }

  // ---------- Sin internet: QR impreso de la sede ----------

  iniciarEscaner(): void {
    this.message = '';
    this.isError = false;
    if (this.esperaPendiente()) return;
    this.cameraError = '';
    this.isScanning = true;

    // Pequeño timeout para asegurar que el elemento #reader exista en el DOM
    setTimeout(() => {
      try {
        this.html5QrCode = new Html5Qrcode('reader');
        this.html5QrCode.start(
          { facingMode: 'environment' },
          { fps: 10, qrbox: { width: 250, height: 250 } },
          (texto) => this.alLeerQr(texto),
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

  private alLeerQr(texto: string): void {
    const horaEscaneo = Date.now();
    this.detenerEscaner();
    if (!texto.startsWith(PREFIJO_QR_SEDE)) {
      this.isError = true;
      this.message = 'Ese código no es el QR de asistencia de la sede.';
      return;
    }
    try {
      this.pendientesService.guardar({
        qrToken: texto,
        tipo: this.tipo,
        latitud: this.latitud,
        longitud: this.longitud,
        horaEscaneo
      });
    } catch {
      this.isError = true;
      this.message = 'No se pudo guardar la marcación en el celular. Libera espacio o márcala cuando tengas señal.';
      return;
    }
    localStorage.setItem('last_mark_time', Date.now().toString());
    const hora = new Date(horaEscaneo).toLocaleTimeString('es-PE', { hour: '2-digit', minute: '2-digit' });
    this.isError = false;
    this.message = `Tu ${this.tipo} de las ${hora} quedó guardada en el celular. Se enviará sola cuando tengas señal; no cierres sesión.`
      + (this.ubicacionObtenida ? '' : ' Aviso: se guardó sin ubicación GPS y tu supervisor la revisará.');
    // Si en realidad sí había red, se intenta enviar de inmediato
    this.pendientesService.enviarPendientes();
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
}
