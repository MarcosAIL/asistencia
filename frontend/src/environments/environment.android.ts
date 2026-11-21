// App Android (APK con Capacitor): la app vive en el celular y llama al servidor por su dirección completa.
// GitHub Actions reemplaza esta URL con la variable API_URL del repositorio al generar el APK.
export const environment = {
  production: true,
  apiUrl: 'https://asistencia.siggppt.com/api',
  empresa: 'Prestige Service S.A.',
  // El APK ya trae la app dentro del celular: no necesita service worker para abrir sin internet
  serviceWorker: false
};
