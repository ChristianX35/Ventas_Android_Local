# Pruebas locales de Ventas GYG

## Aplicación Android

Con Java 21, Python 3.8 o superior y Android SDK 36 configurados, ejecuta desde la raíz

```sh
python3 tests/verificar_android.py
```

En Windows usa `python tests/verificar_android.py`. El script crea una copia temporal del código con configuración ficticia, compila la versión de depuración, ejecuta las pruebas unitarias y pasa Android Lint. Gradle necesita conexión para descargar las dependencias que falten. Los resultados quedan en `Informes/Android`. La copia temporal y su APK se eliminan al terminar.

Las pruebas cubren montos en CLP, separación del proveedor y el cliente, folios, inclinación de líneas, importes ambiguos, búsqueda de packs y conservación del borrador. Para comprobar toda la cámara usa un dispositivo de pruebas conectado a datos ficticios.

## Comprobación con cámara

1. Muestra en otra pantalla la factura de la [guía del SII, página 5](https://www.sii.cl/destacados/factura_electronica/guias_ayuda/emitir_factura_electronica.pdf#page=5). Crea el proveedor Panadería Pita en el catálogo de pruebas.
2. Abre **⋮ → Gastos y compras → Leer factura**. Encuadra la factura completa y comprueba que sugiera $14.280 y el folio 883. Gira el dispositivo y cancela una repetición de la foto. Deben conservarse los datos editados.
3. Guarda el gasto con pago desde caja y repite la captura. Comprueba que el mismo proveedor y folio no creen otro gasto.
4. Repite con las [muestras del SII, páginas 16 y 18](https://www.sii.cl/factura_electronica/factura_mercado/manual_muestras_impresas.pdf#page=16). Los importes de referencia son $5.461.060 y $47.721, con folios 1420 y 561 respectivamente. En la plantilla sin razón social debe quedar vacío el proveedor.
5. Prueba una hoja en blanco, una imagen sin importe final y dos totales distintos. En los tres casos el monto debe quedar vacío. Revisa el formulario antes de guardar.

## Reglas de Firestore

Desde la raíz, con Node 22, Java 21 y un emulador de Firestore exclusivo en 127.0.0.1 puerto 18443, ejecuta

```sh
npm install --prefix tests
node tests/firestore.mjs
```

La suite carga `firestore.rules` y vacía solo el proyecto `demo-ventas-gyg` del emulador. Se probó con `cloud-firestore-emulator-v1.19.8.jar` iniciado con los argumentos `--host 127.0.0.1 --port 18443`. Incluye una recepción con factura, un intento duplicado y la comprobación de que el stock solo aumenta una vez.

## Actualización coordinada

Antes de desplegar, compilar y probar la aplicación y las reglas juntas en un proyecto de prueba. Verificar Android 7, una venta simultánea con un cierre, una edición de pack, una devolución y el informe mensual. Revisar los códigos repetidos existentes, incluidos los productos retirados. Los productos anteriores mantienen la consulta de duplicados y adquieren la reserva al guardarlos desde el editor. No se migran ni se fusionan automáticamente.

Programar una pausa de ventas para cambiar las reglas e instalar la versión nueva en todos los equipos. La versión 1.19.0 anterior no escribe la marca de movimientos exigida por estas reglas. Con las reglas anteriores la nueva aplicación tampoco puede usar las reservas ni la marca diaria. Si falla la verificación, restaurar conjuntamente la aplicación y las reglas anteriores antes de reanudar la operación.
