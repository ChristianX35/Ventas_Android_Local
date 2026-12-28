# Ventas GYG (Android)

Aplicación Android nativa en Kotlin y Jetpack Compose para inventario, ventas, gastos e historial diario.

## Versión 1.20.2 · código 25

Para actualizar, abre la APK con la misma firma que tu instalación anterior y elige **Actualizar**. Esta revisión conserva el esquema y las reglas de la versión 1.20.0.

En **Venta**, el lector muestra precio, cantidad y formato. **Añadir y seguir escaneando** evita repetir automáticamente la última etiqueta. Usa **Repetir el último producto** o **Deshacer** si lo necesitas. Toca una cantidad en el carrito para editarla. Elige la forma de pago y confirma en **Registrar venta**. Si cambia el producto mientras cobras, revisa el cambio antes de continuar.

En **Inventario**, el código del pack suma sus unidades al stock compartido. Con 14 unidades y dos packs de seis, el total será 26. Si cambia el formato, vuelve a escanearlo.

## Escanear un producto

1. En **Inventario**, **Venta** o **Gastos y compras**, encuadra el código entre las marcas amarillas. Deja un margen a ambos lados. Toca la etiqueta para enfocar. En cámaras compatibles puedes usar **Acercar 2×** y **Encender luz**.
2. Si se lee con dificultad, inclina el envase para evitar reflejos. El lector intenta recuperar barras de color, claras sobre un fondo oscuro o deslavadas. Si hay dos códigos en el centro, aísla uno. También puedes elegir **Escribir código a mano**.
3. Revisa el número, el producto y la presentación. Elige la acción de la pantalla o **Volver a escanear**. El visor trabaja en memoria y no envía imágenes a la tienda.

### Probar sin acceder al negocio

**GYG Prueba** es una aplicación independiente (`com.gyg.lector`). No requiere cuenta, no tiene permiso de Internet y puede instalarse junto a Ventas GYG. En **Practicar una venta** puedes ensayar con productos ficticios. Prueba un pack de seis con el código `12345670` y dos unidades con `5901234123457`. El total es $8.400. Si recibes $10.000, el vuelto es $1.600. Al salir de la práctica se reinicia el inventario de ejemplo. **Probar etiquetas de ejemplo** comprueba el motor con imágenes sintéticas. Para comprobar la óptica del teléfono usa **Escanear un envase**.

Se compila desde `android-app` sin la configuración de la tienda.

```powershell
.\gradlew.bat -PsoloLector=true :lector:assembleDebug :lector:lintDebug
```

En macOS sustituye `.\gradlew.bat` por `./gradlew`. La APK queda en `lector/build/outputs/apk/debug/lector-debug.apk`.

## Leer una factura

1. Abre **⋮ → Gastos y compras → Leer factura** y permite el acceso a la cámara. Incluye el encabezado, el folio y el total. Toca la imagen para enfocar.
2. Pulsa **Leer factura** y revisa el monto en pesos chilenos. **Ver texto** muestra la lectura completa y **Repetir foto** permite cambiar la captura. Si falta el total o se leen dos importes finales distintos, el campo queda vacío para completarlo a mano.
3. Revisa el proveedor y el folio. En las facturas de Comercial CCU incluye el recuadro de **Factura electrónica** y la columna **Total factura**. El número puede venir debajo del título, sin prefijo. Si el campo está vacío, escríbelo antes de guardar. Se conservan los ceros iniciales.
4. Si el proveedor ya existe, elígelo en el catálogo. La app reconoce CCU y Comercial CCU S.A. como el mismo proveedor si solo hay una coincidencia. Para un proveedor nuevo, revisa el nombre y confirma **Crear y guardar**. Cambiar el proveedor o la categoría conserva el folio.
5. Marca **Pagado con efectivo de caja** solo si corresponde. Para recibir mercadería, activa **Sumar mercadería al inventario** en la categoría Compras e indica los productos y cantidades por unidad o pack. Las líneas de la factura no se agregan automáticamente.
6. Pulsa **Guardar factura** y comprueba que el folio aparezca en **Movimientos**. El registro usa la fecha del día en Chile. Si ya existe una factura con el mismo proveedor y folio, el sistema evita que se repita el gasto o la recepción. La creación de un proveedor desde la factura, el gasto y la recepción se guardan juntos.

Para un gasto sin factura, usa **Añadir gasto** y deja el folio vacío. Si una factura anterior ya figura como gasto sin número, revisa ese movimiento antes de ingresarla de nuevo. La actualización no puede recuperar un folio que la versión anterior descartó.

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
