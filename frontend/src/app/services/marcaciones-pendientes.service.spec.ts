import { NgZone } from '@angular/core';
import { HttpErrorResponse } from '@angular/common/http';
import { of, throwError } from 'rxjs';
import { MarcacionesPendientesService } from './marcaciones-pendientes.service';
import { MarcacionService } from './marcacion.service';
import { AuthService } from './auth.service';

// Cola de marcaciones hechas sin internet: qué se borra y qué se conserva al intentar enviarlas
describe('MarcacionesPendientesService', () => {
  const COLA = 'marcaciones_pendientes';
  let marcar: jasmine.Spy;
  let servicio: MarcacionesPendientesService;

  beforeEach(() => {
    localStorage.removeItem(COLA);
    marcar = jasmine.createSpy('marcar');
    const marcacionService = { marcar } as unknown as MarcacionService;
    const authService = { getUser: () => ({ username: 'op1' }) } as unknown as AuthService;
    const zona = { run: (fn: () => void) => fn() } as unknown as NgZone;
    servicio = new MarcacionesPendientesService(marcacionService, authService, zona);
    servicio.guardar({ qrToken: 'ASIS:1:abc', tipo: 'ENTRADA', latitud: null, longitud: null, horaEscaneo: Date.now() });
  });

  afterEach(() => localStorage.removeItem(COLA));

  it('envía el QR y las horas del celular, y quita la marcación aceptada', async () => {
    marcar.and.returnValue(of('Marcación registrada'));

    await servicio.enviarPendientes();

    const [tipo, , , sinConexion] = marcar.calls.mostRecent().args;
    expect(tipo).toBe('ENTRADA');
    expect(sinConexion.qrToken).toBe('ASIS:1:abc');
    expect(typeof sinConexion.horaEnvio).toBe('number');
    expect(servicio.pendientesDelUsuario().length).toBe(0);
    expect(servicio.resultados$.value[0].aceptada).toBeTrue();
  });

  it('si el servidor la rechaza (400) se quita y se muestra el motivo', async () => {
    marcar.and.returnValue(throwError(() => new HttpErrorResponse({ status: 400, error: 'Día justificado' })));

    await servicio.enviarPendientes();

    expect(servicio.pendientesDelUsuario().length).toBe(0);
    expect(servicio.resultados$.value[0]).toEqual(jasmine.objectContaining({ aceptada: false, mensaje: 'Día justificado' }));
  });

  it('sin respuesta del servidor se conserva para el siguiente intento', async () => {
    marcar.and.returnValue(throwError(() => new HttpErrorResponse({ status: 0 })));

    await servicio.enviarPendientes();

    expect(servicio.pendientesDelUsuario().length).toBe(1);
  });

  it('con la sesión vencida (401) se conserva y avisa', async () => {
    marcar.and.returnValue(throwError(() => new HttpErrorResponse({ status: 401 })));

    await servicio.enviarPendientes();

    expect(servicio.pendientesDelUsuario().length).toBe(1);
    expect(servicio.estado$.value).toBe('sesion-vencida');
  });
});
