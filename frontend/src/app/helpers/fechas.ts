// Fechas en la zona horaria del equipo (Perú), no en UTC: toISOString() daría el día siguiente
// a partir de las 7 p. m.

/** Fecha local en formato yyyy-MM-dd (para inputs type="date" y la API). */
export function fechaLocal(d: Date): string {
  return `${d.getFullYear()}-${String(d.getMonth() + 1).padStart(2, '0')}-${String(d.getDate()).padStart(2, '0')}`;
}

export function hoyLocal(): string {
  return fechaLocal(new Date());
}

/** Hace `dias` días, en formato yyyy-MM-dd. */
export function haceDias(dias: number): string {
  const d = new Date();
  d.setDate(d.getDate() - dias);
  return fechaLocal(d);
}
