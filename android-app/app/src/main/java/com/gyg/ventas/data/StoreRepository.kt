package com.gyg.ventas.data

import com.gyg.ventas.equivalentGtin
import com.gyg.ventas.stockAfterReceiving
import com.gyg.ventas.receiptWarning
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.Transaction
import com.google.firebase.firestore.Source
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.ListenerRegistration
import kotlinx.coroutines.tasks.await
import java.time.LocalDate
import java.time.ZoneId
import java.time.YearMonth
import java.time.format.DateTimeFormatter

class StoreRepository {
    private companion object {
        val db by lazy {
            FirebaseFirestore.getInstance().apply {
                firestoreSettings = com.google.firebase.firestore.FirebaseFirestoreSettings.Builder()
                    .setLocalCacheSettings(com.google.firebase.firestore.MemoryCacheSettings.newBuilder().build()).build()
            }
        }
    }

    fun observeTill(day: String, update: (Long?) -> Unit) =
        expenses.whereEqualTo("dayKey", day).addSnapshotListener(com.google.firebase.firestore.MetadataChanges.INCLUDE) { snap, err ->
            if (err != null || snap == null || snap.metadata.isFromCache || snap.metadata.hasPendingWrites()) update(null)
            else update(snap.documents.sumOf { if (it.getBoolean("fromTill") == true) it.getLong("amount") ?: 0L else 0L })
        }

    private fun cashDay(day: String) = db.collection("cashDays").document(day)

    private fun markMovement(tx: Transaction, day: String) {
        tx.set(cashDay(day), mapOf("changedAt" to FieldValue.serverTimestamp()))
    }

    suspend fun saveClose(day: String, report: String, displayed: List<Sale>, outflow: Long): Boolean {
        val ledger = cashDay(day)
        val ref = ledger.collection("closes").document()
        val uid = requireNotNull(auth.currentUser).uid
        // Read the marker before both server queries. A concurrent change invalidates the report.
        val version = ledger.get(Source.SERVER).await().getTimestamp("changedAt")
        val current = sales.whereEqualTo("dayKey", day).get(Source.SERVER).await()
            .documents.map { it.toSale(day) }
        val spent = expenses.whereEqualTo("dayKey", day).get(Source.SERVER).await()
            .documents.sumOf { if (it.getBoolean("fromTill") == true) it.getLong("amount") ?: 0L else 0L }
        if (spent != outflow || current.associateBy { it.id } != displayed.associateBy { it.id }) return false
        return db.runTransaction { tx ->
            if (tx.get(ledger).getTimestamp("changedAt") != version) return@runTransaction false
            tx.set(ref, mapOf("userId" to uid, "report" to report, "createdAt" to FieldValue.serverTimestamp(),
                "movementAt" to version))
            true
        }.await()
    }

    suspend fun latestClose(day: String): String {
        val ledger = cashDay(day)
        val close = ledger.collection("closes")
            .orderBy("createdAt", com.google.firebase.firestore.Query.Direction.DESCENDING).limit(1)
            .get(Source.SERVER).await().documents.firstOrNull() ?: return ""
        val changed = ledger.get(Source.SERVER).await().getTimestamp("changedAt")
        val notice = when {
            !close.contains("movementAt") -> "Cierre anterior sin verificación de movimientos."
            changed != close.getTimestamp("movementAt") -> "Hay movimientos posteriores. Vuelve a cuadrar la caja."
            else -> ""
        }
        return listOf(notice, close.getString("report").orEmpty()).filter { it.isNotBlank() }.joinToString("\n\n")
    }

    private val auth = FirebaseAuth.getInstance()
    private val zone = ZoneId.of("America/Santiago")
    private val products get() = db.collection("products")
    private val sales get() = db.collection("sales")
    private val expenses get() = db.collection("expenses")

    fun observeExpenses(month: YearMonth, onValue: (List<Expense>) -> Unit, onError: (String) -> Unit): ListenerRegistration {
        val first = dateKey(month.atDay(1)); val last = dateKey(month.atEndOfMonth())
        return expenses.whereGreaterThanOrEqualTo("dayKey", first).whereLessThanOrEqualTo("dayKey", last)
            .addSnapshotListener { snap, err ->
                if (err != null) { onError(err.localizedMessage ?: "Error leyendo gastos"); return@addSnapshotListener }
                onValue(snap?.documents.orEmpty().map { d -> Expense(d.id, d.getString("dayKey") ?: first, d.getString("description") ?: "", d.getLong("amount") ?: 0L, d.getString("category") ?: "Otros", d.getString("source") ?: "Manual", d.getTimestamp("createdAt")?.toDate()?.time ?: 0L,
                    d.getString("supplier").orEmpty(), d.getString("folio").orEmpty(),
                    (d.get("received") as? Map<*, *>)?.entries?.mapNotNull { entry ->
                        val id = entry.key as? String ?: return@mapNotNull null
                        val qty = entry.value as? Long ?: return@mapNotNull null
                        id to qty
                    }?.toMap().orEmpty(), d.getBoolean("fromTill") == true) }.sortedByDescending { it.createdAtMillis })
            }
    }

    suspend fun addExpense(description: String, amount: Long, category: String, source: String, delivery: Delivery, dayKey: String = todayKey()) {
        require(description.isNotBlank()) { "Escribe el detalle del gasto." }
        require(amount in 1L..1_000_000_000L) { "Revisa el monto en pesos." }
        val uid = auth.currentUser?.uid ?: error("La sesión expiró. Inicia sesión nuevamente.")
        val folio = invoiceFolio(delivery.folio)
        require(source != "Factura (OCR)" || folio.isNotEmpty()) { "Falta el folio de la factura." }
        require(folio.isEmpty() || delivery.supplier != null) { "Elige un proveedor para guardar el folio." }
        val proposed = delivery.supplier
        val newSupplier = proposed != null && proposed.id.isEmpty()
        val vendor = if (proposed != null && newSupplier) {
            // A contact created from another phone may not yet be in the local list.
            val id = newSupplierId(proposed.name)
            val existing = db.collection("suppliers").get(Source.SERVER).await().documents.filter {
                supplierKey(it.getString("name").orEmpty()) == supplierKey(proposed.name)
            }
            require(existing.size <= 1) { "Elige el proveedor correcto de la lista." }
            existing.singleOrNull()?.let {
                Supplier(it.id, it.getString("name").orEmpty(), it.getString("phone").orEmpty())
            } ?: proposed.copy(id = id, name = proposed.name.trim())
        } else proposed
        val ref = if (folio.isBlank()) expenses.document() else expenses.document("${requireNotNull(vendor).id}_$folio")
        val units = delivery.units.toMap()
        val formats = delivery.formats.groupBy { it.id }
        require(units.size <= 50 && units.values.all { it in 1L..10_000_000L }) {
            "Revisa las cantidades. Se admiten hasta 50 productos distintos por recepción."
        }
        require(formats.isEmpty() || formats.keys == units.keys) { "Revisa los productos recibidos y sus formatos." }
        db.runTransaction { tx ->
            check(!tx.get(ref).exists()) { "Esta factura ya se registró para el proveedor." }
            val supplierRef = vendor?.let { db.collection("suppliers").document(it.id) }
            val current = supplierRef?.let { tx.get(it) }
            val createContact = vendor != null && newSupplier && current?.exists() == false &&
                vendor.id == newSupplierId(vendor.name)
            check(vendor == null || createContact || current?.getString("name") == vendor.name) {
                "El proveedor cambió. Selecciónalo nuevamente."
            }
            val receipts = units.map { (id, qty) ->
                val product = tx.get(products.document(id))
                check(product.exists() && product.getBoolean("active") == true) { "Revisa los productos recibidos." }
                val warning = product.toProduct().receiptWarning(formats[id].orEmpty(), qty)
                check(warning == null) { warning.orEmpty() }
                val stock = product.get("stock") as? Long
                check(stock != null && stock in 0L..10_000_000L) { "Revisa el stock en el inventario." }
                require(qty <= 10_000_000L - stock) { "Cantidad demasiado alta." }
                product.reference to (stock + qty)
            }
            if (createContact) {
                tx.set(supplierRef, mapOf("name" to vendor.name, "phone" to "",
                    "updatedAt" to FieldValue.serverTimestamp()))
            }
            receipts.forEach { (product, stock) -> tx.update(product, "stock", stock, "updatedAt", FieldValue.serverTimestamp()) }
            markMovement(tx, dayKey)
            tx.set(ref, mapOf("dayKey" to dayKey, "description" to description.trim(), "amount" to amount,
                "category" to category, "source" to source, "createdAt" to FieldValue.serverTimestamp(), "userId" to uid,
                "fromTill" to delivery.fromTill, "supplier" to vendor?.id.orEmpty(), "folio" to folio, "received" to units))
            Unit
        }.await()
    }

    fun suppliers(result: (List<Supplier>) -> Unit, fail: () -> Unit) =
        db.collection("suppliers").orderBy("name").addSnapshotListener { snapshot, ex ->
            if (ex != null) fail() else result(snapshot?.documents.orEmpty().map {
                Supplier(it.id, it.getString("name").orEmpty(), it.getString("phone").orEmpty())
            })
        }

    suspend fun saveSupplier(v: Supplier, original: Supplier?): Supplier {
        val collection = db.collection("suppliers")
        val ref = collection.document(v.id.ifEmpty { newSupplierId(v.name) })
        val saved = v.copy(id = ref.id, name = v.name.trim(), phone = v.phone.trim())
        db.runTransaction { tx ->
            val stored = tx.get(ref)
            if (v.id.isNotEmpty()) {
                check(original != null && stored.getString("name") == original.name && stored.getString("phone") == original.phone) {
                    "El contacto cambió. Selecciónalo nuevamente."
                }
            } else {
                check(!stored.exists()) { "Ese proveedor ya existe. Selecciónalo en la lista." }
            }
            tx.set(ref, mapOf("name" to saved.name, "phone" to saved.phone, "updatedAt" to FieldValue.serverTimestamp()))
            Unit
        }.await()
        return saved
    }

    private fun com.google.firebase.firestore.DocumentSnapshot.toProduct(): Product {
        val formats = (get("presentations") as? List<*>)?.mapNotNull { raw ->
            val p = raw as? Map<*, *> ?: return@mapNotNull null
            ProductPresentation(p["name"] as? String ?: "Pack", p["barcode"] as? String ?: "",
                (p["price"] as? Number)?.toLong() ?: 0L, (p["units"] as? Number)?.toLong() ?: 1L)
        }.orEmpty()
        return Product(id, getString("name").orEmpty(), getString("barcode").orEmpty(),
            getLong("price") ?: 0L, getLong("stock") ?: 0L, getLong("minStock") ?: 0L,
            getBoolean("active") != false, formats, cost = getLong("cost"))
    }

    fun observeProducts(onValue: (List<Product>, Boolean) -> Unit, onError: (String) -> Unit): ListenerRegistration =
        products.addSnapshotListener(com.google.firebase.firestore.MetadataChanges.INCLUDE) { snap, err ->
            if (err != null) { onError(err.localizedMessage ?: "Error leyendo productos"); return@addSnapshotListener }
            val current = snap != null && !snap.metadata.isFromCache && !snap.metadata.hasPendingWrites()
            onValue(if (current) snap.documents.map { it.toProduct() } else emptyList(), current)
        }

    fun observeSales(dayKey: String, onValue: (List<Sale>, Boolean) -> Unit, onError: (String) -> Unit): ListenerRegistration =
        sales.whereEqualTo("dayKey", dayKey).addSnapshotListener(com.google.firebase.firestore.MetadataChanges.INCLUDE) { snap, err ->
            if (err != null) { onError(err.localizedMessage ?: "Error leyendo ventas"); return@addSnapshotListener }
            val list = snap?.documents.orEmpty().map { document -> document.toSale(dayKey) }.sortedByDescending { it.createdAtMillis }
            onValue(list, snap != null && !snap.metadata.isFromCache && !snap.metadata.hasPendingWrites())
        }

    suspend fun loadMonthlySales(month: YearMonth): List<Sale> {
        val firstDay = dateKey(month.atDay(1))
        val lastDay = dateKey(month.atEndOfMonth())
        return sales
            .whereGreaterThanOrEqualTo("dayKey", firstDay)
            .whereLessThanOrEqualTo("dayKey", lastDay)
            .get(com.google.firebase.firestore.Source.SERVER)
            .await()
            .documents
            .map { document -> document.toSale(firstDay) }
            .sortedByDescending { it.createdAtMillis }
    }

    private fun com.google.firebase.firestore.DocumentSnapshot.toSale(fallbackDay: String): Sale {
        val lines = saleLines(get("lines"))
        return Sale(id, getString("dayKey") ?: fallbackDay, getLong("total") ?: 0L, lines, getTimestamp("createdAt")?.toDate()?.time ?: 0L, getString("payment") ?: "Sin clasificar")
    }

    suspend fun saveProduct(product: Product, original: Product) {
        require(product.name.isNotBlank()) { "Escribe el nombre del producto." }
        require(product.price > 0 && product.stock >= 0 && product.minStock >= 0) { "El precio debe ser mayor que cero y el stock no puede ser negativo." }
        val barcode = product.barcode.trim()
        val allBarcodes = (listOf(barcode) + product.presentations.map { it.barcode.trim() }).filter { it.isNotBlank() }
        require(product.presentations.all { it.name.isNotBlank() && it.barcode.isNotBlank() && it.price > 0 && it.units > 1 }) { "Revisa el nombre, código, precio y unidades de cada pack." }
        require(allBarcodes.distinct().size == allBarcodes.size && allBarcodes.none { equivalentGtin(it) in allBarcodes }) { "Los códigos de barras de las presentaciones deben ser distintos." }
        val checkedCodes = (allBarcodes + allBarcodes.mapNotNull(::equivalentGtin)).distinct()
        val duplicates = checkedCodes.flatMap { code ->
            products.whereEqualTo("barcode", code).get(Source.SERVER).await().documents +
                products.whereArrayContains("presentationBarcodes", code).get(Source.SERVER).await().documents
        }
        require(duplicates.none { it.id != product.id }) { "Uno de esos códigos de barras ya pertenece a otro producto." }
        val data = mapOf(
            "cost" to product.cost, "name" to product.name.trim(),
            "barcode" to barcode,
            "price" to product.price,
            "stock" to product.stock,
            "minStock" to product.minStock,
            "active" to product.active,
            "presentations" to product.presentations.map { mapOf("name" to it.name.trim(), "barcode" to it.barcode.trim(), "price" to it.price, "units" to it.units) },
            "presentationBarcodes" to product.presentations.map { it.barcode.trim() },
            "updatedAt" to FieldValue.serverTimestamp()
        )
        val creating = product.id.isBlank()
        val ref = if (creating) products.document() else products.document(product.id)
        val oldCodes = if (creating) emptySet() else
            (listOf(original.barcode) + original.presentations.map { it.barcode }).filter { it.isNotBlank() }.toSet()
        // Read equivalent reservations in the transaction too. Only the exact, stored
        // barcode gets a reservation so older clients and deployed rules stay compatible.
        val reservations = (oldCodes + checkedCodes).associateWith { code ->
            db.collection("barcodeOwners").document("b" + code.replace("%", "%25").replace("/", "%2F"))
        }
        db.runTransaction { tx ->
            val owners = reservations.mapValues { tx.get(it.value).getString("productId") }
            check(checkedCodes.all { owners[it] == null || owners[it] == ref.id }) {
                "Otro producto ya utiliza ese código de barras."
            }
            val saved = if (creating) data else {
                val latest = tx.get(ref)
                check(latest.exists() && latest.getBoolean("active") != false) { "Producto retirado. Revisa el inventario." }
                val stock = latest.getLong("stock") ?: 0L
                check(product.stock == original.stock || stock == original.stock) {
                    "El stock cambió a $stock. Cierra y vuelve a abrir el producto antes de ajustarlo."
                }
                check(latest.getLong("cost") == original.cost && latest.getLong("price") == original.price && latest.getString("name") == original.name &&
                    latest.getString("barcode").orEmpty() == original.barcode &&
                    (latest.getLong("minStock") ?: 0L) == original.minStock &&
                    (latest.get("presentations") ?: emptyList<Any>()) == original.presentations.map {
                        mapOf("name" to it.name, "barcode" to it.barcode, "units" to it.units, "price" to it.price)
                    }) { "Otra persona editó este producto. Vuelve a abrirlo para ver los cambios." }
                if (product.stock == original.stock) data + ("stock" to stock) else data
            }
            for ((code, reservation) in reservations) {
                if (code in allBarcodes && owners[code] == null) {
                    tx.set(reservation, mapOf("productId" to ref.id, "code" to code))
                } else if (code in oldCodes && code !in allBarcodes && owners[code] == ref.id) {
                    tx.delete(reservation)
                }
            }
            tx.set(ref, saved)
            Unit
        }.await()
    }

    suspend fun deactivateProduct(product: Product) {
        products.document(product.id).update(mapOf("active" to false, "updatedAt" to FieldValue.serverTimestamp())).await()
    }

    suspend fun addStock(selected: Product, quantityReceived: Long): Long {
        val productRef = products.document(selected.id)
        return db.runTransaction { tx ->
            val snapshot = tx.get(productRef)
            check(snapshot.exists()) { "El producto ya no existe en el inventario." }
            val newStock = snapshot.toProduct().stockAfterReceiving(selected, quantityReceived)
            tx.update(productRef, mapOf("stock" to newStock, "active" to true, "updatedAt" to FieldValue.serverTimestamp()))
            newStock
        }.await()
    }

    private fun writeChecks(tx: com.google.firebase.firestore.Transaction,
        ref: com.google.firebase.firestore.DocumentReference, lines: List<Map<String, Any?>>): String {
        val checks = ref.collection("checks")
        val revision = checks.document().id
        lines.chunked(7).forEachIndexed { index, rows ->
            val total = rows.sumOf { (it.getValue("quantity") as Long) * (it.getValue("unitPrice") as Long) }
            tx.set(checks.document(revision + index), mapOf("lines" to rows, "total" to total))
        }
        return revision
    }

    suspend fun confirmSale(cart: Map<Product, Long>, dayKey: String, payment: String): String {
        require(cart.size <= 56) { "Se admiten hasta 56 presentaciones por venta." }
        require(cart.isNotEmpty()) { "Agrega productos a la venta." }
        val uid = auth.currentUser?.uid ?: error("La sesión expiró. Inicia sesión nuevamente.")
        val saleRef = sales.document()
        return db.runTransaction { tx ->
            val snapshots = cart.keys.map { it.id }.distinct().associateWith { id -> tx.get(products.document(id)) }
            val saleLines = cart.map { (option, qty) ->
                val snapshot = snapshots[option.id]
                check(snapshot?.exists() == true) { "${option.name} ya no existe en el inventario." }
                check(snapshot.getBoolean("active") != false) { "${option.name} ya no está disponible." }
                check(qty in 1L..10000L && option.unitsPerSale > 0) { "La cantidad de ${option.name} no es válida." }
                val baseName = snapshot.getString("name") ?: option.name
                val storedOption = if (option.unitsPerSale > 1) {
                    ((snapshot.get("presentations") as? List<*>)?.mapNotNull { it as? Map<*, *> } ?: emptyList())
                        .firstOrNull { it["barcode"] == option.barcode }
                        ?: error("La presentación ${option.saleLabel} ya no está configurada.")
                } else null
                val price = (storedOption?.get("price") as? Number)?.toLong() ?: snapshot.getLong("price") ?: 0L
                val units = (storedOption?.get("units") as? Number)?.toLong() ?: 1L
                val barcode = storedOption?.get("barcode") as? String ?: snapshot.getString("barcode").orEmpty()
                val label = storedOption?.get("name") as? String ?: "Unidad"
                check(baseName == option.name && label == option.saleLabel && price > 0 && price == option.price && barcode == option.barcode && units == option.unitsPerSale) { "Revisa el precio o contenido de ${option.saleLabel}." }
                SaleLine(option.id, if (units > 1) "$baseName · $label" else baseName, barcode, price, qty, units, snapshot.getLong("cost"))
            }
            val stockChange = saleLines.groupBy { it.productId }.mapValues { (_, lines) -> lines.sumOf { it.stockUnits } }
            stockChange.forEach { (id, units) ->
                val snapshot = snapshots[id]!!
                val stock = snapshot.getLong("stock") ?: 0L
                check(stock >= units) { "Stock insuficiente para ${snapshot.getString("name")}. Disponible: $stock unidades." }
            }
            val total = saleLines.sumOf { it.total }
            require(total in 1L..1000000000L) { "Monto fuera del rango permitido." }
            stockChange.forEach { (id, units) ->
                val snapshot = snapshots[id]!!
                tx.update(products.document(id), mapOf("stock" to ((snapshot.getLong("stock") ?: 0L) - units), "updatedAt" to FieldValue.serverTimestamp()))
            }
            val lines = saleLines.map { mapOf("productId" to it.productId, "name" to it.name, "barcode" to it.barcode, "unitPrice" to it.unitPrice, "quantity" to it.quantity, "unitsPerSale" to it.unitsPerSale, "cost" to it.cost) }
            val revision = if (lines.size > 7) mapOf("revision" to writeChecks(tx, saleRef, lines)) else emptyMap()
            markMovement(tx, dayKey)
            tx.set(saleRef, revision + mapOf("payment" to payment, "dayKey" to dayKey, "total" to total, "lines" to lines, "createdAt" to FieldValue.serverTimestamp(), "userId" to uid))
            saleRef.id
        }.await()
    }

    suspend fun updateSale(original: Sale, requestedLines: List<SaleLine>) {
        val saleRef = sales.document(original.id)
        db.runTransaction { tx ->
            val saleSnapshot = tx.get(saleRef)
            check(saleSnapshot.exists()) { "La venta ya no existe." }
            check(saleSnapshot.toSale(original.dayKey) == original) { "La venta cambió. Vuelve a abrirla para revisar los datos." }
            val oldLines = saleLines(saleSnapshot.get("lines"))
            check(oldLines.isNotEmpty()) { "La venta no contiene artículos que se puedan corregir." }

            val lineKey: (SaleLine) -> String = { "${it.productId}|${it.barcode}" }
            val originalByProduct = oldLines.associateBy(lineKey)
            val requestedByProduct = requestedLines.associateBy(lineKey)
            check(requestedByProduct.size == requestedLines.size) { "Hay artículos repetidos en la corrección." }
            check(requestedByProduct.keys.all(originalByProduct::containsKey)) { "No se pueden agregar artículos a una venta existente." }
            check(requestedLines.all { it.quantity > 0 }) { "La cantidad debe ser mayor que cero." }

            val changes = oldLines.map { old ->
                val newQuantity = requestedByProduct[lineKey(old)]?.quantity ?: 0L
                old to newQuantity
            }
            val changedLines = changes.filter { (old, newQuantity) -> old.quantity != newQuantity }
            val stockChanges = changedLines.groupBy { it.first.productId }.mapValues { (_, rows) ->
                rows.sumOf { (line, newQuantity) -> (line.quantity - newQuantity) * line.unitsPerSale }
            }
            val productSnapshots = stockChanges.keys.associateWith { id ->
                check(id.isNotBlank()) { "Falta el vínculo de un artículo con el inventario." }
                tx.get(products.document(id))
            }
            stockChanges.forEach { (id, stockChange) ->
                val productSnapshot = productSnapshots[id]
                check(productSnapshot?.exists() == true) { "No se encontró el producto vinculado; no se pudo corregir la venta." }
                val stock = productSnapshot.getLong("stock") ?: 0L
                check(stock + stockChange >= 0) { "No hay stock suficiente para aumentar la cantidad vendida." }
                tx.update(products.document(id), mapOf("stock" to (stock + stockChange), "updatedAt" to FieldValue.serverTimestamp()))
            }

            val finalLines = changes.mapNotNull { (old, newQuantity) ->
                if (newQuantity == 0L) null else old.copy(quantity = newQuantity)
            }
            check(finalLines.size <= 56) { "Esta venta antigua supera el límite de edición de 56 líneas." }
            check(finalLines.isNotEmpty()) { "Para quitar todos los artículos, anula la venta completa." }
            val total = finalLines.sumOf { it.total }
            val rows = finalLines.map { mapOf("productId" to it.productId, "name" to it.name, "barcode" to it.barcode, "unitPrice" to it.unitPrice, "quantity" to it.quantity, "unitsPerSale" to it.unitsPerSale, "cost" to it.cost) }
            val revision = if (rows.size > 7) mapOf("revision" to writeChecks(tx, saleRef, rows))
                else if (saleSnapshot.contains("revision")) mapOf("revision" to FieldValue.delete()) else emptyMap()
            markMovement(tx, original.dayKey)
            tx.update(saleRef, revision + mapOf(
                "lines" to rows,
                "total" to total,
                "updatedAt" to FieldValue.serverTimestamp()
            ))
        }.await()
    }

    suspend fun deleteSale(original: Sale) {
        val saleRef = sales.document(original.id)
        db.runTransaction { tx ->
            val saleSnapshot = tx.get(saleRef)
            check(saleSnapshot.exists()) { "La venta ya no existe." }
            check(saleSnapshot.toSale(original.dayKey) == original) { "La venta cambió. Vuelve a abrirla para revisar los datos." }
            val lines = saleLines(saleSnapshot.get("lines"))
            check(lines.all { it.productId.isNotBlank() && it.quantity > 0 }) { "Falta el vínculo con el inventario de algún artículo; no se anuló la venta." }
            val quantitiesByProduct = lines
                .groupBy { it.productId }
                .mapValues { (_, productLines) -> productLines.sumOf { it.stockUnits } }
            val stockUpdates = quantitiesByProduct.map { (productId, quantity) ->
                val ref = products.document(productId)
                ref to (tx.get(ref) to quantity)
            }
            stockUpdates.forEach { (ref, stockInfo) ->
                val productSnapshot = stockInfo.first
                val quantity = stockInfo.second
                check(productSnapshot.exists()) { "No se pudo devolver el stock porque falta un producto de esta venta." }
                val stock = productSnapshot.getLong("stock") ?: 0L
                tx.update(ref, mapOf("stock" to (stock + quantity), "updatedAt" to FieldValue.serverTimestamp()))
            }
            tx.set(db.collection("cancelledSales").document(original.id), mapOf(
                "sale" to requireNotNull(saleSnapshot.data), "by" to requireNotNull(auth.currentUser).uid,
                "at" to FieldValue.serverTimestamp()))
            markMovement(tx, original.dayKey)
            tx.delete(saleRef)
        }.await()
    }

    private fun saleLines(rawLines: Any?): List<SaleLine> = (rawLines as? List<*>)?.mapNotNull { raw ->
        val map = raw as? Map<*, *> ?: return@mapNotNull null
        SaleLine(
            map["productId"] as? String ?: "",
            map["name"] as? String ?: "",
            map["barcode"] as? String ?: "",
            (map["unitPrice"] as? Number)?.toLong() ?: 0L,
            (map["quantity"] as? Number)?.toLong() ?: 0L,
            (map["unitsPerSale"] as? Number)?.toLong() ?: 1L, (map["cost"] as? Number)?.toLong()
        )
    }.orEmpty()

    fun observeAccess(uid: String, update: (Boolean) -> Unit) =
        db.collection("authorizedUsers").document(uid)
            .addSnapshotListener(com.google.firebase.firestore.MetadataChanges.INCLUDE) { snapshot, error ->
                if (error != null) update(false)
                else if (snapshot != null && !snapshot.metadata.isFromCache) update(snapshot.getBoolean("enabled") == true)
            }

    fun todayKey(): String = LocalDate.now(zone).format(DateTimeFormatter.ISO_LOCAL_DATE)
    fun dateKey(date: LocalDate): String = date.format(DateTimeFormatter.ISO_LOCAL_DATE)
    fun parseDay(key: String): LocalDate = LocalDate.parse(key)
}
