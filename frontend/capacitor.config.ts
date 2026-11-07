import type { CapacitorConfig } from '@capacitor/cli';

// App Android (APK): empaqueta el build de Angular para instalarlo en el celular del operario.
// Se compila con: npx ng build -c production,android && npx cap sync android
const config: CapacitorConfig = {
  appId: 'com.asistencia.app',
  appName: 'Asistencia',
  webDir: 'dist/frontend/browser',
  android: {
    // La app solo habla con el servidor por HTTPS
    allowMixedContent: false
  }
};

export default config;
