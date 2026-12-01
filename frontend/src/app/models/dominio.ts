// Tipos de los datos que devuelve el backend. Las fechas llegan como texto ISO ("2026-11-10")
// y las horas como "07:00:00".
import type { Area } from '../services/area.service';

export type { Area };

export interface Sede {
  id: number;
  nombre: string;
  direccion?: string | null;
  ciudad?: string | null;
  provincia?: string | null;
  latitud?: number | null;
  longitud?: number | null;
  radioPermitido?: number | null;
}

export interface Privilegio {
  id: number;
  nombre?: string;
  url?: string;
  descripcion?: string;
}

export interface Rol {
  id: number;
  nombre: string;
  privilegios?: Privilegio[];
}

export interface Categoria {
  id: number;
  nombre: string;
  descripcion?: string | null;
}

export interface Turno {
  id: number;
  nombre: string;
  horaInicio: string;
  horaFin: string;
  esNocturno?: boolean;
}

export type TipoContrato = 'PLANILLA' | 'RH';

export interface Usuario {
  id: number;
  username: string;
  nombres: string;
  apellidos: string;
  dni: string;
  telefono?: string | null;
  activo?: boolean;
  eliminado?: boolean;
  diaDescanso?: string | null;
  roles: Rol[];
  areas?: Area[];
  categoria?: Categoria | null;
  fechaIngreso?: string | null;
  tipoContrato?: TipoContrato | null;
  banco?: string | null;
  numeroCuenta?: string | null;
  regimenPensionario?: string | null;
  bloqueadoHasta?: string | null;
}

export interface AsignacionTurno {
  id: number;
  usuario: Usuario;
  turno: Turno;
  fecha: string;
  sedeOverride?: Sede | null;
  areaOverride?: Area | null;
  justificacion?: string | null;
}

export type EstadoAsistencia = 'PUNTUAL' | 'TARDANZA' | 'FALTA' | 'JUSTIFICADO' | 'INCOMPLETO';
export type TipoAusencia = 'V' | 'CITT' | 'DM' | 'LS' | 'F';

export interface Asistencia {
  id: number;
  usuario: Usuario;
  fecha: string;
  horaEntrada?: string | null;
  horaSalida?: string | null;
  estado?: EstadoAsistencia | null;
  motivoJustificacion?: string | null;
  tipoAusencia?: TipoAusencia | null;
  observacion?: string | null;
  sustentoNombre?: string | null;
  entradaSinConexion?: boolean | null;
  salidaSinConexion?: boolean | null;
  asignacionId?: number | null;
  turnoNombre?: string | null;
}

/** Página de resultados del servidor. */
export interface Pagina<T> {
  contenido: T[];
  total: number;
  pagina: number;
  tamano: number;
  totalPaginas: number;
}

export interface AuditoriaAsistencia {
  id: number;
  asistencia?: Asistencia | null;
  supervisorResponsable?: Usuario | null;
  fechaModificacion: string;
  campoModificado: string;
  valorAnterior?: string | null;
  valorNuevo?: string | null;
  motivoCambio?: string | null;
}

export interface AuditoriaAcceso {
  id: number;
  username: string;
  ipAddress?: string | null;
  fechaHora: string;
  exito: boolean;
  mensaje?: string | null;
  userAgent?: string | null;
}

export interface ReporteTareo {
  usuarioId: number;
  nombres: string;
  apellidos: string;
  dni: string;
  fechaIngreso?: string | null;
  tipoContrato?: TipoContrato | null;
  banco?: string | null;
  numeroCuenta?: string | null;
  regimenPensionario?: string | null;
  diasAsignados: number;
  diasAsistidos: number;
  justificados: number;
  faltas: number;
  tardanzas: number;
  totalMinutosTardanza: number;
  horasTrabajadasReal: number;
  horasEsperadas: number;
  horasExtras: number;
  dias: string[];
  diasLaborados: number;
  observacion?: string | null;
  /** Solo en pantalla: último texto guardado, para no reenviar si no cambió */
  _obsGuardada?: string;
}

export interface ReporteDiario {
  usuarioId: number;
  nombres: string;
  apellidos: string;
  dni: string;
  sede: string;
  area: string;
  turno?: string | null;
  horaInicioTurno?: string | null;
  horaFinTurno?: string | null;
  horaEntrada?: string | null;
  horaSalida?: string | null;
  estado: string;
  minutosTardanza: number;
  horasTrabajadas: number;
  observacion?: string | null;
}

export interface Feriado {
  id: number;
  fecha: string;
  descripcion: string;
}

/** Usuario guardado en el navegador tras iniciar sesión. */
export interface UsuarioSesion {
  id: number;
  username: string;
  roles: string[];
  urls?: string[];
  token?: string;
  accessToken?: string;
  debeCambiarPassword?: boolean;
}
