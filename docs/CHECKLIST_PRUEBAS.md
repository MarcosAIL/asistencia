# Checklist de pruebas: Sistema de Control de Asistencia

## A. Pruebas automatizadas (no necesitan MySQL)

```bash
cd backend
./mvnw test -Dtest="MarcacionControllerTest,ReglaJardineriaTest,ExportadorReportesTest"
```

Resultado esperado: `Tests run: 36, Failures: 0`.

| Clase | Casos | Requisito |
|---|---|---|
| `MarcacionControllerTest` | 30 | Marcación con botón + GPS (geocerca, sede más cercana, sin GPS, sede sin coordenadas), RF12 (anticipada, tardanza, salida anticipada), RF14 (incidencias), área asignada, QR impreso (crear, actualizar, código oculto en el JSON) y marcación sin conexión (hora del escaneo, reloj desfasado, QR inventado/de otra sede/reemplazado, límite de 3 días, GPS fuera de la sede, sin GPS, compañeros con internet, reenvío, falta automática) |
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

### Marcación (RF12–RF14)
- [ ] Ingresar como operario: entra directo a `/marcacion`, sin ver el panel administrativo.
- [ ] Con internet, dentro del perímetro de **su** sede, tocar **Marcar asistencia**: entrada registrada (PUNTUAL o TARDANZA), sin escanear nada.
- [ ] Operario con áreas en dos sedes: queda registrada la sede más cercana a su ubicación.
- [ ] Operario sin área: rechaza e incidencia SIN_AREA.
- [ ] Marcar fuera del radio: rechaza e incidencia FUERA_DE_RANGO.
- [ ] Marcar más de 30 min antes del turno: rechaza (MARCACION_ANTICIPADA).
- [ ] Sede sin latitud ni longitud: rechaza e incidencia SEDE_SIN_GEOCERCA.
- [ ] Marcar salida antes del fin del turno: se registra, pero aparece la incidencia SALIDA_ANTICIPADA.
- [ ] Marcar salida: registrada. Marcar otra vez: "ya tienes registrada…".
- [ ] El operario puede cerrar sesión desde la pantalla de marcación.

### QR impreso y marcación sin internet
- [ ] Como admin, abrir **QR de la Sede (sin internet)**, elegir la sede, **Ver QR** e **Imprimir**.
- [ ] **Actualizar QR**: pide confirmación y muestra un QR distinto.
- [ ] Instalar la app en el celular del operario e iniciar sesión con señal.
- [ ] Cerrar la app, activar el modo avión y abrirla de nuevo: abre sin pedir sesión y muestra **Escanear QR de la sede** (no hay opción de subir imagen ni de escribir el código).
- [ ] En modo avión, escanear el QR impreso: la marcación aparece en "marcaciones por enviar".
- [ ] Quitar el modo avión: la marcación se envía sola y en Asistencias sale con la hora del escaneo y la etiqueta "sin conexión".
- [ ] Escanear un QR impreso **antes** de actualizarlo y enviarlo después: se acepta. Escanear el viejo **después** de actualizarlo: rechaza (QR_INVALIDO).
- [ ] Escanear sin conexión el QR de **otra** sede: rechaza (AREA_NO_ASIGNADA).
- [ ] Escanear una foto del QR desde fuera de la sede con el GPS activo: rechaza (FUERA_DE_RANGO).
- [ ] Marcar sin conexión mientras un compañero de la sede marca con internet: incidencia SIN_CONEXION_CON_RED.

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
- [ ] El supervisor entra a Personal, Turnos, Asignaciones, QR de la Sede, Incidencias, Asistencias y Reportes.
- [ ] El supervisor **no** entra a Usuarios del sistema, Roles, Permisos, Sedes ni Áreas.
- [ ] El operario que escribe `/dashboard/reportes` en la barra termina en `/marcacion`.
- [ ] La respuesta JSON de `/api/users` no incluye el campo `password`.

## C. Antes de producción
- [ ] `npx ng build` sin errores y sin `localhost:8080` en `dist/`.
- [ ] Variables de entorno configuradas según `docs/DESPLIEGUE.md`.
- [ ] Sitio con HTTPS: sin HTTPS el navegador bloquea la cámara y el GPS.
- [ ] Contraseña del admin cambiada tras el primer ingreso.
