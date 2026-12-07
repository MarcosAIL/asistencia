"""Compila el sistema y deja en la carpeta subir/ los dos archivos que se suben al cPanel:

    subir/backend.jar    -> el "cerebro" (va a asistencia_app en el cPanel)
    subir/frontend.zip   -> la "cara" (se extrae en la carpeta del subdominio)

Uso (desde la carpeta del proyecto):   python empaquetar.py
"""
import os
import shutil
import subprocess
import sys
import zipfile

RAIZ = os.path.dirname(os.path.abspath(__file__))
SUBIR = os.path.join(RAIZ, "subir")
NAVEGADOR = os.path.join(RAIZ, "frontend", "dist", "frontend", "browser")


def ejecutar(titulo, comando, carpeta):
    print(f"\n=== {titulo} ===", flush=True)
    resultado = subprocess.run(comando, cwd=carpeta, shell=True)
    if resultado.returncode != 0:
        print(f"\nERROR: falló \"{titulo}\". Revisa los mensajes de arriba.")
        sys.exit(1)


def main():
    ejecutar("Compilando el backend (.jar)", r".\mvnw.cmd -q -B clean package -DskipTests", os.path.join(RAIZ, "backend"))
    ejecutar("Compilando el frontend (web)", "npx ng build", os.path.join(RAIZ, "frontend"))

    os.makedirs(SUBIR, exist_ok=True)
    jar = os.path.join(SUBIR, "backend.jar")
    shutil.copyfile(os.path.join(RAIZ, "backend", "target", "backend-0.0.1-SNAPSHOT.jar"), jar)

    destino = os.path.join(SUBIR, "frontend.zip")
    if os.path.exists(destino):
        os.remove(destino)
    # Se arma con "/" en las rutas (Linux/cPanel) e incluyendo el archivo oculto .htaccess
    with zipfile.ZipFile(destino, "w", zipfile.ZIP_DEFLATED) as z:
        for carpeta, _, archivos in os.walk(NAVEGADOR):
            for nombre in archivos:
                completo = os.path.join(carpeta, nombre)
                info = zipfile.ZipInfo(os.path.relpath(completo, NAVEGADOR).replace(os.sep, "/"))
                # Permiso 644: en Windows saldría 666 y Apache (CloudLinux) responde "500 Internal Server Error"
                info.external_attr = 0o100644 << 16
                info.compress_type = zipfile.ZIP_DEFLATED
                with open(completo, "rb") as f:
                    z.writestr(info, f.read())
    with zipfile.ZipFile(destino) as z:
        if ".htaccess" not in z.namelist():
            print("ERROR: el .htaccess no quedó dentro del zip.")
            sys.exit(1)

    print("\nLISTO. Archivos para subir al cPanel:")
    for nombre in ("backend.jar", "frontend.zip"):
        ruta = os.path.join(SUBIR, nombre)
        print(f"  {ruta}  ({os.path.getsize(ruta) / 1024 / 1024:.1f} MB)")


if __name__ == "__main__":
    main()
