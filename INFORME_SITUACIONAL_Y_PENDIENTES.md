# Informe Situacional, Técnico y Cotejo de Requerimientos

> **Documento histórico (octubre 2026).** Describe el estado del sistema antes de terminarlo; los porcentajes y pendientes ya no son vigentes. La documentación actual está en `docs/DESPLIEGUE.md`, `docs/CHECKLIST_PRUEBAS.md` y en la Documentación Técnica y el Manual de Usuario v2 (versión 2.1, 07/12/2026).

## Sistema de Control de Asistencia Hospitalaria

- **Fecha:** Octubre 2026
- **Proyecto:** Sistema de Control de Asistencia
- **Tecnologías:** Spring Boot 4.1.0 (Java 17), Angular 18, MySQL, Spring Security (JWT), Tailwind CSS.
- **Autor de Análisis:** Marcos Aarón Infante León / Antigravity AI

---

## 1. Resumen Ejecutivo del Proyecto

El sistema se encuentra en un estado **MVP / Beta Avanzado (aprox. 70% completado)**. 

- **Backend (Spring Boot):** La compilación y ejecución concluyen sin errores (`BUILD SUCCESS`). Dispone de persistencia relacional con JPA/Hibernate sobre MySQL, capa de seguridad basada en tokens JWT con BCrypt, y arquitectura modular por capas (Controllers, Repositories, Models, Schedulers y Security).
- **Frontend (Angular):** Compila exitosamente (`ng build` con 0 errores). Dispone de rutas mapeadas, guardianes de autenticación (`authGuard`), interceptor HTTP de JWT y diseño responsivo basado en Tailwind CSS.

### Semáforo de Cumplimiento por Módulos
| Módulo | % Implementación | Estado |
|---|:---:|:---:|
| 1. Gestión de Usuarios, Roles y Estructura (`RF01` - `RF05`) | **65%** | 🟡 Parcial |
| 2. Gestión de Horarios y Planificación (`RF06` - `RF10`) | **35%** | 🔴 Pendiente Crítico |
| 3. Control de Asistencia y Validación Antifraude (`RF11` - `RF14`) | **75%** | 🟢 Operativo con detalles |
| 4. Gestión de Incidencias y Control Manual (`RF15` - `RF17`) | **80%** | 🟢 Muy Avanzado |
| 5. Auditoría y Trazabilidad (`RF18` - `RF19`) | **55%** | 🟡 Parcial |
| 6. Horas, Tareo y Reportes (`RF20` - `RF21`) | **65%** | 🟡 Parcial |
| 7. Requerimientos No Funcionales (`RNF01` - `RNF07`) | **80%** | 🟢 Operativo |

---

## 2. Cotejo Detallado de Requerimientos Funcionales (RF)

### Módulo 1: Gestión de Usuarios, Roles y Estructura

#### RF01: Registro, consulta, activación y desactivación de trabajadores con datos personales y categorías asociadas
- **Estado:** 🟡 Parcial (70%)
- **Implementado:**
  - CRUD completo en `UserController` (`/api/users`).
  - Borrado lógico (`eliminado = true`) y alternancia de estado activo/inactivo (`activo`).
  - Interfaz de administración en `PersonalComponent`.
- **Falta:**
  - La entidad `Categoria` existe en base de datos, pero **no está vinculada en el controlador ni en el formulario del frontend**.
  - No se permite asignar áreas de trabajo al personal desde la interfaz.

#### RF02: Gestión de roles y restricción de accesos por rol
- **Estado:** 🟢 Operativo (90%)
- **Implementado:**
  - Roles inicializados (`ROLE_ADMIN`, `ROLE_SUPERVISOR`, `ROLE_OPERARIO`, `ROLE_VOLANTE`).
  - Privilegios granulares en BD (`Privilegio`), endpoints protegidos con `@PreAuthorize`.
  - Interfaces operativas en `RolesComponent` y `PermisosComponent`.
  - Rutas frontend protegidas con `authGuard`.
- **Falta:**
  - Ocultamiento dinámico de botones/acciones en el menú lateral según privilegios finos del usuario logueado.

#### RF03: Autenticación de usuarios mediante credenciales seguras
- **Estado:** 🟢 Completo (100%)
- **Implementado:**
  - Flujo de login con JWT en `AuthController` (`/api/auth/login`).
  - Cifrado de contraseñas con `BCryptPasswordEncoder`.
  - `LoginComponent` funcional que almacena el token y redirige al dashboard.

#### RF04: Registro y modificación de sedes hospitalarias y sus respectivas áreas de trabajo
- **Estado:** 🟡 Parcial (50%)
- **Implementado:**
  - CRUD básico de sedes (nombre, ciudad, provincia, dirección) en `SedeController` y `SedesComponent`.
- **Falta:**
  - **Campos GPS de Sede:** La tabla tiene `latitud`, `longitud` y `radioPermitido`, pero en el frontend **no existen campos para ingresarlos** y el controlador no los actualiza en el método `PUT`.
  - **Módulo de Áreas inexistente:** La entidad `Area` existe en BD, pero no existe `AreaController` ni pantalla para crear/editar áreas dentro de una sede hospitalaria.
  - No existe vinculación de operarios a áreas/sedes.

#### RF05: Notificación automática al supervisor de trabajadores sin área asignada
- **Estado:** 🔴 Pendiente (15%)
- **Implementado:**
  - Tarjeta informativa en la vista principal (`DashboardHomeComponent`), pero con datos estáticos (`-`).
- **Falta:**
  - Endpoint en backend para listar usuarios con lista de áreas vacía.
  - Conexión del frontend al endpoint para mostrar la alerta y cantidad real en el panel.

---

### Módulo 2: Gestión de Horarios y Planificación

#### RF06: Registro y modificación de turnos laborales con horarios y días de descanso
- **Estado:** 🟡 Parcial (60%)
- **Implementado:**
  - CRUD de turnos (`TurnoController`, `TurnosComponent`) con `horaInicio`, `horaFin` e indicador de turno nocturno (`esNocturno`).
- **Falta:**
  - La entidad `Turno` no contempla la configuración de días de descanso asignados por turno o puesto.

#### RF07: Planificación del personal por área (asignaciones diarias y consolidaciones mensuales)
- **Estado:** 🟡 Parcial (40%)
- **Implementado:**
  - Asignación manual 1 a 1 (un trabajador, una fecha, un turno) en `AsignacionTurnoController` y `AsignacionTurnosComponent`.
- **Falta:**
  - Planificación masiva por área (ej. asignar un turno a todos los trabajadores de un área a la vez en un rango de fechas).
  - Matriz interactiva de calendario mensual de turnos.

#### RF08: Plantillas de horarios predefinidos por puesto (ej. 6x1, jardinería, rotativo)
- **Estado:** 🔴 No implementado (0%)
- **Falta:**
  - No existe modelo, controlador ni interfaz para crear ni aplicar plantillas de horarios recurrentes.

#### RF09: Asignación y modificación diaria de turnos para el personal volante
- **Estado:** 🟡 Parcial (50%)
- **Implementado:**
  - Se pueden crear asignaciones diarias puntuales para cualquier empleado.
- **Falta:**
  - Vista especializada para el rol `ROLE_VOLANTE` que facilite sus reasignaciones diarias de sede y área.

#### RF10: Advertencia restrictiva en días de descanso de volantes (con justificación obligatoria)
- **Estado:** 🔴 No implementado (0%)
- **Falta:**
  - Configuración de día preferencial de descanso para el trabajador volante.
  - Validación en backend que detecte el día y rechace la asignación si no incluye una justificación.
  - Alerta/modal en frontend que solicite obligatoriamente la justificación antes de guardar.

---

### Módulo 3: Control de Asistencia y Validación Antifraude

#### RF11: Registro de asistencia (entrada/salida) con código QR dinámico
- **Estado:** 🟡 Parcial (40%)
- **Implementado:**
  - Pantalla `/marcacion` y backend en `MarcacionController` recibiendo `qrToken`.
- **Falta:**
  - **Escáner de Cámara:** En frontend es actualmente un campo de texto; falta integrar lector por cámara web/móvil (ej. `html5-qrcode`).
  - **QR Dinámico:** El backend solo valida que el texto no esté vacío. Falta generar códigos temporales que expiren en 15-30 segundos para evitar fraudes por capturas de pantalla.

#### RF12: Captura de hora del servidor y validación de rango permitido (-30 min)
- **Estado:** 🟢 Operativo (85%)
- **Implementado:**
  - Toma la hora del servidor (`LocalDate.now()`, `LocalTime.now()`).
  - Bloquea marcaciones con más de 30 minutos de anticipación al inicio del turno.
- **Falta:**
  - Tratamiento explícito de turnos nocturnos con cruce de medianoche en las comparaciones horarias.

#### RF13: Validación estricta de geolocalización perimetral (Haversine)
- **Estado:** 🟢 Operativo (75%)
- **Implementado:**
  - Fórmula de Haversine implementada en `MarcacionController` para calcular la distancia en metros vs la sede.
  - Captura GPS nativa en frontend (`navigator.geolocation`).
- **Falta:**
  - Al no poderse ingresar coordenadas en la pantalla de Sedes, el backend bypassa la validación cuando las coordenadas son nulas.

#### RF14: Registro automático de incidencias ante rechazos de marcación
- **Estado:** 🟢 Completo (100%)
- **Implementado:**
  - `MarcacionController` genera incidencias automáticas con causas: `QR_INVALIDO`, `SIN_TURNO`, `MARCACION_ANTICIPADA`, `FUERA_DE_RANGO`, `SALIDA_SIN_ENTRADA`.

---

### Módulo 4: Gestión de Incidencias y Control Manual

#### RF15: Detección automática de tardanzas e inasistencias
- **Estado:** 🟢 Operativo (80%)
- **Implementado:**
  - En marcación se clasifica automáticamente como `TARDANZA` si supera la hora de inicio.
  - Cron job `AsistenciaScheduler` (cada 30 min) detecta retrasos graves (>2 horas).
- **Falta:**
  - Insertar físicamente el registro con estado `FALTA` en la tabla `asistencias` al terminar el turno si el empleado nunca marcó.

#### RF16: Alertas al supervisor tras 2 horas de retraso u omisión de salida
- **Estado:** 🟢 Operativo (85%)
- **Implementado:**
  - `AsistenciaScheduler` genera incidencias `FALTA_O_TARDANZA_GRAVE` y `SALIDA_NO_MARCADA`.
  - Visualización operativa en `IncidenciasComponent`.
- **Falta:**
  - Notificación en tiempo real o insignia visual en la barra superior del supervisor.

#### RF17: Modificación o registro manual de asistencia con justificación obligatoria
- **Estado:** 🟡 Parcial (70%)
- **Implementado:**
  - `AsistenciasManualesComponent` permite modificar entradas, salidas y estados de registros existentes exigiendo justificación obligatoria.
- **Falta:**
  - Posibilidad de **crear un registro manual desde cero** para trabajadores que no marcaron entrada ni salida.

---

### Módulo 5: Auditoría y Trazabilidad

#### RF18: Registro de auditoría inmutable en cambios manuales
- **Estado:** 🟡 Parcial (60%)
- **Implementado:**
  - La tabla `AuditoriaAsistencia` guarda copias inmutables de: supervisor responsable, fecha/hora exacta, campo modificado, valor anterior, valor nuevo y justificación.
- **Falta:**
  - Endpoint en backend para consultar la auditoría (`GET /api/asistencias/auditoria`).
  - Pantalla o modal en el frontend para auditar y consultar dicho historial.

#### RF19: Trazas automáticas de accesos al sistema e incidencias
- **Estado:** 🟡 Parcial (50%)
- **Implementado:**
  - Trazabilidad de incidencias operativa.
- **Falta:**
  - Registro de log de inicios de sesión en `AuthController` (usuario, IP, timestamp, éxito/fallo).

---

### Módulo 6: Cálculo de Horas, Tareo y Reportes

#### RF20: Cálculo automático de tareo mensual (días, horas, faltas, tardanzas, extras)
- **Estado:** 🟢 Operativo (80%)
- **Implementado:**
  - `ReporteController.getTareoMensual` procesa: días asignados, días asistidos, faltas, tardanzas, minutos totales de tardanza, horas esperadas y horas reales trabajadas.
- **Falta:**
  - Cálculo formal de **horas extras** (diferencial sobre la jornada estipulada o nocturna).

#### RF21: Reportes configurables y exportación directa (PDF y Excel)
- **Estado:** 🟡 Parcial (50%)
- **Implementado:**
  - Visualización mensual en `ReportesComponent` y exportador a CSV en backend.
- **Falta:**
  - **Filtros avanzados:** Faltan filtros por sede, por área y por trabajador individual.
  - **Descarga CSV:** El frontend invoca `window.open(url)` sin token de autorización Bearer, provocando error 401. Debe descargarse en memoria como `Blob`.
  - **Generación de PDF:** Actualmente se utiliza `window.print()` en lugar de un archivo PDF estructurado descargable.

---

### Módulo 7: Requerimientos No Funcionales (RNF)

- **RNF01 (Seguridad - Cifrado):** 🟢 **100%** (`BCrypt` y tokens JWT).
- **RNF02 (Disponibilidad):** 🟢 **100%** (Servicios REST desacoplados).
- **RNF03 (Compatibilidad Android):** 🟡 **70%** (Web responsiva; pendiente empaquetado PWA o APK mediante Capacitor/Cordova).
- **RNF04 (Rendimiento GPS/QR):** 🟢 **90%** (Cálculo matemático directo en backend y GPS nativo del navegador).
- **RNF05 (Usabilidad para operarios):** 🟡 **70%** (Interfaz limpia, pero requiere escaneo real por cámara para evitar digitación manual).
- **RNF06 (Concurrencia):** 🟢 **100%** (Arquitectura Spring Boot con pool de conexiones HikariCP).
- **RNF07 (Mantenibilidad):** 🟢 **100%** (Código modular, desacoplado y limpio).

---

## 3. Backlog Accionable de Tareas Pendientes

### 🔴 Prioridad 1: Crítico y Funcionalidades Base
1. **Configuración GPS en Sedes:**
   - Añadir inputs de latitud, longitud y radio permitido en `SedesComponent.html`.
   - Modificar `SedeController.java` para que actualice estos tres campos en el método `PUT`.
2. **Módulo de Áreas de Trabajo:**
   - Crear `AreaController.java` (CRUD de áreas vinculadas a una sede).
   - Crear componente e interfaz en Angular para gestionar las áreas dentro de cada sede.
3. **Categoría y Área en Gestión de Personal:**
   - Añadir selectores de categoría y áreas en el formulario modal de `PersonalComponent`.
   - Actualizar `UserController.java` para persistir la categoría y las áreas del trabajador.
4. **Alerta de Trabajadores sin Área (RF05):**
   - Implementar endpoint `/api/users/sin-area` en el backend.
   - Conectar la tarjeta correspondiente en `DashboardHomeComponent`.
5. **Cámara para Marcación QR (RF11):**
   - Integrar escáner por cámara (`html5-qrcode`) en `MarcacionComponent`.
6. **Descarga Segura de Reportes (RF21):**
   - Corregir el método `exportarCSV()` en `ReportesComponent` utilizando `HttpClient` con respuesta tipo `Blob` para incluir el token JWT en las cabeceras.

### 🟡 Prioridad 2: Reglas de Negocio y Auditoría
7. **Restricción de Descanso en Volantes (RF10):**
   - Definir campo de día de descanso para el personal volante.
   - En `AsignacionTurnoController`, exigir justificación obligatoria si la fecha coincide con el día de descanso.
   - Mostrar modal restrictivo en la vista de asignación de turnos.
8. **Consulta de Auditoría Inmutable (RF18):**
   - Crear endpoint `GET /api/asistencias/auditoria`.
   - Agregar modal o vista en Angular para que los supervisores puedan consultar el historial inmutable de cambios manuales.
9. **Creación de Asistencia Manual desde Cero (RF17):**
   - Crear endpoint `POST /api/asistencias` para registrar asistencias de operarios que no marcaron.
10. **Filtros Avanzados en Tareo (RF21):**
    - Añadir selectores de sede, área y trabajador en `ReportesComponent`.
11. **Cálculo de Horas Extras (RF20):**
    - Incorporar el cálculo de horas excedentes en `ReporteTareoDTO`.

### 🔵 Prioridad 3: Mejoras de Experiencia y Despliegue
12. **Plantillas de Turnos (RF08):**
    - Módulo para aplicar programaciones estándar recurrentes (ej. 6x1).
13. **Exportación Formal a PDF:**
    - Generar PDF estructurado (mediante librería en frontend como `jspdf` o en backend con `iText`).
14. **Trazas de Login (RF19):**
    - Registrar intentos de inicio de sesión exitosos y fallidos con IP y marca de tiempo.
15. **Empaquetado PWA / APK (RNF03):**
    - Configurar `manifest.json` y service workers para instalación directa en teléfonos Android de los operarios.
