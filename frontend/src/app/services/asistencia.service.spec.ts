import { TestBed } from '@angular/core/testing';
import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { AsistenciaService } from './asistencia.service';
import { environment } from '../../environments/environment';

describe('AsistenciaService', () => {
  let servicio: AsistenciaService;
  let http: HttpTestingController;

  beforeEach(() => {
    TestBed.configureTestingModule({
      providers: [provideHttpClient(), provideHttpClientTesting()]
    });
    servicio = TestBed.inject(AsistenciaService);
    http = TestBed.inject(HttpTestingController);
  });

  afterEach(() => http.verify());

  it('pide una página filtrada y omite los filtros vacíos', () => {
    servicio.buscar({ desde: '2026-11-01', hasta: '2026-11-30', estado: '', texto: 'pérez', pagina: 2, tamano: 25 })
      .subscribe(p => expect(p.total).toBe(60));

    const req = http.expectOne(r => r.url === `${environment.apiUrl}/asistencias`);
    expect(req.request.params.get('desde')).toBe('2026-11-01');
    expect(req.request.params.get('texto')).toBe('pérez');
    expect(req.request.params.get('pagina')).toBe('2');
    expect(req.request.params.has('estado')).toBeFalse();
    req.flush({ contenido: [], total: 60, pagina: 2, tamano: 25, totalPaginas: 3 });
  });

  it('sube el sustento como formulario con el campo "archivo"', () => {
    const pdf = new File(['%PDF-1.4'], 'cita.pdf', { type: 'application/pdf' });
    servicio.subirSustento(7, pdf).subscribe();

    const req = http.expectOne(`${environment.apiUrl}/asistencias/7/sustento`);
    expect(req.request.method).toBe('POST');
    expect((req.request.body as FormData).get('archivo')).toEqual(jasmine.any(File));
    req.flush('ok');
  });
});
