# Checklist de pruebas: Sistema de Control de Asistencia

## A. Pruebas automatizadas (no necesitan MySQL)

```bash
cd backend
./mvnw test -Dtest="MarcacionControllerTest,ReglaJardineriaTest,ExportadorReportesTest"
```

Resultado esperado: `Tests run: 36, Failures: 0`.

| Clase | Casos | Requisito |
|---|---|---|
| `MarcacionControllerTest` | 26 | RF11 (QR válido, adulterado, expirado, de prueba, reutilizado, firmado por el kiosco), RF12 (anticipada, tardanza, salida anticipada), RF13 (geocerca, sede sin coordenadas), RF14 (incidencias), validación del área asignada, marcación sin conexión (hora del QR, reenvío, límite de 7 días, desfase, falta automática) |
| `ReglaJardineriaTest` | 5 | RN-03 (solo turno mañana, descanso dominical) |
| `ExportadorReportesTest` | 5 | RF21 (Excel con números reales y bloqueado contra edición, PDF válido) |

`BackendApplicationTests` levanta el contexto completo y necesita MySQL encendido.

## B. Pruebas manuales en local

Preparación:

1. Encender MySQL (XAMPP).
2. Arrancar el backend con `./mvnw spring-boot:run` y el frontend con `npx ng serve`.
3. Ingresar con `admin / admin123`.

Marca cada casilla al comprobarla.

### Datos maestros
- [ ] Crear sede con latitud, longitud y radio (usa tus coordenadas actuales para probar el GPS).
- [ ] Crear dos áreas en esa sede y una en otra sede.
- [ ] Registrar un operario (categoría Limpieza) con un área y un supervisor.
- [ ] Registrar un jardinero (categoría "Jardinería y Áreas Verdes"): su día de descanso queda en DOMINGO.
- [ ] El panel muestra la alerta de trabajadores sin área (RF05).

### Planificación (RF06–RF10, RN-03)
- [ ] Asignar un turno individual al operario para hoy.
- [ ] Asignar al volante un turno el martes sin justificación: rechaza (RF10). Con justificación: acepta.
- [ ] Asignar al jardinero el turno tarde o noche: rechaza con `REGLA_JARDINERIA`.
- [ ] Asignar al jardinero cualquier turno un domingo: rechaza, incluso con justificación.
- [ ] Planificación masiva **sin plantilla**: crea asignaciones todos los días menos el descanso.
- [ ] Planificación masiva **con plantilla** (Lun–Vie): no crea sábados ni domingos y el mensaje indica la plantilla.
- [ ] Botón "Usar en planificación" de una plantilla: abre la pestaña masiva con la plantilla elegida.
- [ ] Masiva con turno tarde en un área con jardineros: los excluye y los nombra.

### Marcación (RF11–RF14)
- [ ] Como admin, abrir **Kiosco QR de Marcación**, elegir la sede y ver que el QR se renueva cada 30 s.
- [ ] Ingresar como operario: entra directo a `/marcacion`, sin ver el panel administrativo.
- [ ] Escanear el QR del kiosco de **su** sede dentro del perímetro: entrada registrada (PUNTUAL o TARDANZA).
- [ ] Escanear el QR de **otra** sede: rechaza "no corresponde a tu área asignada" e incidencia AREA_NO_ASIGNADA.
- [ ] Operario sin área: rechaza e incidencia SIN_AREA.
- [ ] Marcar fuera del radio: rechaza e incidencia FUERA_DE_RANGO.
- [ ] Marcar más de 30 min antes del turno: rechaza (MARCACION_ANTICIPADA).
- [ ] Reusar un QR viejo (captura de pantalla de hace más de 75 s): rechaza (QR_INVALIDO).
- [ ] Sede sin latitud ni longitud: rechaza e incidencia SEDE_SIN_GEOCERCA.
- [ ] Escanear el mismo QR dos veces seguidas (entrada y luego salida antes de que rote): rechaza e incidencia QR_REUTILIZADO.
- [ ] Marcar salida antes del fin del turno: se registra, pero aparece la incidencia SALIDA_ANTICIPADA.
- [ ] Marcar salida: registrada. Marcar otra vez: "ya tienes registrada…".
- [ ] El operario puede cerrar sesión desde la pantalla de marcación.

### App instalable y marcación sin internet
Necesita el sitio con HTTPS (en el VPS) o `localhost` con el build de producción: el service worker no funciona con `ng serve`.
- [ ] Activar el kiosco de una sede desde el panel y luego abrir `/kiosco` en ese equipo: muestra el QR sin iniciar sesión.
- [ ] Desconectar el internet del kiosco: el QR se sigue renovando cada 30 s y aparece "Sin internet".
- [ ] Instalar la app en el celular del operario (Chrome → Instalar app) e iniciar sesión con señal.
- [ ] Cerrar la app, activar el modo avión y abrirla de nuevo: abre sin pedir sesión.
- [ ] En modo avión, escanear el QR y guardar la marcación: aparece en "marcaciones por enviar".
- [ ] Quitar el modo avión: la marcación se envía sola y en Asistencias sale con la hora del QR y la etiqueta "sin conexión".
- [ ] Guardar sin señal una entrada y una salida con el mismo QR: la salida se rechaza con QR_REUTILIZADO.

### Alertas e incidencias (RF15–RF16)
- [ ] El badge rojo del supervisor muestra el total de incidencias pendientes (se actualiza cada 30 s).
- [ ] Sin entrada a las 2 h del inicio del turno: el scheduler crea FALTA_O_TARDANZA_GRAVE (corre cada 30 min).
- [ ] Sin salida 1 h después del fin: SALIDA_NO_MARCADA.
- [ ] Turno nocturno (19:00–07:00): la entrada a las 00:30 cuenta como tardanza del día anterior y la salida a las 07:00 cierra ese registro.

### Registro manual y auditoría (RF17–RF19)
- [ ] El supervisor registra o corrige una asistencia: sin justificación no permite guardar.
- [ ] El cambio aparece en la auditoría con el valor anterior y el nuevo.

### Reportes (RF20–RF21)
- [ ] Tareo mensual: las cifras coinciden con las marcaciones de prueba.
- [ ] Filtros por sede, área y colaborador.
- [ ] **Exportar Excel**: el `.xlsx` abre en Excel con tildes y las columnas numéricas se pueden sumar.
- [ ] Intentar escribir en una celda del Excel exportado: Excel avisa que la hoja está protegida. "Desproteger hoja" pide una contraseña que nadie conoce, y no se pueden agregar ni borrar hojas.
- [ ] **Exportar PDF**: horizontal, con título, filtros y fecha de generación.
- [ ] Pestaña **Reporte Diario**: estados PUNTUAL, TARDANZA, FALTA, SIN_MARCAR y PROGRAMADO del día, con sede y área.
- [ ] Reporte diario exportado a Excel y PDF.

### Seguridad y roles
- [ ] El supervisor entra a Personal, Turnos, Asignaciones, Kiosco, Incidencias, Asistencias y Reportes.
- [ ] El supervisor **no** entra a Usuarios del sistema, Roles, Permisos, Sedes ni Áreas.
- [ ] El operario que escribe `/dashboard/reportes` en la barra termina en `/marcacion`.
- [ ] La respuesta JSON de `/api/users` no incluye el campo `password`.

## C. Antes de producción
- [ ] `npx ng build` sin errores y sin `localhost:8080` en `dist/`.
- [ ] Variables de entorno configuradas según `docs/DESPLIEGUE.md`.
- [ ] Sitio con HTTPS: sin HTTPS el navegador bloquea la cámara y el GPS.
- [ ] Contraseña del admin cambiada tras el primer ingreso.
