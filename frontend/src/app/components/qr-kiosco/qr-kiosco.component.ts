import { Component, ElementRef, OnDestroy, OnInit, ViewChild } from '@angular/core';
import { CommonModule } from '@angular/common';
import { FormsModule } from '@angular/forms';
import { HttpClient } from '@angular/common/http';
import QRCode from 'qrcode';
import { MarcacionService } from '../../services/marcacion.service';
import { environment } from '../../../environments/environment';

const SEDE_STORAGE_KEY = 'kiosco_sede_id';
const SEGUNDOS_RENOVACION = 30; // El token vale 60 s en backend; se renueva antes para dejar margen al operario

@Component({
  selector: 'app-qr-kiosco',
  standalone: true,
  imports: [CommonModule, FormsModule],
  templateUrl: './qr-kiosco.component.html'
})
export class QrKioscoComponent implements OnInit, OnDestroy {
  @ViewChild('pantalla') pantalla!: ElementRef<HTMLDivElement>;

  sedes: any[] = [];
  selectedSedeId: number | null = null;

  qrDataUrl = '';
  segundosRestantes = SEGUNDOS_RENOVACION;
  readonly segundosRenovacion = SEGUNDOS_RENOVACION;
  ahora = new Date();
  error = '';
  cargando = false;

  private timerSegundos: any;

  constructor(private http: HttpClient, private marcacionService: MarcacionService) {}

  ngOnInit(): void {
    this.http.get<any[]>(`${environment.apiUrl}/sedes`).subscribe({
      next: (data) => {
        this.sedes = data;
        const guardada = this.leerSedeGuardada();
        if (guardada && data.some(s => s.id === guardada)) {
          this.selectedSedeId = guardada;
          this.iniciar();
        }
      },
      error: () => this.error = 'No se pudieron cargar las sedes.'
    });
  }

  ngOnDestroy(): void {
    this.detener();
  }

  get sedeSeleccionada(): any {
    return this.sedes.find(s => s.id === Number(this.selectedSedeId));
  }

  onSedeChange(): void {
    this.guardarSede();
    this.iniciar();
  }

  iniciar(): void {
    this.detener();
    if (!this.selectedSedeId) {
      this.qrDataUrl = '';
      return;
    }
    this.renovarQr();
    this.timerSegundos = setInterval(() => {
      this.ahora = new Date();
      this.segundosRestantes--;
      if (this.segundosRestantes <= 0) {
        this.renovarQr();
      }
    }, 1000);
  }

  renovarQr(): void {
    if (!this.selectedSedeId) return;
    this.segundosRestantes = SEGUNDOS_RENOVACION;
    this.cargando = !this.qrDataUrl;
    this.marcacionService.obtenerQrDinamico(Number(this.selectedSedeId)).subscribe({
      next: async (res) => {
        try {
          this.qrDataUrl = await QRCode.toDataURL(res.token, { width: 420, margin: 1, errorCorrectionLevel: 'M' });
          this.error = '';
        } catch {
          this.error = 'No se pudo dibujar el código QR.';
        }
        this.cargando = false;
      },
      error: (err) => {
        this.cargando = false;
        // Se reintenta solo en el siguiente ciclo; el QR anterior deja de ser válido a los 60 s
        this.error = err.status === 403
          ? 'Tu usuario no tiene permiso para generar el QR (solo administrador o supervisor).'
          : 'No se pudo obtener un QR nuevo del servidor. Reintentando...';
      }
    });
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

  private detener(): void {
    if (this.timerSegundos) {
      clearInterval(this.timerSegundos);
      this.timerSegundos = null;
    }
  }

  private leerSedeGuardada(): number | null {
    try {
      const valor = localStorage.getItem(SEDE_STORAGE_KEY);
      return valor ? Number(valor) : null;
    } catch {
      return null;
    }
  }

  private guardarSede(): void {
    try {
      if (this.selectedSedeId) {
        localStorage.setItem(SEDE_STORAGE_KEY, String(this.selectedSedeId));
      } else {
        localStorage.removeItem(SEDE_STORAGE_KEY);
      }
    } catch {
      // Sin almacenamiento local: el kiosco solo pedirá la sede de nuevo al recargar
    }
  }
}
