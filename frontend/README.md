# Frontend: Sistema de Control de Asistencia

Angular 18 + Tailwind CSS, instalable como PWA y empaquetado como APK de Android con Capacitor.

- `npx ng serve`: servidor de desarrollo en `http://localhost:4200/` (la API en `http://localhost:8080/api`).
- `npx ng build`: compila a `dist/frontend/browser/`; en producción la API es `/api` (mismo dominio).
- `npx ng test`: pruebas unitarias.
- `public/.htaccess` y `public/api-puente.php`: configuración de Apache para cPanel. En hosting compartido `/api` pasa por el puente PHP al backend (`127.0.0.1:8080`).
- `android/`: proyecto de Capacitor; GitHub Actions genera el APK (`.github/workflows/android-apk.yml`).

Despliegue completo: `../docs/DESPLIEGUE.md`. Lista de pruebas: `../docs/CHECKLIST_PRUEBAS.md`.
