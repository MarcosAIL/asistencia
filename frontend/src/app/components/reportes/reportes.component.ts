import { Component, OnInit } from '@angular/core';
import { CommonModule } from '@angular/common';
import { FormsModule } from '@angular/forms';
import { ReporteService } from '../../services/reporte.service';

@Component({
  selector: 'app-reportes',
  standalone: true,
  imports: [CommonModule, FormsModule],
  templateUrl: './reportes.component.html'
})
export class ReportesComponent implements OnInit {
  reporte: any[] = [];
  loading = false;
  
  selectedYear: number = new Date().getFullYear();
  selectedMonth: number = new Date().getMonth() + 1; // 1-12
  
  years: number[] = [this.selectedYear - 1, this.selectedYear, this.selectedYear + 1];
  months = [
    { value: 1, label: 'Enero' },
    { value: 2, label: 'Febrero' },
    { value: 3, label: 'Marzo' },
    { value: 4, label: 'Abril' },
    { value: 5, label: 'Mayo' },
    { value: 6, label: 'Junio' },
    { value: 7, label: 'Julio' },
    { value: 8, label: 'Agosto' },
    { value: 9, label: 'Septiembre' },
    { value: 10, label: 'Octubre' },
    { value: 11, label: 'Noviembre' },
    { value: 12, label: 'Diciembre' }
  ];

  constructor(private reporteService: ReporteService) {}

  ngOnInit(): void {
    this.generarReporte();
  }

  generarReporte(): void {
    this.loading = true;
    this.reporteService.getTareoMensual(this.selectedYear, this.selectedMonth).subscribe({
      next: (data) => {
        this.reporte = data;
        this.loading = false;
      },
      error: (e) => {
        console.error(e);
        this.loading = false;
      }
    });
  }

  exportarCSV(): void {
    // Autenticación en la URL de exportación requeriría interceptor de tokens para la descarga,
    // o simplemente abrir la URL en una nueva pestaña enviando un token, pero como es GET directo,
    // podríamos bajarlo vía blob
    // En una app real lo manejaríamos con http blob
    const url = this.reporteService.getExportUrl(this.selectedYear, this.selectedMonth);
    window.open(url, '_blank');
  }

  imprimirPDF(): void {
    window.print();
  }
}
