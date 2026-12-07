# Despliegue en el VPS

> Dominio de producción: **asistencia.siggppt.com**. Si el servidor usa **cPanel/WHM** (Apache) en vez de Nginx, el `.htaccess` ya viene incluido en `frontend/public/` y reemplaza la sección 6.
>
> En **hosting compartido** (cPanel sin `mod_proxy`) el `.htaccess` no puede reenviar `/api` con `[P]`: lo pasa a `api-puente.php` (también en `frontend/public/`), que reenvía cada petición a `127.0.0.1:8080` con las cabeceras `Authorization`, `Origin` y las de consulta CORS (sin `Origin` el APK muestra "Sin conexión" al iniciar sesión). Requisitos: PHP con la extensión **cURL** activada y archivos con permiso **644** (`python empaquetar.py` ya arma el `frontend.zip` así; con 666 CloudLinux responde `500 Internal Server Error`).

Guía para poner en producción el Sistema de Control de Asistencia (Spring Boot + Angular + MySQL).

## 1. Requisitos del servidor

- Java 17 (`sudo apt install openjdk-17-jre-headless`)
- MySQL 8 (`sudo apt install mysql-server`)
- Nginx (`sudo apt install nginx`)
- Certificado HTTPS (Certbot). **Es obligatorio**: el navegador solo da acceso a la cámara (escáner QR) y al GPS en páginas HTTPS.

## 2. Base de datos

```sql
CREATE DATABASE asistencia_db CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci;
CREATE USER 'asistencia'@'localhost' IDENTIFIED BY '<contraseña-segura>';
GRANT ALL PRIVILEGES ON asistencia_db.* TO 'asistencia'@'localhost';
FLUSH PRIVILEGES;
```

Hibernate crea las tablas automáticamente en el primer arranque (`ddl-auto=update`).

## 3. Compilar

En la PC de desarrollo:

```bash
cd backend
./mvnw clean package -DskipTests
```

Genera `backend/target/backend-0.0.1-SNAPSHOT.jar`.

```bash
cd frontend
npx ng build
```

Genera `frontend/dist/frontend/browser/`. El build de producción usa `environment.prod.ts`, donde la API es `/api` (mismo dominio).

Subir al VPS el `.jar` a `/opt/asistencia/backend.jar` y el contenido de `browser/` a `/var/www/asistencia/`. Desde la PC (Git Bash), con `usuario@IP-DEL-VPS` reemplazado:

```bash
scp backend/target/backend-0.0.1-SNAPSHOT.jar usuario@IP-DEL-VPS:/tmp/backend.jar
scp -r frontend/dist/frontend/browser usuario@IP-DEL-VPS:/tmp/asistencia-web
```

En el VPS:

```bash
sudo mkdir -p /opt/asistencia /var/www/asistencia
sudo mv /tmp/backend.jar /opt/asistencia/backend.jar
sudo cp -r /tmp/asistencia-web/* /var/www/asistencia/
sudo chown -R www-data:www-data /opt/asistencia /var/www/asistencia
```

Firewall: abrir solo SSH, HTTP y HTTPS (el 8080 y el 3306 quedan cerrados).

```bash
sudo ufw allow OpenSSH
sudo ufw allow 'Nginx Full'
sudo ufw enable
```

## 4. Variables de entorno (perfil `prod`)

Crear `/opt/asistencia/asistencia.env` (permisos `600`):

```
SPRING_PROFILES_ACTIVE=prod
DB_URL=jdbc:mysql://localhost:3306/asistencia_db?useSSL=false&allowPublicKeyRetrieval=true&serverTimezone=America/Lima
DB_USERNAME=asistencia
DB_PASSWORD=<contraseña-segura>
JWT_SECRET=<64 caracteres hex aleatorios>
ADMIN_PASSWORD=<contraseña inicial del usuario admin>
ARCHIVOS_DIR=/opt/asistencia/archivos
# Opcional: orígenes extra que pueden llamar a la API (separados por coma).
# Por defecto solo el APK (https://localhost); la web usa el mismo dominio y no lo necesita.
# CORS_ORIGINS=https://localhost,capacitor://localhost
```

Seguridad del login: tras **5 intentos fallidos seguidos** la cuenta queda bloqueada **15 minutos**
(`app.login.max-intentos` y `app.login.minutos-bloqueo`). El administrador la desbloquea editando y
guardando al usuario.

Carpeta donde se guardan los sustentos PDF de las asistencias manuales (máx. 5 MB cada uno). Debe
existir fuera del `.jar` para que no se pierda al actualizar, y entrar en las copias de seguridad:

```bash
sudo mkdir -p /opt/asistencia/archivos
sudo chown www-data:www-data /opt/asistencia/archivos
```

Generar secretos con `openssl rand -hex 32`.

En el perfil `prod`:

- los tokens QR de prueba (`VALID_QR_CODE`, `SEDE_*`) quedan **desactivados**;
- `show-sql` está apagado;
- si falta alguna variable, la aplicación no arranca;
- el backend solo escucha en `127.0.0.1:8080`: desde internet únicamente se llega por Nginx.

La zona horaria se fija a `America/Lima` en `BackendApplication`, aunque el VPS esté en UTC.

## 5. Servicio systemd

`/etc/systemd/system/asistencia.service`:

```ini
[Unit]
Description=Sistema de Control de Asistencia
After=network.target mysql.service

[Service]
User=www-data
EnvironmentFile=/opt/asistencia/asistencia.env
ExecStart=/usr/bin/java -jar /opt/asistencia/backend.jar
Restart=on-failure

[Install]
WantedBy=multi-user.target
```

```bash
sudo systemctl daemon-reload
sudo systemctl enable --now asistencia
journalctl -u asistencia -f
```

## 6. Nginx

`/etc/nginx/sites-available/asistencia`:

```nginx
server {
    server_name asistencia.siggppt.com;

    root /var/www/asistencia;
    index index.html;

    # Rutas de Angular (recarga de página en /dashboard/..., /marcacion)
    location / {
        try_files $uri $uri/ /index.html;
    }

    # App instalable: estos archivos no se guardan en caché, para que los celulares reciban las actualizaciones
    location ~ ^/(index\.html|ngsw\.json|ngsw-worker\.js|manifest\.webmanifest)$ {
        add_header Cache-Control "no-cache";
    }

    # Backend Spring Boot
    location /api/ {
        # Sustentos PDF de hasta 5 MB (Nginx limita a 1 MB por defecto)
        client_max_body_size 6m;
        proxy_pass http://127.0.0.1:8080;
        proxy_set_header Host $host;
        # Se reemplaza (no se agrega) para que nadie falsifique su IP en el registro de accesos
        proxy_set_header X-Forwarded-For $remote_addr;
        proxy_set_header X-Forwarded-Proto $scheme;
    }
}
```

```bash
sudo ln -s /etc/nginx/sites-available/asistencia /etc/nginx/sites-enabled/
sudo nginx -t && sudo systemctl reload nginx
sudo certbot --nginx -d asistencia.siggppt.com
```

## 7. Después del primer arranque

1. Ingresar con `admin` / `ADMIN_PASSWORD` y cambiar la contraseña.
2. Registrar sedes con sus coordenadas GPS y radio, y luego las áreas.
3. Registrar el personal y asignarles un área: sin área no pueden marcar.
4. Imprimir el QR de respaldo de cada sede (ver sección 8).

## 8. App instalable y marcación sin internet

El sistema es una app instalable (PWA): se abre desde un ícono en el celular y funciona sin señal.

### Marcación con internet (lo normal)

El trabajador abre la app, elige **Entrada** o **Salida** y toca **Marcar asistencia**. No escanea nada: el servidor valida que su ubicación GPS esté dentro del radio de su sede.

### QR impreso de la sede (respaldo sin internet)

1. Como administrador o supervisor, abrir **QR de la Sede (sin internet)**, elegir la sede y tocar **Ver QR**.
2. **Imprimir** (o **Descargar imagen**) y pegarlo en la sede.
3. **Actualizar QR** genera uno nuevo: los impresos anteriores y sus fotos dejan de servir. Las marcaciones escaneadas antes de actualizarlo siguen siendo válidas.

### Celular del trabajador sin internet

1. **Con señal**, instalar la app (APK o Chrome → **Instalar app**), iniciar sesión y dar permiso de cámara y de ubicación.
2. Sin señal (o si el servidor no responde), la app muestra **Escanear QR de la sede**. Solo se lee con la cámara: no se puede subir una imagen ni escribir el código.
3. La marcación queda guardada en el celular y se envía sola al recuperar la señal (también con **Enviar ahora**). Se acepta hasta 3 días después (`marcacion.sin-conexion.max-dias`).

La hora registrada es la del escaneo, corregida con la diferencia entre el reloj del celular y el del servidor (adelantar o atrasar el celular no la cambia). Restricciones contra fotos del QR:

- el GPS funciona sin internet: si el celular mandó su ubicación y está fuera de la sede, la marcación se rechaza (`FUERA_DE_RANGO`);
- si llegó sin ubicación GPS, se registra con la incidencia `SIN_CONEXION_SIN_GPS`;
- si a esa hora otros compañeros de la misma sede marcaron con internet, queda la incidencia `SIN_CONEXION_CON_RED` (en la sede sí había señal);
- si llega después de la falta automática, la falta se reemplaza y queda la incidencia `SINCRONIZACION_TARDIA`;
- en **Asistencias** las horas marcadas sin internet llevan la etiqueta "sin conexión".

En el APK la sesión dura 30 días (`jwt.expiracion-recordar-dias`); en el navegador, 24 h. Si vence sin señal, puede seguir marcando: lo guardado se envía cuando vuelva a iniciar sesión con señal.

### Reglas contra el fraude

- **Un celular, un trabajador:** si con un celular marcó otra persona en las últimas 12 horas (`marcacion.horas-por-dispositivo`), se rechaza y queda la incidencia `DISPOSITIVO_COMPARTIDO`. Si dos trabajadores de verdad comparten un celular, el supervisor registra la marcación del segundo en **Control Manual**.
- **Días justificados:** quien tiene vacaciones, descanso médico o licencia ese día no puede marcar (`MARCACION_EN_DIA_JUSTIFICADO`). Si vino a trabajar, el supervisor anula la justificación.
- **Tolerancia de tardanza:** cada sede define sus minutos de tolerancia (en **Sedes**, o el supervisor en **QR de la Sede**). Hasta ese margen la entrada es puntual; pasado, se cuentan todos los minutos desde el inicio del turno. Los reportes usan la tolerancia vigente de la sede.
- **Contraseñas:** cambiar o restablecer la contraseña cierra todas las sesiones abiertas de esa persona (otros celulares o PCs).
- **Intentos fallidos:** 5 contraseñas malas seguidas bloquean 15 minutos **ese equipo** para esa cuenta; el dueño sigue entrando desde su celular. Editar y guardar al usuario quita el bloqueo.

## 9. APK Android

Además de instalarse desde Chrome, la app se distribuye como APK. GitHub Actions lo genera solo (`.github/workflows/android-apk.yml`) cada vez que cambia el frontend.

1. **Dirección del servidor (una sola vez):** en GitHub, **Settings → Secrets and variables → Actions → Variables → New repository variable**, con nombre `API_URL` y valor `https://asistencia.siggppt.com/api` (el dominio real del VPS, con HTTPS). Sin esta variable el APK se genera con la dirección de ejemplo y no puede iniciar sesión.
2. **Generar:** se genera solo con cada push al frontend. Para generarlo a mano: **Actions → APK Android → Run workflow**.
3. **Descargar:** **Actions →** la última ejecución **→ Artifacts → asistencia-apk** (un `.zip` con `asistencia-v1.0.N.apk`). Se guarda 90 días.
4. **Instalar:** pasar el `.apk` al celular (WhatsApp, cable o Drive), abrirlo y permitir **Instalar apps desconocidas**. Al abrir la app, aceptar los permisos de cámara y ubicación.

### Firma privada (release) del APK

Sin configuración, GitHub genera el APK de **pruebas** (firma pública `asistencia-debug.keystore`, que está en el repositorio). Para el APK que se reparte al personal hay que usar una firma privada, una sola vez:

1. Crear la clave en tu PC (viene con Java). Guarda el archivo y las contraseñas en un lugar seguro: **si se pierden, no se podrá actualizar la app**, habrá que desinstalarla en cada celular.
   ```powershell
   keytool -genkeypair -v -keystore asistencia-release.keystore -alias asistencia -keyalg RSA -keysize 2048 -validity 10000
   ```
2. Convertirla a texto para GitHub:
   ```powershell
   [Convert]::ToBase64String([IO.File]::ReadAllBytes("asistencia-release.keystore")) | Set-Clipboard
   ```
3. En GitHub, **Settings → Secrets and variables → Actions → Secrets → New repository secret**, crear:
   `ANDROID_KEYSTORE_BASE64` (lo copiado en el paso 2), `ANDROID_KEYSTORE_PASSWORD`, `ANDROID_KEY_ALIAS` (`asistencia`) y `ANDROID_KEY_PASSWORD`.
4. **Actions → APK Android → Run workflow.** El registro dirá "Firma: release".

**Importante:** el primer APK con firma privada no se instala encima del de pruebas (Android rechaza otra firma). Antes de desinstalar el anterior, cada trabajador debe enviar sus marcaciones guardadas (abrir la app con señal hasta que no quede ninguna "por enviar"). Desde entonces, cada APK nuevo se instala encima sin perder nada. Nunca subas el archivo `.keystore` al repositorio.

Para generarlo en una PC (necesita Java 21 y Android SDK):

```bash
cd frontend
npx ng build -c production,android
npx cap sync android
cd android && ./gradlew assembleDebug
```

## 10. Respaldos de la base de datos

El sistema guarda solo un respaldo completo de la base de datos cada día a las 2:00 a. m. (`respaldo.cron`) en `<ARCHIVOS_DIR>/respaldos`, y conserva los últimos 30 (`respaldo.conservar`). El respaldo solo lee la base de datos: nunca la modifica.

- El administrador los ve en **Seguridad → Respaldos**: puede generar uno al momento y descargarlo.
- **Descarga uno cada semana y guárdalo fuera del servidor** (Drive, USB). Si el servidor se pierde, sus archivos se pierden con él.
- Para restaurar: en phpMyAdmin, una base de datos vacía → **Importar** → el archivo `.sql.gz`. Luego reiniciar la aplicación Java.
- Además, si el cPanel ofrece copias de seguridad automáticas (*Backup*), conviene activarlas.

La estructura de las tablas la mantiene Hibernate (`ddl-auto=update`): al actualizar el sistema agrega las columnas nuevas y **nunca borra tablas, columnas ni datos**. Lo que el sistema deja de usar queda en la base de datos sin molestar.

### Limpieza de restos de la versión 1 (opcional)

Las bases creadas antes de la versión 2 conservan la tabla `categorias`, las columnas `usuarios.categoria_id` y `usuarios.intentos_fallidos`, y los privilegios `LEER_CATEGORIAS` y `EDITAR_CATEGORIAS`. El sistema funciona igual con ellos; quitarlos solo ordena la base. Por seguridad, **esto lo hace una persona, nunca un proceso automático**:

1. Generar y **descargar** un respaldo (**Seguridad → Respaldos → Generar respaldo ahora → Descargar**).
2. En phpMyAdmin, entrar a la base del sistema → pestaña **SQL** → pegar el contenido de `docs/limpieza_v2.sql` → **Continuar**.
3. Las dos consultas del final deben devolver `0`. No hace falta reiniciar la aplicación: Hibernate no vuelve a crear lo que se quitó.

El script se puede ejecutar más de una vez (si algo ya no existe, ese paso no hace nada) y busca la clave foránea por su nombre real en cada base. Se probó en una copia de la base: los datos quedaron intactos y el sistema arrancó y respondió normalmente.

