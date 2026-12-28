"""Compila, ejecuta las pruebas y pasa Android Lint sin la configuración de la tienda."""
import json
import os
from pathlib import Path
import shutil
import subprocess
import tempfile
import xml.etree.ElementTree as ET


ROOT = Path(__file__).resolve().parents[1]
SOURCE = ROOT / "android-app"
REPORTS = ROOT / "Informes" / "Android"
DEMO = {
    "project_info": {"project_number": "123456789012", "project_id": "demo-ventas-gyg"},
    "client": [{
        "client_info": {
            "mobilesdk_app_id": "1:123456789012:android:abcabc1234567890123456",
            "android_client_info": {"package_name": "com.gyg.ventas"},
        },
        "api_key": [{"current_key": "demo-ventas-gyg-sin-acceso"}],
    }],
    "configuration_version": "1",
}


def verify(project):
    shutil.copytree(SOURCE, project, ignore=shutil.ignore_patterns(
        ".gradle", ".kotlin", ".idea", "build", "google-services.json", "*.p12", "*.jks",
        "*.keystore", "local.properties", "key.properties", "keystore.properties", "*.hprof",
        "*.apk", "*.aab", "*.zip",
    ))
    local = SOURCE / "local.properties"
    if local.is_file():
        # No copiar claves u otras propiedades privadas.
        sdk = [line for line in local.read_bytes().splitlines() if line.startswith(b"sdk.dir=")]
        if sdk:
            (project / "local.properties").write_bytes(sdk[0] + b"\n")
    (project / "app/google-services.json").write_text(json.dumps(DEMO), encoding="utf-8")
    gradle = "gradlew.bat" if os.name == "nt" else "gradlew"
    env = os.environ.copy()
    env.pop("GYG_SIGN", None)
    result = subprocess.run(
        [str(project / gradle), "--max-workers=2", "--console=plain", "--continue",
         ":app:assembleDebug", ":app:testDebugUnitTest", ":app:lintDebug"],
        cwd=project, env=env, check=False,
    )
    build = project / "app/build"
    if (build / "reports").is_dir():
        shutil.copytree(build / "reports", REPORTS, dirs_exist_ok=True)
        print(f"Informes locales en {REPORTS}")
    suites = [ET.parse(path).getroot() for path in (build / "test-results/testDebugUnitTest").glob("TEST-*.xml")]
    print("Pruebas ejecutadas", sum(int(suite.get("tests", 0)) - int(suite.get("skipped", 0)) for suite in suites))
    lint = build / "reports/lint-results-debug.txt"
    if lint.exists():
        print(lint.read_text(encoding="utf-8").strip().splitlines()[-1])
    return result.returncode or (0 if suites else 1)


if __name__ == "__main__":
    # Some bundled OCR assets exceed Windows' legacy path limit during cleanup.
    # Use an extended path only for Python's temporary directory management.
    base = os.path.abspath(tempfile.gettempdir())
    if os.name == "nt" and not base.startswith("\\\\"):
        base = "\\\\?\\" + base
    with tempfile.TemporaryDirectory(prefix="ventas-android-", dir=base) as directory:
        normal = directory[4:] if directory.startswith("\\\\?\\") else directory
        raise SystemExit(verify(Path(normal) / "android-app"))
