import { Device } from '@capacitor/device';
import { esAppNativa } from '../services/auth.service';

const CLAVE_DISPOSITIVO = 'dispositivo_id';
let enMemoria: string | null = null;

/**
 * Identificador del celular con el que se marca. El servidor lo usa para que un mismo celular no marque
 * por dos trabajadores en pocas horas.
 * - En el APK: el identificador de Android del equipo (no cambia al reinstalar la app ni al borrar sus datos).
 * - En el navegador: un código aleatorio guardado en el propio navegador.
 */
export async function obtenerDispositivo(): Promise<string | null> {
  if (enMemoria) return enMemoria;
  if (esAppNativa()) {
    try {
      const { identifier } = await Device.getId();
      if (identifier) return (enMemoria = `android:${identifier}`);
    } catch {
      // se usa el identificador del navegador
    }
  }
  const delNavegador = idDelNavegador();
  return delNavegador ? (enMemoria = `web:${delNavegador}`) : null;
}

// Null si el navegador no deja guardar datos: sin identificador el servidor no aplica la regla
function idDelNavegador(): string | null {
  try {
    const guardado = localStorage.getItem(CLAVE_DISPOSITIVO);
    if (guardado) return guardado;
    const nuevo = crypto.randomUUID?.() ?? `${Date.now().toString(36)}-${Math.random().toString(36).slice(2)}`;
    localStorage.setItem(CLAVE_DISPOSITIVO, nuevo);
    return nuevo;
  } catch {
    return null;
  }
}
