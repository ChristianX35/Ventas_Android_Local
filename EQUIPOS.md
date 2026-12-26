# Ventas GYG en Windows y Mac

## Primer inicio en Mac

Instala Git, Python 3 y Android Studio. Inicia sesión en GitHub con una cuenta con acceso al repositorio. En Terminal ejecuta lo siguiente una sola vez.

```sh
git clone https://github.com/ChristianX35/Ventas_Android_Local.git
cd Ventas_Android_Local
```

En Android Studio abre la carpeta `android-app` y usa el JDK incluido. Instala Android SDK 36 desde SDK Manager. Para probar en un Mac con chip Apple usa un dispositivo virtual ARM64.

Para conectar el mismo negocio, descarga la configuración Android de `com.gyg.ventas` en [Firebase, ajustes de ventas-gyg](https://console.firebase.google.com/project/ventas-gyg/settings/general) y coloca `google-services.json` en `android-app/app/`. También puedes obtenerla con Firebase CLI desde la raíz del repositorio.

```sh
firebase login
firebase apps:sdkconfig ANDROID 1:339861889941:android:e81ec6bd6cc553a6058c9c --project ventas-gyg --out android-app/app/google-services.json
```

Pulsa Run en Android Studio. Las operaciones de esta configuración afectan los datos reales. Para trabajar con datos ficticios usa un proyecto de pruebas.

## Al empezar y al terminar cada sesión

Abre una terminal en la raíz del repositorio y ejecuta `python3 sincronizar.py` en macOS o `python sincronizar.py` en Windows. Al empezar sin cambios locales descarga las novedades. Al terminar guarda tus archivos en el editor, ejecuta de nuevo el comando, revisa la lista y confirma con s. Escribe una descripción. Espera el mensaje de sincronización antes de cambiar de equipo.

Git conserva las versiones del código. Los registros del negocio siguen en Firestore. Guardar en el editor por sí solo no publica cambios. Las claves, los instaladores y los informes locales quedan fuera de la sincronización. La firma de producción se mantiene en el equipo Windows.

Si Git detecta un conflicto detiene la sincronización. Usa `git status` para ver los archivos, resuélvelos y ejecuta `git add <archivo>` y `git rebase --continue`. Después vuelve a sincronizar. Para cancelar una reorganización en curso usa `git rebase --abort`. No fuerces el envío.
