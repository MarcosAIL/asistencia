import { fakeAsync, tick } from '@angular/core/testing';
import { ToastService, mensajeDeError } from './toast.service';

describe('ToastService', () => {
  it('muestra un aviso y lo quita solo', fakeAsync(() => {
    const servicio = new ToastService();
    servicio.exito('Guardado');
    expect(servicio.toasts().map(t => t.texto)).toEqual(['Guardado']);
    expect(servicio.toasts()[0].tipo).toBe('exito');

    tick(4000);
    expect(servicio.toasts().length).toBe(0);
  }));

  it('los errores duran más que los avisos de éxito', fakeAsync(() => {
    const servicio = new ToastService();
    servicio.error('Falló');
    tick(4000);
    expect(servicio.toasts().length).toBe(1);
    tick(3000);
    expect(servicio.toasts().length).toBe(0);
  }));

  it('mantiene como máximo 4 avisos a la vez', fakeAsync(() => {
    const servicio = new ToastService();
    for (let i = 1; i <= 6; i++) servicio.aviso('Aviso ' + i);
    expect(servicio.toasts().map(t => t.texto)).toEqual(['Aviso 3', 'Aviso 4', 'Aviso 5', 'Aviso 6']);
    tick(5000);
  }));

  it('se puede cerrar a mano', fakeAsync(() => {
    const servicio = new ToastService();
    servicio.aviso('Hola');
    servicio.cerrar(servicio.toasts()[0].id);
    expect(servicio.toasts().length).toBe(0);
    tick(5000);
  }));
});

describe('mensajeDeError', () => {
  it('usa el texto que devolvió el servidor', () => {
    expect(mensajeDeError({ error: 'Solo se aceptan archivos PDF.' }, 'x')).toBe('Solo se aceptan archivos PDF.');
  });

  it('usa el campo message de una respuesta JSON', () => {
    expect(mensajeDeError({ error: { message: 'Cuenta bloqueada' } }, 'x')).toBe('Cuenta bloqueada');
  });

  it('usa el texto por defecto si no hay mensaje', () => {
    expect(mensajeDeError({ error: null }, 'Error al guardar')).toBe('Error al guardar');
    expect(mensajeDeError(null, 'Error al guardar')).toBe('Error al guardar');
  });
});
