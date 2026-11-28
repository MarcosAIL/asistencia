import { Sede } from '../../models/dominio';
import { Component, ElementRef, HostListener, OnDestroy, OnInit, ViewChild } from '@angular/core';
import { CommonModule } from '@angular/common';
import { FormsModule } from '@angular/forms';
import { HttpClient } from '@angular/common/http';
import QRCode from 'qrcode';
import { MarcacionService, firmarQrKiosco } from '../../services/marcacion.service';
import { AuthService } from '../../services/auth.service';
import { environment } from '../../../environments/environment';

const CONFIG_STORAGE_KEY = 'kiosco_config';
const SEDE_ANTERIOR_STORAGE_KEY = 'kiosco_sede_id'; // versión anterior: solo guardaba la sede
const SEGUNDOS_RENOVACION = 30; // El token vale 75 s en backend; se renueva antes para dejar margen al operario
const MINUTOS_SINCRONIZAR_RELOJ = 10;
const DESFASE_AVISO_MS = 60_000;

// Este equipo queda activado como kiosco de una sede: genera el QR por su cuenta, con o sin internet
interface ConfigKiosco {
  sedeId: number;
  sedeNombre: string;
  clave: string;
  desfaseMs: number; // hora del servidor - hora de este equipo, medida la última vez que hubo internet
}

// Capacitor inyecta este objeto cuando la app corre dentro del APK
type VentanaCapacitor = Window & { Capacitor?: { isNativePlatform?: () => boolean } };

@Component({
  selector: 'app-qr-kiosco',
  standalone: true,
  imports: [CommonModule, FormsModule],
  templateUrl: './qr-kiosco.component.html'
})
export class QrKioscoComponent implements OnInit, OnDestroy {
  @ViewChild('pantalla') pantalla!: ElementRef<HTMLDivElement>;

  sedes: Sede[] = [];
  selectedSedeId: number | null = null;
  config: ConfigKiosco | null = null;
  puedeConfigurar = false;
  enLinea = navigator.onLine;

  qrDataUrl = '';
  segundosRestantes = SEGUNDOS_RENOVACION;
  readonly segundosRenovacion = SEGUNDOS_RENOVACION;
  ahora = new Date();
  error = '';
  cargando = false;
  // Dirección del sitio (en el APK la app vive en el celular: se toma la del servidor)
  readonly urlKiosco = `${(window as VentanaCapacitor).Capacitor?.isNativePlatform?.()
    ? new URL(environment.apiUrl).origin
    : window.location.origin}/kiosco`;

  private timerSegundos?: ReturnType<typeof setInterval>;
  private timerReloj?: ReturnType<typeof setInterval>;

  constructor(
    private http: HttpClient,
    private marcacionService: MarcacionService,
    private authService: AuthService
  ) {}

  @HostListener('window:online')
  alConectarse(): void {
    this.enLinea = true;
    this.sincronizarReloj();
  }

  @HostListener('window:offline')
  alDesconectarse(): void {
    this.enLinea = false;
  }

  ngOnInit(): void {
    this.puedeConfigurar = this.authService.isLoggedIn() && !this.authService.esPersonalOperativo();
    this.config = this.leerConfig();
    if (this.config) {
      this.selectedSedeId = this.config.sedeId;
      this.iniciar();
    }
    this.sincronizarReloj();
    this.timerReloj = setInterval(() => this.sincronizarReloj(), MINUTOS_SINCRONIZAR_RELOJ * 60_000);

    if (!this.puedeConfigurar) return;
    this.http.get<Sede[]>(`${environment.apiUrl}/sedes`).subscribe({
      next: (data) => {
        this.sedes = data;
        // Kiosco de la versión anterior (sin clave guardada): se activa solo con la sede que tenía
        const anterior = this.leerSedeAnterior();
        if (!this.config && anterior && data.some(s => s.id === anterior)) {
          this.selectedSedeId = anterior;
          this.activar(anterior);
        }
      },
      error: () => {
        if (!this.config) this.error = 'No se pudieron cargar las sedes. Revisa la conexión a internet.';
      }
    });
  }

  ngOnDestroy(): void {
    this.detener();
    clearInterval(this.timerReloj);
  }

  get nombreSede(): string {
    return this.sedes.find(s => s.id === this.config?.sedeId)?.nombre ?? this.config?.sedeNombre ?? '';
  }

  get desfaseMinutos(): number {
    return this.config ? Math.round(this.config.desfaseMs / 60_000) : 0;
  }

  get relojDesfasado(): boolean {
    return !!this.config && Math.abs(this.config.desfaseMs) > DESFASE_AVISO_MS;
  }

  onSedeChange(): void {
    if (this.selectedSedeId) {
      this.activar(Number(this.selectedSedeId));
    } else {
      this.desactivar();
    }
  }

  // Pide al servidor la clave de la sede y la guarda en este equipo (necesita internet una sola vez)
  activar(sedeId: number): void {
    this.cargando = true;
    this.error = '';
    const enviado = Date.now();
    this.marcacionService.obtenerClaveKiosco(sedeId).subscribe({
      next: (res) => {
        const recibido = Date.now();
        this.config = {
          sedeId,
          sedeNombre: this.sedes.find(s => s.id === sedeId)?.nombre ?? '',
          clave: res.clave,
          desfaseMs: res.horaServidor - Math.round((enviado + recibido) / 2)
        };
        this.guardarConfig();
        this.cargando = false;
        this.iniciar();
      },
      error: (err) => {
        this.cargando = false;
        this.selectedSedeId = this.config?.sedeId ?? null;
        this.error = err.status === 403
          ? 'Tu usuario no tiene permiso para activar el kiosco (solo administrador o supervisor).'
          : 'Se necesita internet para activar este equipo como kiosco de la sede.';
      }
    });
  }

  desactivar(): void {
    if (this.config && !confirm(`¿Dejar de usar este equipo como kiosco de ${this.nombreSede}?`)) {
      this.selectedSedeId = this.config.sedeId;
      return;
    }
    this.detener();
    this.config = null;
    this.selectedSedeId = null;
    this.qrDataUrl = '';
    this.guardarConfig();
  }

  iniciar(): void {
    this.detener();
    if (!this.config) {
      this.qrDataUrl = '';
      return;
    }
    this.renovarQr();
    this.timerSegundos = setInterval(() => {
      this.ahora = new Date(this.horaCorregida());
      this.segundosRestantes--;
      if (this.segundosRestantes <= 0) {
        this.renovarQr();
      }
    }, 1000);
  }

  async renovarQr(): Promise<void> {
    if (!this.config) return;
    this.segundosRestantes = SEGUNDOS_RENOVACION;
    this.ahora = new Date(this.horaCorregida());
    try {
      const token = await firmarQrKiosco(this.config.clave, this.config.sedeId, this.horaCorregida());
      this.qrDataUrl = await QRCode.toDataURL(token, { width: 420, margin: 1, errorCorrectionLevel: 'M' });
      if (!this.cargando) this.error = '';
    } catch (e) {
      this.error = 'No se pudo generar el código QR' + (location.protocol === 'http:' && location.hostname !== 'localhost'
        ? '. Abre el kiosco con https:// (con http:// el celular no podrá usar la cámara).'
        : `: ${e instanceof Error ? e.message : e}`);
    }
  }

  pantallaCompleta(): void {
    const el = this.pantalla?.nativeElement;
    if (!el) return;
    if (document.fullscreenElement) {
      document.exitFullscreen();
    } else {
      el.requestFullscreen?.();
    }
  }

  // La hora de las marcaciones sin conexión sale de este reloj: se corrige con la del servidor
  private horaCorregida(): number {
    return Date.now() + (this.config?.desfaseMs ?? 0);
  }

  private sincronizarReloj(): void {
    if (!this.config || !navigator.onLine) return;
    const enviado = Date.now();
    this.marcacionService.horaServidor().subscribe({
      next: (res) => {
        if (!this.config) return;
        const recibido = Date.now();
        this.config.desfaseMs = res.horaServidor - Math.round((enviado + recibido) / 2);
        this.guardarConfig();
      },
      error: () => {
        // Sin conexión: se mantiene el último desfase medido
      }
    });
  }

  private detener(): void {
    if (this.timerSegundos) {
      clearInterval(this.timerSegundos);
      this.timerSegundos = undefined;
    }
  }

  private leerConfig(): ConfigKiosco | null {
    try {
      const valor = localStorage.getItem(CONFIG_STORAGE_KEY);
      return valor ? JSON.parse(valor) : null;
    } catch {
      return null;
    }
  }

  private leerSedeAnterior(): number | null {
    try {
      const valor = localStorage.getItem(SEDE_ANTERIOR_STORAGE_KEY);
      return valor ? Number(valor) : null;
    } catch {
      return null;
    }
  }

  private guardarConfig(): void {
    try {
      localStorage.removeItem(SEDE_ANTERIOR_STORAGE_KEY);
      if (this.config) {
        localStorage.setItem(CONFIG_STORAGE_KEY, JSON.stringify(this.config));
      } else {
        localStorage.removeItem(CONFIG_STORAGE_KEY);
      }
    } catch {
      this.error = 'Este navegador no permite guardar la configuración del kiosco (¿modo incógnito?).';
    }
  }
}
