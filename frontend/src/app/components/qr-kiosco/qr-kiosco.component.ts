import { Sede } from '../../models/dominio';
import { Component, OnInit } from '@angular/core';
import { CommonModule } from '@angular/common';
import { FormsModule } from '@angular/forms';
import { HttpClient, HttpErrorResponse } from '@angular/common/http';
import QRCode from 'qrcode';
import { MarcacionService, QrSede } from '../../services/marcacion.service';
import { ToastService } from '../../services/toast.service';
import { environment } from '../../../environments/environment';

// QR impreso de la sede: respaldo para marcar cuando no hay internet. Se ve, se imprime y se
// actualiza (al actualizarlo, los impresos anteriores y sus fotos dejan de servir).
@Component({
  selector: 'app-qr-kiosco',
  standalone: true,
  imports: [CommonModule, FormsModule],
  templateUrl: './qr-kiosco.component.html'
})
export class QrKioscoComponent implements OnInit {
  sedes: Sede[] = [];
  selectedSedeId: number | null = null;
  qr: QrSede | null = null;
  qrDataUrl = '';
  cargando = false;
  actualizando = false;
  error = '';

  constructor(
    private http: HttpClient,
    private marcacionService: MarcacionService,
    private toast: ToastService
  ) {}

  ngOnInit(): void {
    this.http.get<Sede[]>(`${environment.apiUrl}/sedes`).subscribe({
      next: (data) => this.sedes = data,
      error: () => this.error = 'No se pudieron cargar las sedes. Revisa la conexión a internet.'
    });
  }

  verQr(): void {
    if (!this.selectedSedeId) return;
    this.cargando = true;
    this.error = '';
    this.marcacionService.qrSede(Number(this.selectedSedeId)).subscribe({
      next: (qr) => this.mostrar(qr).finally(() => this.cargando = false),
      error: (err: HttpErrorResponse) => {
        this.cargando = false;
        this.qr = null;
        this.error = typeof err.error === 'string' ? err.error : 'No se pudo obtener el QR de la sede.';
      }
    });
  }

  actualizarQr(): void {
    if (!this.selectedSedeId || !confirm(
      'Se generará un QR nuevo para esta sede. Los QR impresos anteriores (y cualquier foto de ellos) dejarán de servir para marcar. '
      + 'Tendrás que imprimir y pegar el nuevo. ¿Continuar?')) {
      return;
    }
    this.actualizando = true;
    this.marcacionService.actualizarQrSede(Number(this.selectedSedeId)).subscribe({
      next: (qr) => {
        this.mostrar(qr).finally(() => this.actualizando = false);
        this.toast.exito('QR actualizado. Imprímelo y reemplaza el anterior.');
      },
      error: (err: HttpErrorResponse) => {
        this.actualizando = false;
        this.toast.error(typeof err.error === 'string' ? err.error : 'No se pudo actualizar el QR.');
      }
    });
  }

  private async mostrar(qr: QrSede): Promise<void> {
    this.qr = qr;
    this.qrDataUrl = await QRCode.toDataURL(qr.contenido, { width: 600, margin: 2, errorCorrectionLevel: 'M' });
  }

  imprimir(): void {
    if (!this.qr || !this.qrDataUrl) return;
    const ventana = window.open('', '_blank');
    if (!ventana) {
      this.toast.aviso('El navegador bloqueó la ventana de impresión. Usa "Descargar imagen" e imprímela.');
      return;
    }
    const sede = this.escapar(this.qr.sede);
    ventana.document.write(`<!doctype html><html><head><meta charset="utf-8"><title>QR ${sede}</title>
      <style>body{font-family:Arial,sans-serif;text-align:center;margin:40px}img{width:12cm;height:12cm}
      h1{font-size:28px;margin:0 0 8px}p{font-size:16px;color:#333}</style></head>
      <body><h1>${sede}</h1><p>Marcación de asistencia <strong>solo cuando no hay internet</strong></p>
      <img src="${this.qrDataUrl}" alt="QR"><p>Abre la app, toca <strong>Escanear QR de la sede</strong> y apunta la cámara a este código.</p>
      <script>window.onload=function(){window.print();}</script></body></html>`);
    ventana.document.close();
  }

  get nombreArchivo(): string {
    return `qr-${(this.qr?.sede ?? 'sede').toLowerCase().replace(/[^a-z0-9]+/g, '-')}.png`;
  }

  private escapar(texto: string): string {
    return texto.replace(/[&<>"']/g, c => ({ '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;' }[c]!));
  }
}
