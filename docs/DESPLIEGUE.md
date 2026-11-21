# Despliegue en el VPS

> Dominio de producción: **asistencia.siggppt.com**. Si el servidor usa **cPanel/WHM** (Apache) en vez de Nginx, el `.htaccess` ya viene incluido en `frontend/public/` y reemplaza la sección 6.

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
QR_SECRET=<cadena aleatoria larga>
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

    # Rutas de Angular (recarga de página en /dashboard/..., /marcacion, /kiosco)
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
4. Activar el kiosco de cada sede (ver sección 8).

## 8. App instalable y marcación sin internet

El sistema es una app instalable (PWA): se abre desde un ícono en el celular y funciona sin señal.

### Kiosco de la sede (tablet o PC)

1. **Con internet**, ingresar como administrador o supervisor, abrir **Kiosco QR de Marcación** y elegir la sede. El equipo guarda la clave de esa sede.
2. En ese mismo equipo abrir `https://asistencia.siggppt.com/kiosco` e instalar la app (menú de Chrome → **Instalar app**). Esa pantalla no necesita sesión.
3. Desde entonces el QR se genera en el propio equipo, con o sin internet. Cuando hay internet, el kiosco corrige su reloj con la hora del servidor; si está desfasado más de 1 minuto, muestra un aviso.

La clave del kiosco solo sirve para su sede. Si un equipo se pierde, cambiar `QR_SECRET` invalida todas las claves: hay que volver a activar los kioscos.

### Celular del operario

1. **Con señal**, abrir `https://asistencia.siggppt.com` en Chrome, iniciar sesión y aceptar **Instalar app** (o menú → **Agregar a la pantalla principal**). Dar permiso de cámara y de ubicación.
2. Sin señal, el operario abre la app, escanea el QR del kiosco y presiona **Guardar Marcación en el Celular**. El GPS funciona sin datos, aunque tarda más en ubicarse.
3. Al recuperar la señal, la app envía sola las marcaciones guardadas (también con el botón **Enviar ahora**). Se aceptan hasta 7 días después (`marcacion.sin-conexion.max-dias`).

La hora registrada es la del QR, firmada por el kiosco: el operario no puede cambiarla adelantando o atrasando su celular. Además:

- si el QR se escaneó mucho después de generarse (por ejemplo, una foto), queda la incidencia `SIN_CONEXION_DESFASE`;
- si la marcación llega después de que el sistema registró la falta automática, la falta se reemplaza y queda la incidencia `SINCRONIZACION_TARDIA`;
- en **Asistencias** las horas marcadas sin internet llevan la etiqueta "sin conexión".

La sesión del operario dura 24 h. Si vence sin señal, puede seguir marcando: lo guardado se envía cuando vuelva a iniciar sesión con señal.

## 9. APK Android

Además de instalarse desde Chrome, la app se distribuye como APK. GitHub Actions lo genera solo (`.github/workflows/android-apk.yml`) cada vez que cambia el frontend.

1. **Dirección del servidor (una sola vez):** en GitHub, **Settings → Secrets and variables → Actions → Variables → New repository variable**, con nombre `API_URL` y valor `https://asistencia.siggppt.com/api` (el dominio real del VPS, con HTTPS). Sin esta variable el APK se genera con la dirección de ejemplo y no puede iniciar sesión.
2. **Generar:** se genera solo con cada push al frontend. Para generarlo a mano: **Actions → APK Android → Run workflow**.
3. **Descargar:** **Actions →** la última ejecución **→ Artifacts → asistencia-apk** (un `.zip` con `asistencia-v1.0.N.apk`). Se guarda 90 días.
4. **Instalar:** pasar el `.apk` al celular (WhatsApp, cable o Drive), abrirlo y permitir **Instalar apps desconocidas**. Al abrir la app, aceptar los permisos de cámara y ubicación.

Cada APK nuevo se instala encima del anterior sin perder las marcaciones guardadas, porque todos usan la misma firma (`frontend/android/app/asistencia-debug.keystore`). Esa firma es de pruebas: para publicar en Play Store hay que crear una firma privada y guardarla en los *secrets* de GitHub.

Para generarlo en una PC (necesita Java 21 y Android SDK):

```bash
cd frontend
npx ng build -c production,android
npx cap sync android
cd android && ./gradlew assembleDebug
```
