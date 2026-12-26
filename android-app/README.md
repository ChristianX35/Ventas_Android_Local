# Ventas GYG (Android)

Aplicación Android nativa en Kotlin y Jetpack Compose para inventario, ventas, gastos e historial diario.

## Leer una factura

1. Abre **⋮ → Gastos y compras → Leer factura** y permite el acceso a la cámara. Incluye el encabezado, el folio y el total. Toca la imagen para enfocar.
2. Pulsa **Leer factura** y revisa el monto en pesos chilenos. **Ver texto** muestra la lectura completa y **Repetir foto** permite cambiar la captura. Si falta el total o se leen dos importes finales distintos, el campo queda vacío para completarlo a mano.
3. Revisa el proveedor y el folio. Solo se selecciona automáticamente un proveedor cuando el nombre coincide de forma inequívoca. Para comprobar duplicados se necesitan el proveedor del catálogo y el folio.
4. Marca **Pagado con efectivo de caja** solo si corresponde. Para recibir mercadería, activa **Sumar mercadería al inventario** e indica los productos y cantidades por unidad o pack. Las líneas de la factura no se agregan automáticamente.
5. Confirma con **Guardar gasto**. La fecha corresponde al día del registro en Chile. Si el gasto contiene mercadería, el gasto y el cambio de stock se guardan en una transacción.

El reconocimiento se realiza en el dispositivo. La foto y el texto completo de la lectura no se guardan en Firestore. Los datos del formulario se conservan en memoria al girar el equipo. Puedes usar **Añadir gasto** sin cámara.

## Compilar la APK

Para comprobar el código sin configuración de producción, consulta las [pruebas locales](../tests/README.md). Para compilar una instalación conectada, coloca la configuración del proyecto elegido en `app/google-services.json`. En PowerShell, desde esta carpeta (`android-app`), ejecuta

```powershell
.\gradlew.bat assembleDebug
```

APK de depuración: `app\build\outputs\apk\debug\app-debug.apk`.

Para instalar con un teléfono conectado por USB y depuración USB activada:

```powershell
adb install -r .\app\build\outputs\apk\debug\app-debug.apk
```

## Preparación de Firebase antes de usar datos reales

1. En Firebase Console, en `ventas-gyg`, habilita **Authentication > Sign-in method > Email/Password**.
2. Crea manualmente la cuenta propietaria desde **Authentication > Users > Add user**. La app no ofrece registro público.
3. Revisa `..\firestore.rules` y la [actualización coordinada](../tests/README.md#actualización-coordinada) antes de aplicar cambios en una tienda en uso.
4. En Firestore, crea `authorizedUsers/{UID_DE_LA_CUENTA}` con el campo booleano `enabled` en `true`. Usa el UID que aparece en Authentication. Las reglas permiten leer solo el propio documento y bloquean su creación desde la app.
5. Instala e inicia sesión con ese correo y contraseña.

La edición del archivo local no publica las reglas. Prueba el conjunto de aplicación y reglas en un entorno aislado antes de usar datos reales.

## Funciones

- Inicio de sesión Firebase Authentication.
- Inventario: alta, edición, búsqueda, código de barras, precio CLP, stock y stock mínimo. Escanear un producto existente abre la reposición y suma las unidades recibidas al stock actual.
- Lector de códigos integrado con CameraX y ML Kit; incluye el modelo de lectura en la APK. Filtra formatos de productos, espera una lectura estable en el centro y pide confirmar el código antes de usarlo.
- Ventas: carrito y confirmación atómica con Firestore; se revisa el stock actual y se descuenta junto con la creación de la venta.
- Historial: total y cantidad de ventas por día, selección de fecha y detalle de artículos. Las ventas se pueden corregir por línea o anular; las diferencias se reflejan en el inventario y en el total diario.
- Zona horaria de negocio `America/Santiago`. No imprime tickets.
- Los productos se retiran del inventario marcándolos inactivos para conservar las líneas históricas.

## Datos almacenados

`products/{id}` almacena nombre, barcode, precio en pesos enteros, stock, stock mínimo, indicador activo y fecha de actualización. `sales/{id}` conserva fecha comercial, total, detalle de líneas (incluye precio y nombre del momento de venta), fecha de creación y UID.
