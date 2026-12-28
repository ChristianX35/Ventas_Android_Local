"""Sincroniza el código de Ventas GYG desde la raíz del repositorio."""
from pathlib import Path
import subprocess
import sys

root = Path(__file__).resolve().parent

def git(*args, output=False):
    result = subprocess.run(["git", *args], cwd=root, stdout=subprocess.PIPE if output else None)
    if result.returncode:
        sys.exit("Sincronización detenida. Conserva tus cambios y revisa el mensaje de Git.")
    return result.stdout.decode().strip() if output else None

if git("branch", "--show-current", output=True) != "main":
    sys.exit("Este comando solo sincroniza la rama main.")
git("fetch", "origin", "main")
git("status", "--short")
if git("status", "--porcelain", output=True):
    if git("diff", "--cached", "--name-only", output=True):
        sys.exit("Ya hay cambios preparados. Revisa y confirma esos archivos desde Git antes de continuar.")
    if input("¿Guardar los cambios de código y enviarlos a GitHub? [s/N] ").lower() != "s":
        sys.exit("No se enviaron cambios.")
    message = input("Describe el cambio: ").strip()
    if not message:
        sys.exit("Escribe una descripción al volver a ejecutar el comando.")
    git("add", "--", "android-app", "firestore.rules", "firestore.indexes.json", "firebase.json",
        ".gitignore", ".gitattributes", "README.md", "EQUIPOS.md", "sincronizar.py",
        "tests/verificar_android.py")
    if git("diff", "--cached", "--name-only", output=True):
        git("commit", "-m", message)
if git("status", "--porcelain", output=True):
    sys.exit("Hay archivos fuera del alcance de la sincronización. Revisa git status.")
git("rebase", "origin/main")
git("push", "origin", "main")
print("Código sincronizado con GitHub.")
