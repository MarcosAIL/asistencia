export interface Usuario {
  id?: number;
  username: string;
  password?: string;
  nombres: string;
  apellidos: string;
  dni: string;
  telefono: string;
  activo: boolean;
  eliminado?: boolean;
  roles?: any[];
  areas?: any[];
}

export interface JwtResponse {
  token: string;
  type: string;
  id: number;
  username: string;
  roles: string[];
  urls: string[];
}
