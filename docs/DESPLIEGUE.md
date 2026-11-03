# Despliegue en el VPS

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
    server_name asistencia.midominio.com;

    root /var/www/asistencia;
    index index.html;

    # Rutas de Angular (recarga de página en /dashboard/..., /marcacion)
    location / {
        try_files $uri $uri/ /index.html;
    }

    # Backend Spring Boot
    location /api/ {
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
sudo certbot --nginx -d asistencia.midominio.com
```

## 7. Después del primer arranque

1. Ingresar con `admin` / `ADMIN_PASSWORD` y cambiar la contraseña.
2. Registrar sedes con sus coordenadas GPS y radio, y luego las áreas.
3. Registrar el personal y asignarles un área: sin área no pueden marcar.
4. Abrir **Kiosco QR de Marcación** en la tablet o PC de cada sede.
