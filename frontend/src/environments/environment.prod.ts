// Producción (VPS): Nginx sirve el frontend y redirige /api al backend en el mismo dominio
export const environment = {
  production: true,
  apiUrl: '/api',
  empresa: 'Prestige Service S.A.',
  serviceWorker: true
};
