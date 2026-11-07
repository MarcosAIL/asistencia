// Producción (VPS): Nginx sirve el frontend y redirige /api al backend en el mismo dominio
export const environment = {
  production: true,
  apiUrl: '/api',
  serviceWorker: true
};
