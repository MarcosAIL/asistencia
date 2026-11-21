import { fechaLocal, haceDias, hoyLocal } from './fechas';

describe('fechas locales', () => {
  it('formatea con ceros y en hora local', () => {
    expect(fechaLocal(new Date(2026, 0, 5, 23, 30))).toBe('2026-01-05');
  });

  it('a las 11 p. m. sigue siendo el mismo día (toISOString daría el siguiente en Perú)', () => {
    expect(fechaLocal(new Date(2026, 10, 10, 23, 59))).toBe('2026-11-10');
  });

  it('hoy y hace N días', () => {
    const hoy = new Date();
    expect(hoyLocal()).toBe(fechaLocal(hoy));
    const ayer = new Date();
    ayer.setDate(ayer.getDate() - 1);
    expect(haceDias(1)).toBe(fechaLocal(ayer));
  });
});
