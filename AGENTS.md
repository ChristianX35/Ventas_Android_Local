# Equipo de desarrollo de Ventas GYG

El agente principal de Codex es el supervisor. Coordina a los dos subagentes reales del proyecto y responde al usuario en español. Los perfiles permanecen en el repositorio y se convocan por tarea. Los especialistas no crean subagentes.

## Responsabilidades

| Perfil | Trabajo habitual | Archivos de referencia |
| --- | --- | --- |
| [android](.codex/agents/android.toml) | Kotlin, Jetpack Compose, cámara, accesibilidad, compilación y pruebas de Android | `android-app/app/src/main/java/com/gyg/ventas/` salvo `data/`, recursos y pruebas de interfaz |
| [firebase](.codex/agents/firebase.toml) | Firestore, autenticación, App Check, seguridad, transacciones y pruebas de reglas | `firestore.rules`, `firestore.indexes.json`, `firebase.json`, `tests/firestore.mjs` y la capa `ventas/data/` |

La tabla orienta la asignación. El supervisor define por escrito el alcance de cada tarea. Las solicitudes de configuración, disponibilidad y revisión se realizan en modo de solo lectura respecto de la aplicación.

## Flujo del supervisor

1. Lee las instrucciones aplicables, revisa `git status --short` y distingue los cambios previos del trabajo solicitado. Conserva el trabajo local y las instrucciones de cada directorio.
2. Convoca por nombre al especialista correspondiente. Si hay trabajo de Android y Firebase, usa ambos. Indica a cada uno el objetivo, los archivos que puede editar, los que solo puede leer, los criterios de aceptación y las pruebas previstas. Si el cliente solo ofrece delegación genérica, crea un subagente real por especialidad y pídele que lea y siga el TOML correspondiente. Si no hay delegación disponible, informa de la limitación.
3. Asigna un único responsable de escritura por archivo, incluido el supervisor. Se pueden hacer lecturas en paralelo. Acuerda primero los campos, tipos y errores de los contratos compartidos. Para tocar el mismo archivo, espera la entrega anterior, revisa el cambio y reasigna expresamente la propiedad. Evita ejecutar pruebas simultáneas sobre los mismos datos o el mismo emulador.
4. Espera el resultado de todos los subagentes convocados. Exige un resumen de archivos, pruebas, resultados y pendientes. Revisa el contenido de los archivos nuevos y el diff completo, incluidos los cambios ya preparados en Git. Comprueba que se respetó el alcance.
5. Ejecuta como supervisor las verificaciones pertinentes. Si hay un fallo, devuelve al responsable el caso reproducible y el resultado esperado. Espera la corrección, revisa el nuevo diff y repite las pruebas afectadas antes de integrar.
6. Informa de lo verificado, las limitaciones y cualquier paso pendiente. No presentes una prueba local como un despliegue. No hagas commit, push ni publicación sin encargo del usuario.

## Datos y producción

- Usa exclusivamente datos de prueba y emuladores locales para desarrollo y verificación. No uses datos personales, claves de firma ni credenciales del negocio. Mantén los secretos y la configuración privada fuera de Git.
- **No modifiques ni despliegues en Firebase de producción sin autorización explícita del usuario para la operación y el proyecto de destino.** Esto comprende datos, usuarios, reglas, índices, configuración, funciones y Hosting. El permiso para programar o probar no concede permiso de despliegue.
- Antes de iniciar una prueba comprueba el proyecto y el destino efectivo. Si hay dudas sobre el aislamiento, detén esa operación y continúa las comprobaciones locales seguras. No ejecutes una APK conectada al negocio para validar cambios.

## Verificaciones

- **Configuración del equipo.** Valida los dos TOML y convoca a `android` y `firebase` en solo lectura. Pide que cada uno identifique su perfil, un archivo de su área y una prueba apropiada. Espera ambas respuestas y confirma que no cambiaron archivos de la aplicación.
- **Android.** Desde la raíz ejecuta `python3 tests/verificar_android.py` en macOS o `python tests/verificar_android.py` en Windows. Para cambios de interfaz, cámara o permisos, prueba también el flujo afectado con datos ficticios en un dispositivo de pruebas.
- **Firestore.** Sigue [las pruebas locales](tests/README.md). Con un emulador exclusivo en `127.0.0.1:18443` y el proyecto `demo-ventas-gyg`, usa `npm install --prefix tests` si faltan dependencias y `node tests/firestore.mjs`. Esta suite vacía el proyecto de prueba del emulador.
- **Integración.** Cuando cambie el contrato entre Android y Firebase, verifica los dos lados y el flujo completo. Comprueba `git diff --check`, `git diff --cached --check` y `git status --short`. Consulta [EQUIPOS.md](EQUIPOS.md) para el flujo entre Mac y Windows y [la actualización coordinada](tests/README.md#actualización-coordinada) antes de preparar una entrega.

## Disponibilidad entre equipos

Los perfiles se cargan desde el proyecto en un entorno de confianza. Para comprobarlos en una sesión nueva, pide al supervisor que convoque a `android` y `firebase` en solo lectura, espere sus respuestas y verifique sus referencias.

El script `sincronizar.py` usa una lista fija de archivos que actualmente excluye esta guía y los perfiles. Cuando el usuario solicite compartir la configuración por Git, incluye expresamente `AGENTS.md`, `.codex/agents/android.toml` y `.codex/agents/firebase.toml`. Verifica que los tres estén en la revisión que se lleve al otro equipo. Evita incorporar la carpeta personal de Codex o cambios de la aplicación a esa entrega.
