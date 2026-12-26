package com.gyg.ventas

import android.app.DatePickerDialog
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.Image
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.ShoppingCart
import androidx.compose.material.icons.filled.Home
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.ListenerRegistration
import com.gyg.ventas.data.Product
import com.gyg.ventas.data.Supplier
import com.gyg.ventas.data.Delivery
import com.gyg.ventas.data.ProductPresentation
import com.gyg.ventas.data.Sale
import com.gyg.ventas.data.Expense
import com.gyg.ventas.data.StoreRepository
import kotlinx.coroutines.launch
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import kotlinx.coroutines.tasks.await
import java.text.NumberFormat
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

private val money = NumberFormat.getCurrencyInstance(Locale("es", "CL")).apply { maximumFractionDigits = 0 }
private fun clp(value: Long) = money.format(value)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (!BuildConfig.DEBUG) {
            com.google.firebase.appcheck.FirebaseAppCheck.getInstance().installAppCheckProviderFactory(
                com.google.firebase.appcheck.playintegrity.PlayIntegrityAppCheckProviderFactory.getInstance()
            )
        }
        window.addFlags(android.view.WindowManager.LayoutParams.FLAG_SECURE)
        setContent {
            MaterialTheme(colorScheme = lightColorScheme(
                primary = Color(0xFF294238), onPrimary = Color(0xFFFFFFFF),
                secondary = Color(0xFFC88B2D), onSecondary = Color(0xFF211A10),
                tertiary = Color(0xFF9A4F3B),
                background = Color(0xFFF4F2EC), onBackground = Color(0xFF252923),
                surface = Color(0xFFFFFFFF), onSurface = Color(0xFF252923),
                surfaceVariant = Color(0xFFEAE8E1), onSurfaceVariant = Color(0xFF686D66),
                primaryContainer = Color(0xFFE2EAE4), onPrimaryContainer = Color(0xFF24392F),
                secondaryContainer = Color(0xFFF4E8D1), onSecondaryContainer = Color(0xFF57401E),
                surfaceContainerLowest = Color(0xFFFFFFFF), surfaceContainerLow = Color(0xFFFAF9F5),
                surfaceContainer = Color(0xFFF0EFE9), surfaceContainerHigh = Color(0xFFE9E8E2),
                surfaceContainerHighest = Color(0xFFDFE0D9), outline = Color(0xFFC9CDC5),
                outlineVariant = Color(0xFFE0E2DB)
            ), typography = Typography(
                displayLarge = TextStyle(fontSize = 44.sp, lineHeight = 50.sp, fontWeight = FontWeight.Bold),
                headlineLarge = TextStyle(fontSize = 32.sp, lineHeight = 38.sp, fontWeight = FontWeight.Bold),
                headlineMedium = TextStyle(fontSize = 26.sp, lineHeight = 32.sp, fontWeight = FontWeight.Bold),
                headlineSmall = TextStyle(fontSize = 22.sp, lineHeight = 28.sp, fontWeight = FontWeight.Bold),
                titleLarge = TextStyle(fontSize = 20.sp, lineHeight = 25.sp, fontWeight = FontWeight.SemiBold),
                titleMedium = TextStyle(fontSize = 16.sp, lineHeight = 21.sp, fontWeight = FontWeight.SemiBold),
                titleSmall = TextStyle(fontSize = 14.sp, lineHeight = 19.sp, fontWeight = FontWeight.SemiBold),
                bodyLarge = TextStyle(fontSize = 16.sp, lineHeight = 23.sp),
                bodyMedium = TextStyle(fontSize = 14.sp, lineHeight = 20.sp),
                bodySmall = TextStyle(fontSize = 12.sp, lineHeight = 17.sp),
                labelLarge = TextStyle(fontSize = 13.sp, lineHeight = 17.sp, fontWeight = FontWeight.Medium),
                labelMedium = TextStyle(fontSize = 11.sp, lineHeight = 15.sp, fontWeight = FontWeight.Medium)
            )) { AppRoot() }
        }
    }
}

@Composable private fun AppRoot() {
    val auth = remember { FirebaseAuth.getInstance() }
    var user by remember { mutableStateOf(auth.currentUser) }
    DisposableEffect(auth) { val listener = FirebaseAuth.AuthStateListener { user = it.currentUser }; auth.addAuthStateListener(listener); onDispose { auth.removeAuthStateListener(listener) } }
    if (user == null) LoginScreen(onSignedIn = { user = auth.currentUser }) else key(user!!.uid) {
        val uid = user!!.uid
        var allowed by remember { mutableStateOf<Boolean?>(null) }
        DisposableEffect(uid) {
            val registration = StoreRepository().observeAccess(uid) { allowed = it }
            onDispose { registration.remove() }
        }
        if (allowed == true) StoreScreen(onSignOut = { auth.signOut(); user = null })
        else Column(Modifier.fillMaxSize().padding(24.dp), verticalArrangement = Arrangement.Center) {
            Text(if (allowed == null) "Verificando acceso en la nube…" else "Esta cuenta no tiene acceso al negocio.")
            TextButton(onClick = { auth.signOut(); user = null }) { Text("Cambiar cuenta") }
        }
    }
}

@Composable private fun LoginScreen(onSignedIn: () -> Unit) {
    val scope = rememberCoroutineScope(); val auth = remember { FirebaseAuth.getInstance() }
    var email by remember { mutableStateOf("") }; var password by remember { mutableStateOf("") }; var error by remember { mutableStateOf("") }; var busy by remember { mutableStateOf(false) }
    Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        Box(Modifier.fillMaxWidth().fillMaxHeight(0.40f).background(MaterialTheme.colorScheme.primary))
        Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().verticalScroll(rememberScrollState()).padding(horizontal = 22.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Spacer(Modifier.height(34.dp))
            Box(Modifier.size(76.dp).background(Color.White, RoundedCornerShape(16.dp)).padding(3.dp), contentAlignment = Alignment.Center) {
                Image(painterResource(com.gyg.ventas.R.drawable.ic_launcher_art), contentDescription = "Logo GYG Botillería", modifier = Modifier.fillMaxSize().clip(RoundedCornerShape(13.dp)), contentScale = ContentScale.Crop)
            }
            Spacer(Modifier.height(15.dp))
            Text("GYG BOTILLERÍA", color = Color(0xFFE6B457), style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
            Text("Ventas e inventario", color = Color.White, style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
            Text("Inventario y ventas, en un solo lugar", color = Color(0xFFD7D9D1), style = MaterialTheme.typography.bodyMedium)
            Spacer(Modifier.height(30.dp))
            Card(Modifier.fillMaxWidth().padding(bottom = 24.dp), shape = RoundedCornerShape(18.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface), elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)) {
                Column(Modifier.fillMaxWidth().padding(22.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Text("Qué bueno verte", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
                        Text("Ingresa para continuar con tu negocio", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    OutlinedTextField(email, { email = it; error = "" }, label = { Text("Correo electrónico") }, singleLine = true, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(15.dp), keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email))
                    OutlinedTextField(password, { password = it; error = "" }, label = { Text("Contraseña") }, singleLine = true, visualTransformation = PasswordVisualTransformation(), modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(15.dp))
                    if (error.isNotBlank()) Text(error, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                    Button(enabled = !busy && email.isNotBlank() && password.isNotBlank(), onClick = { busy = true; scope.launch { try { auth.signInWithEmailAndPassword(email.trim(), password).await(); onSignedIn() } catch (e: Exception) { error = e.localizedMessage ?: "No se pudo iniciar sesión." } finally { busy = false } } }, modifier = Modifier.fillMaxWidth().height(56.dp), shape = RoundedCornerShape(16.dp), colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFF2A62A), contentColor = Color(0xFF241704))) { Text(if (busy) "Ingresando…" else "Entrar a mi negocio  →", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleSmall) }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                        Text("●", color = Color(0xFF4A8D64), style = MaterialTheme.typography.labelSmall)
                        Spacer(Modifier.width(6.dp))
                        Text("Acceso seguro con Firebase", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
    }
}


private enum class Tab(val label: String) { INVENTORY("Inventario"), SALE("Venta"), HISTORY("Historial") }

@Composable private fun RestockDialog(product: Product, onDismiss: () -> Unit, onAdd: (Long, (String?) -> Unit) -> Unit) {
    var amount by remember(product.id, product.saleLabel) { mutableStateOf("") }
    var busy by remember(product.id) { mutableStateOf(false) }
    var error by remember(product.id) { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = { if (!busy) onDismiss() },
        title = { Text(if (product.active) "Agregar stock" else "Reactivar producto") },
        text = { Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(product.name, fontWeight = FontWeight.SemiBold)
            Text("Stock actual: ${product.stock}")
            amount.toLongOrNull()?.takeIf { it in 1L..10000000L }?.let {
                Text("Nuevo stock: ${product.stock + it * product.unitsPerSale} unidades", fontWeight = FontWeight.Bold)
            }
            if (!product.active) Text("Este producto fue retirado. Al sumar stock volverá a estar disponible para la venta.")
            OutlinedTextField(amount, { amount = it.filter(Char::isDigit); error = "" }, label = { Text(if (product.unitsPerSale > 1) "Packs recibidos" else "Unidades recibidas") }, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number))
            Text(if (product.unitsPerSale > 1) "Cada ${product.saleLabel} suma ${product.unitsPerSale} unidades al inventario." else "La cantidad ingresada se sumará al stock actual.", style = MaterialTheme.typography.bodySmall)
            if (error.isNotBlank()) Text(error, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
        } },
        confirmButton = { Button(enabled = !busy, onClick = {
            val quantity = amount.toLongOrNull()
            if (quantity == null || quantity <= 0) error = "Ingresa una cantidad mayor que cero."
            else { busy = true; onAdd(quantity) { message -> busy = false; error = message.orEmpty() } }
        }) { Text(if (busy) "Guardando…" else if (product.active) "Sumar stock" else "Reactivar y sumar") } },
        dismissButton = { TextButton(enabled = !busy, onClick = onDismiss) { Text("Cancelar") } }
    )
}

@Composable private fun SaleEditDialog(sale: Sale, onDismiss: () -> Unit, onSave: (List<com.gyg.ventas.data.SaleLine>, (String?) -> Unit) -> Unit) {
    var quantities by remember(sale.id) { mutableStateOf(sale.lines.map { it.quantity }) }
    var busy by remember(sale.id) { mutableStateOf(false) }
    var error by remember(sale.id) { mutableStateOf("") }
    val total = sale.lines.indices.sumOf { sale.lines[it].unitPrice * quantities[it] }
    AlertDialog(
        onDismissRequest = { if (!busy) onDismiss() },
        title = { Text("Corregir venta") },
        text = { Column(Modifier.heightIn(max = 420.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("Ajusta las cantidades. Las unidades que quites volverán al inventario.", style = MaterialTheme.typography.bodySmall)
            sale.lines.forEachIndexed { index, line ->
                Card(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(10.dp)) {
                        Text(line.name, fontWeight = FontWeight.SemiBold)
                        Text("Precio de la venta: ${clp(line.unitPrice)}", style = MaterialTheme.typography.bodySmall)
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            TextButton(enabled = !busy && quantities[index] > 0, onClick = { quantities = quantities.toMutableList().also { it[index]-- } }) { Text("−") }
                            Text("${quantities[index]} unidades")
                            TextButton(enabled = !busy, onClick = { quantities = quantities.toMutableList().also { it[index]++ } }) { Text("+") }
                            Spacer(Modifier.weight(1f))
                            Text(clp(line.unitPrice * quantities[index]))
                        }
                        if (quantities[index] == 0L) Text("Este artículo se quitará de la venta.", color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
            HorizontalDivider()
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) { Text("Nuevo total", fontWeight = FontWeight.Bold); Text(clp(total), fontWeight = FontWeight.Bold) }
            if (quantities.all { it == 0L }) Text("Para retirar todos los artículos, anula la venta completa.", color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
            if (error.isNotBlank()) Text(error, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
        } },
        confirmButton = { Button(enabled = !busy && quantities.any { it > 0 }, onClick = {
            busy = true
            val lines = sale.lines.mapIndexedNotNull { index, line -> quantities[index].takeIf { it > 0 }?.let { line.copy(quantity = it) } }
            onSave(lines) { message -> busy = false; error = message.orEmpty() }
        }) { Text(if (busy) "Guardando…" else "Guardar corrección") } },
        dismissButton = { TextButton(enabled = !busy, onClick = onDismiss) { Text("Cancelar") } }
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable private fun StoreScreen(onSignOut: () -> Unit) {
    val repo = remember { StoreRepository() }; val scope = rememberCoroutineScope()
    var tab by remember { mutableStateOf(Tab.SALE) }; var products by remember { mutableStateOf(emptyList<Product>()) }; var error by remember { mutableStateOf("") }; var info by remember { mutableStateOf("") }; var query by remember { mutableStateOf("") }
    var selectedDate by remember { mutableStateOf(repo.todayKey()) }; var daySales by remember { mutableStateOf(emptyList<Sale>()) }
    var showMonthlyReport by remember { mutableStateOf(false) }
    var vendors by remember { mutableStateOf(emptyList<Supplier>()) }
    var directory by remember { mutableStateOf(false) }
    var showExpenses by rememberSaveable { mutableStateOf(false) }
    var showExpenseEditor by remember { mutableStateOf(false) }
    var expenseDraftDescription by remember { mutableStateOf("") }
    var expenseDraftAmount by remember { mutableStateOf("") }
    var expenseDraftSource by remember { mutableStateOf("Manual") }
    var expenseOcrNote by remember { mutableStateOf("") }
    var reportMonth by remember { mutableStateOf(YearMonth.now(ZoneId.of("America/Santiago"))) }
    var monthSales by remember { mutableStateOf(emptyList<Sale>()) }
    var monthExpenses by remember { mutableStateOf(emptyList<Expense>()) }
    var reportLoading by remember { mutableStateOf(false) }
    var menuExpanded by remember { mutableStateOf(false) }
    val cart = remember { mutableStateMapOf<String, Pair<Product, Long>>() }
    var editor by remember { mutableStateOf<Product?>(null) }; var productToDelete by remember { mutableStateOf<Product?>(null) }
    var productToRestock by remember { mutableStateOf<Product?>(null) }
    var saleToEdit by remember { mutableStateOf<Sale?>(null) }
    var saleToDelete by remember { mutableStateOf<Sale?>(null) }
    var saleActionBusy by remember { mutableStateOf(false) }
    var saleBusy by remember { mutableStateOf(false) }
    DisposableEffect(repo) {
        val sub = repo.suppliers({ vendors = it }, { error = "No se pudieron consultar los proveedores." })
        onDispose { sub.remove() }
    }

    DisposableEffect(repo) {
        val reg = repo.observeProducts({ freshProducts ->
            products = freshProducts
            cart.toMap().forEach { (key, pair) ->
                val quantity = pair.second
                val latest = freshProducts.firstOrNull { it.id == pair.first.id && it.active }
                val option = latest?.optionForBarcode(pair.first.barcode)
                if (option == null) cart.remove(key) else cart[key] = option to quantity
            }
        }, { error = it })
        onDispose { reg.remove() }
    }
    var synced by remember(selectedDate) { mutableStateOf(false) }
    DisposableEffect(selectedDate) {
        daySales = emptyList()
        val reg = repo.observeSales(selectedDate, { list, current -> daySales = list; synced = current }, { synced = false; error = it })
        onDispose { reg.remove() }
    }
    val context = LocalContext.current
    DisposableEffect(showExpenses, reportMonth) {
        if (showExpenses) {
            val reg = repo.observeExpenses(reportMonth, { monthExpenses = it; error = "" }, { error = it })
            onDispose { reg.remove() }
        } else onDispose { }
    }
    LaunchedEffect(showMonthlyReport, reportMonth) {
        if (showMonthlyReport) {
            reportLoading = true
            try { monthSales = repo.loadMonthlySales(reportMonth); error = "" }
            catch (e: Exception) { monthSales = emptyList(); error = e.localizedMessage ?: "No se pudo cargar el informe mensual." }
            finally { reportLoading = false }
        }
    }
    var receiptText by remember { mutableStateOf("") }
    var camera by remember { mutableStateOf(false) }
    fun openCamera() { showExpenseEditor = false; camera = true; error = "" }
    if (camera) ReceiptCamera({ camera = false }) { draft ->
                camera = false
                expenseDraftSource = "Factura (OCR)"
                expenseDraftAmount = draft.amount
                expenseDraftDescription = draft.supplier
                receiptText = draft.rows.joinToString("\n")
                expenseOcrNote = when {
                    receiptText.isEmpty() -> "No se distingue el texto. Repite la foto con luz uniforme y sin reflejos."
                    draft.amount.isEmpty() -> "No pude identificar un total único. Consulta el texto leído o repite la foto."
                    else -> "Total sugerido " + clp(draft.amount.toLong()) + ". Verifica el monto y el proveedor."
                }
                showExpenseEditor = true
    }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        if (it) openCamera() else error = "Permite el acceso a la cámara en Ajustes para leer facturas."
    }
    fun captureInvoice() {
        if (context.checkSelfPermission(android.Manifest.permission.CAMERA) == 0) openCamera()
        else permission.launch(android.Manifest.permission.CAMERA)
    }
    var inventoryQuery by remember { mutableStateOf("") }
    var showScanner by remember { mutableStateOf(false) }
    var scannerCallback by remember { mutableStateOf<((String) -> Unit)?>(null) }
    fun scan(onCode: (String) -> Unit) { scannerCallback = onCode; showScanner = true }
    BackHandler(enabled = showMonthlyReport || showExpenses) { showMonthlyReport = false; showExpenses = false; error = "" }
    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = { Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(11.dp)) {
                    Box(Modifier.size(36.dp).background(MaterialTheme.colorScheme.primary, RoundedCornerShape(9.dp)), contentAlignment = Alignment.Center) { Text("GYG", color = Color.White, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Black) }
                    Column { Text("BOTILLERÍA", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, fontWeight = FontWeight.Medium); Text(when { showMonthlyReport -> "Informe mensual"; showExpenses -> "Caja y gastos"; else -> "Ventas" }, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurface, style = MaterialTheme.typography.titleMedium) }
                } },
                navigationIcon = { if (showMonthlyReport || showExpenses) IconButton(onClick = { showMonthlyReport = false; showExpenses = false; error = ""; info = "" }) { Icon(Icons.Filled.ArrowBack, "Volver", tint = MaterialTheme.colorScheme.onSurface) } },
                actions = {
                    if (!showMonthlyReport) {
                        Box {
                            IconButton(onClick = { menuExpanded = true }) { Icon(Icons.Filled.MoreVert, "Más opciones", tint = MaterialTheme.colorScheme.onSurface) }
                            DropdownMenu(expanded = menuExpanded, onDismissRequest = { menuExpanded = false }) {
                                DropdownMenuItem(text = { Text("Informe mensual") }, onClick = {
                                    menuExpanded = false
                                    reportMonth = YearMonth.now(ZoneId.of("America/Santiago"))
                                    showMonthlyReport = true
                                    info = ""
                                    error = ""
                                })
                                DropdownMenuItem(text = { Text("Proveedores") }, onClick = { menuExpanded = false; directory = true })
                                DropdownMenuItem(text = { Text("Gastos y compras") }, onClick = {
                                    menuExpanded = false
                                    reportMonth = YearMonth.now(ZoneId.of("America/Santiago"))
                                    showExpenses = true
                                    info = ""
                                    error = ""
                                })
                                DropdownMenuItem(text = { Text("Salir") }, onClick = { menuExpanded = false; onSignOut() })
                            }
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background, scrolledContainerColor = MaterialTheme.colorScheme.surface)
            )
        },
        bottomBar = { if (!showMonthlyReport && !showExpenses) NavigationBar(containerColor = MaterialTheme.colorScheme.surface, contentColor = MaterialTheme.colorScheme.onSurface, tonalElevation = 5.dp) { Tab.entries.forEach { t -> NavigationBarItem(selected = tab == t, onClick = { tab = t; error = ""; info = "" }, icon = { GygGlyph(when (t) { Tab.INVENTORY -> "stock"; Tab.SALE -> "sale"; Tab.HISTORY -> "history" }, if (tab == t) MaterialTheme.colorScheme.onSecondaryContainer else MaterialTheme.colorScheme.onSurfaceVariant, 23.dp) }, label = { Text(t.label, fontWeight = if (tab == t) FontWeight.Bold else FontWeight.Medium) }, colors = NavigationBarItemDefaults.colors(selectedIconColor = MaterialTheme.colorScheme.onSecondaryContainer, selectedTextColor = MaterialTheme.colorScheme.onSurface, indicatorColor = MaterialTheme.colorScheme.secondaryContainer, unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant, unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant)) } } },
        floatingActionButton = { if (!showMonthlyReport && !showExpenses && tab == Tab.INVENTORY) FloatingActionButton(onClick = { editor = Product() }, containerColor = MaterialTheme.colorScheme.secondary, contentColor = MaterialTheme.colorScheme.onSecondary, shape = RoundedCornerShape(17.dp)) { Icon(Icons.Filled.Add, "Agregar producto") } }
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding).background(MaterialTheme.colorScheme.background)) {
            if (error.isNotBlank()) Text(error, color = MaterialTheme.colorScheme.error, modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp))
            if (info.isNotBlank() && !showMonthlyReport) Text(info, color = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp))
            if (showMonthlyReport) {
                MonthlyReportScreen(
                    month = reportMonth,
                    sales = monthSales,
                    loading = reportLoading,
                    onPrevious = { reportMonth = reportMonth.minusMonths(1) },
                    onNext = { if (reportMonth < YearMonth.now(ZoneId.of("America/Santiago"))) reportMonth = reportMonth.plusMonths(1) },
                )
            } else if (showExpenses) {
                ExpensesScreen(products, vendors, monthExpenses, reportMonth, onMonthChange = { reportMonth = it }, onAddManual = { expenseDraftDescription = ""; expenseDraftAmount = ""; expenseDraftSource = "Manual"; expenseOcrNote = ""; showExpenseEditor = true }, onScanInvoice = { captureInvoice() })
            } else when (tab) {
                Tab.INVENTORY -> InventoryScreen(products, inventoryQuery, { inventoryQuery = it }, { editor = it }, { productToDelete = it }, { productToRestock = it }, { scan { code ->
                    val option = products.sortedByDescending { it.active }.firstNotNullOfOrNull { it.optionForBarcode(code) }
                    if (option != null) productToRestock = option else editor = Product(barcode = code)
                } })
                Tab.SALE -> SalesScreen(products.filter { it.active }, cart, { product, delta ->
                    val key = cartKey(product)
                    val old = cart[key]?.second ?: 0
                    val next = old + delta
                    val occupiedByOtherOptions = cart.values.filter { it.first.id == product.id && cartKey(it.first) != key }.sumOf { it.first.unitsPerSale * it.second }
                    if (next <= 0) { cart.remove(key); error = "" }
                    else if (delta > 0 && occupiedByOtherOptions + next * product.unitsPerSale > product.stock) error = "Stock insuficiente para ${product.name}. Disponible: ${product.stock} unidades."
                    else { cart[key] = product to next; error = "" }
                }, { query = it }, query, { scan { code ->
                    val p = products.firstNotNullOfOrNull { if (it.active) it.optionForBarcode(code) else null }
                    if (p == null) error = "No hay un producto activo con código $code."
                    else if (p.stock < p.unitsPerSale) error = "${p.name} no tiene stock suficiente para ${p.saleLabel}."
                    else {
                        val key = cartKey(p)
                        val reserved = cart.values.filter { it.first.id == p.id }.sumOf { it.first.unitsPerSale * it.second }
                        val qty = (cart[key]?.second ?: 0) + 1
                        if (reserved + p.unitsPerSale > p.stock) error = "Stock insuficiente para ${p.name}. Disponible: ${p.stock} unidades."
                        else { cart[key] = p to qty; error = "" }
                    }
                } }, saleBusy, { change, payment ->
                    if (!saleBusy) {
                        saleBusy = true
                        val order = cart.values.associate { it.first to it.second }
                        scope.launch {
                        try {
                            repo.confirmSale(order, repo.todayKey(), payment)
                            cart.clear(); query = ""; selectedDate = repo.todayKey(); info = if (change == null) "Venta guardada correctamente." else "Venta registrada · Vuelto " + clp(change); error = ""
                        } catch (e: Exception) { error = e.localizedMessage ?: "No se pudo guardar la venta." }
                        finally { saleBusy = false }
                        }
                    }
                })
                Tab.HISTORY -> HistoryScreen(selectedDate, daySales, synced, { selectedDate = it }, { pickDate(context, selectedDate, { selectedDate = it }, repo) }, { saleToEdit = it }, { saleToDelete = it })
            }
        }
    }
    if (showExpenseEditor) ExpenseEditorDialog(products, vendors, { directory = true }, ::scan,
        initialDescription = expenseDraftDescription, initialAmount = expenseDraftAmount, source = expenseDraftSource, ocrNote = expenseOcrNote, receiptText = receiptText, retry = { captureInvoice() },
        onDismiss = { showExpenseEditor = false },
        onSave = { description, amount, category, source, delivery, report -> scope.launch { try { repo.addExpense(description, amount, category, source, delivery); reportMonth = YearMonth.now(ZoneId.of("America/Santiago")); showExpenseEditor = false; error = ""; info = "Gasto registrado."; report(null) } catch (e: Exception) { report(e.localizedMessage ?: "No se pudo guardar el gasto.") } } }
    )
    if (showScanner) BarcodeScannerDialog(onBarcode = { code -> showScanner = false; scannerCallback?.invoke(code); scannerCallback = null }, onDismiss = { showScanner = false; scannerCallback = null })
    if (directory) VendorDirectory(vendors, repo) { directory = false }
    if (productToRestock != null) RestockDialog(product = productToRestock!!, onDismiss = { productToRestock = null }, onAdd = { quantity, report -> scope.launch { try { val factor = productToRestock!!.unitsPerSale; require(quantity <= Long.MAX_VALUE / factor) { "La cantidad es demasiado grande." }; val addition = quantity * factor; val totalStock = repo.addStock(productToRestock!!.id, addition, reactivate = !productToRestock!!.active); info = "Stock actualizado: $totalStock unidades."; error = ""; productToRestock = null; report(null) } catch (e: Exception) { report(e.localizedMessage ?: "No se pudo agregar stock.") } } })
    if (editor != null) ProductEditorDialog(product = editor!!, onDismiss = { editor = null }, onScan = { _, receive -> scan(receive) }, onSave = { p, report -> scope.launch { try { repo.saveProduct(p, requireNotNull(editor)); info = "Producto guardado."; error = ""; editor = null; report(null) } catch (e: Exception) { report(e.localizedMessage ?: "No se pudo guardar el producto.") } } })
    if (productToDelete != null) AlertDialog(
        onDismissRequest = { productToDelete = null },
        title = { Text("Retirar producto") },
        text = { Text("¿Quieres retirar ${productToDelete!!.name} del inventario? Se conservará en el historial de ventas.") },
        confirmButton = { TextButton(onClick = { val p = productToDelete!!; productToDelete = null; scope.launch { try { repo.deactivateProduct(p); info = "Producto retirado del inventario."; error = "" } catch (e: Exception) { error = e.localizedMessage ?: "No se pudo retirar el producto." } } }) { Text("Retirar") } },
        dismissButton = { TextButton(onClick = { productToDelete = null }) { Text("Cancelar") } }
    )
    if (saleToEdit != null) SaleEditDialog(sale = saleToEdit!!, onDismiss = { if (!saleActionBusy) saleToEdit = null }, onSave = { lines, report ->
        if (!saleActionBusy) scope.launch {
            saleActionBusy = true
            try { repo.updateSale(saleToEdit!!, lines); info = "Venta corregida; stock y total actualizados."; error = ""; saleToEdit = null; report(null) }
            catch (e: Exception) { report(e.localizedMessage ?: "No se pudo corregir la venta.") }
            finally { saleActionBusy = false }
        }
    })
    if (saleToDelete != null) AlertDialog(
        onDismissRequest = { if (!saleActionBusy) saleToDelete = null },
        title = { Text("Anular venta") },
        text = { Text("Se devolverá el stock y quedará una copia de la venta anulada en la nube. ¿Continuar?") },
        confirmButton = { TextButton(enabled = !saleActionBusy, onClick = { val sale = saleToDelete!!; saleActionBusy = true; scope.launch { try { repo.deleteSale(sale); info = "Venta anulada y stock devuelto al inventario."; error = ""; saleToDelete = null } catch (e: Exception) { error = e.localizedMessage ?: "No se pudo anular la venta."; saleToDelete = null } finally { saleActionBusy = false } } }) { Text(if (saleActionBusy) "Procesando…" else "Anular venta") } },
        dismissButton = { TextButton(enabled = !saleActionBusy, onClick = { saleToDelete = null }) { Text("Cancelar") } }
    )
}

@OptIn(ExperimentalMaterial3Api::class)
private fun searchProducts(products: List<Product>, query: String): List<Product> {
    fun normalize(value: String) = java.text.Normalizer.normalize(value.lowercase(), java.text.Normalizer.Form.NFD)
        .filter { it.isLetterOrDigit() }
    val terms = query.trim().split(' ').map(::normalize).filter { it.isNotEmpty() }
    if (terms.isEmpty()) return products
    return products.filter { item ->
        val index = normalize(item.name + " " + item.barcode + " " +
            item.presentations.joinToString(" ") { it.name + " " + it.barcode })
        terms.all { index.contains(it) }
    }.sortedByDescending { it.optionForBarcode(query.trim()) != null }
}

@Composable private fun InventoryScreen(products: List<Product>, query: String, onQuery: (String) -> Unit, onEdit: (Product) -> Unit, onDelete: (Product) -> Unit, restock: (Product) -> Unit, onScan: () -> Unit) {
    val active = products.filter { it.active }
    val lowStock = active.count { it.stock <= it.minStock }
    var mode by rememberSaveable { mutableStateOf("Activos") }
    Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).padding(horizontal = 16.dp)) {
        Text("Inventario", modifier = Modifier.padding(top = 10.dp), style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf("Activos" to active.size, "Por reponer" to lowStock, "Retirados" to products.size - active.size).forEach { (label, count) ->
                FilterChip(selected = mode == label, onClick = { mode = label }, label = { Text("$label $count") })
            }
        }
        OutlinedTextField(query, onQuery, trailingIcon = { if (query.isNotEmpty()) TextButton(onClick = { onQuery("") }) { Text("Borrar") } }, modifier = Modifier.fillMaxWidth(), singleLine = true, shape = RoundedCornerShape(13.dp), leadingIcon = { Icon(Icons.Filled.Search, "Buscar", tint = MaterialTheme.colorScheme.onSurfaceVariant) }, label = { Text("Buscar en inventario") }, placeholder = { Text("Producto o código de barras") }, colors = OutlinedTextFieldDefaults.colors(unfocusedContainerColor = MaterialTheme.colorScheme.surface, focusedContainerColor = MaterialTheme.colorScheme.surface, unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant))
        OutlinedButton(onClick = onScan, modifier = Modifier.fillMaxWidth().padding(top = 9.dp, bottom = 3.dp).height(46.dp), shape = RoundedCornerShape(9.dp), border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outline)) { GygGlyph("scan", MaterialTheme.colorScheme.primary, 18.dp); Spacer(Modifier.width(8.dp)); Text("Escanear para sumar stock", color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.SemiBold) }
        val filtered = searchProducts(products.filter { it.active == (mode != "Retirados") && (mode != "Por reponer" || it.stock <= it.minStock) }, query)
        var listOpen by remember { mutableStateOf(false) }
        if (mode == "Por reponer" && lowStock > 0) {
            val needs = active.filter { it.stock <= it.minStock }.sortedWith(compareBy<Product> { it.stock }.thenBy { it.name })
            TextButton(onClick = { listOpen = true }, modifier = Modifier.fillMaxWidth()) { Text("Preparar lista de compras ($lowStock)") }
            if (listOpen) PurchaseList(needs) { listOpen = false }
        }
        if (filtered.isEmpty()) EmptyState("Sin productos en esta vista", "Revisa la búsqueda o selecciona otro filtro.")
        LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(9.dp), contentPadding = PaddingValues(top = 7.dp, bottom = 88.dp)) { items(filtered, key = { it.id }) { p ->
            Card(Modifier.fillMaxWidth(), shape = RoundedCornerShape(18.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface), elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)) {
                Row(Modifier.fillMaxWidth().clickable { if (p.active) onEdit(p) else restock(p) }.padding(start = 12.dp, end = 9.dp, top = 11.dp, bottom = 11.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(11.dp)) {
                    Box(Modifier.size(43.dp).background(if (p.stock <= p.minStock) Color(0xFFFCE5D8) else MaterialTheme.colorScheme.surfaceContainer, RoundedCornerShape(12.dp)), contentAlignment = Alignment.Center) { GygGlyph("stock", if (p.stock <= p.minStock) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.onSurfaceVariant, 21.dp) }
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(p.name, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleSmall, maxLines = 1)
                        Text("${p.barcode.ifBlank { "Sin código de barras" }}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
                        Text(if (!p.active) "Retirado · ${p.stock} unidades" else if (p.stock == 0L) "Agotado · ${clp(p.price)}" else "${p.stock} en stock  ·  ${clp(p.price)}", style = MaterialTheme.typography.bodySmall, color = if (p.stock <= p.minStock) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.onSurfaceVariant, fontWeight = if (p.stock <= p.minStock) FontWeight.Bold else FontWeight.Normal)
                        p.presentations.firstOrNull()?.let { Text("${it.name} · ${it.units} unidades · ${clp(it.price)}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary, maxLines = 1) }
                    }
                    if (!p.active || p.stock == 0L) TextButton(onClick = { restock(p) }) { Text(if (p.active) "Reponer" else "Reactivar") }
                    if (p.active) Box { var expanded by remember(p.id) { mutableStateOf(false) }; TextButton(onClick = { expanded = true }, contentPadding = PaddingValues(horizontal = 8.dp)) { Text("•••", color = MaterialTheme.colorScheme.onSurfaceVariant, fontWeight = FontWeight.Bold) }; DropdownMenu(expanded, { expanded = false }) { DropdownMenuItem(text = { Text("Sumar stock") }, onClick = { expanded = false; restock(p) }); DropdownMenuItem(text = { Text("Editar producto") }, onClick = { expanded = false; onEdit(p) }); DropdownMenuItem(text = { Text("Retirar del inventario", color = MaterialTheme.colorScheme.error) }, onClick = { expanded = false; onDelete(p) }) } }
                }
            }
        } }
    }
}

@Composable private fun ProductEditorDialog(product: Product, onDismiss: () -> Unit, onScan: (Boolean, (String) -> Unit) -> Unit, onSave: (Product, (String?) -> Unit) -> Unit) {
    val pack = product.presentations.firstOrNull()
    var name by remember(product.id) { mutableStateOf(product.name) }
    var barcode by remember(product.id) { mutableStateOf(product.barcode) }
    var cost by remember(product.id) { mutableStateOf(product.cost?.toString().orEmpty()) }
    var price by remember(product.id) { mutableStateOf(if (product.price == 0L) "" else product.price.toString()) }
    var stock by remember(product.id) { mutableStateOf(product.stock.toString()) }
    var minStock by remember(product.id) { mutableStateOf(product.minStock.toString()) }
    var hasPack by remember(product.id) { mutableStateOf(pack != null) }
    var packName by remember(product.id) { mutableStateOf(pack?.name ?: "Pack") }
    var packBarcode by remember(product.id) { mutableStateOf(pack?.barcode.orEmpty()) }
    var packPrice by remember(product.id) { mutableStateOf(pack?.price?.takeIf { it > 0 }?.toString().orEmpty()) }
    var packUnits by remember(product.id) { mutableStateOf(pack?.units?.toString() ?: "6") }
    var saveError by remember(product.id) { mutableStateOf("") }
    var saving by remember(product.id) { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = { if (!saving) onDismiss() },
        title = { Column(verticalArrangement = Arrangement.spacedBy(2.dp)) { Text(if (product.id.isBlank()) "Agregar producto" else "Editar producto", fontWeight = FontWeight.Bold); Text("Datos de inventario y venta", color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall) } },
        text = { Column(Modifier.heightIn(max = 510.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(11.dp)) {
            OutlinedTextField(name, { name = it; saveError = "" }, modifier = Modifier.fillMaxWidth(), label = { Text("Nombre del producto") }, placeholder = { Text("Ej. Cerveza Lager 350 ml") }, singleLine = true, shape = RoundedCornerShape(10.dp))
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                OutlinedTextField(barcode, { barcode = it; saveError = "" }, label = { Text("Código de la unidad") }, modifier = Modifier.weight(1f), singleLine = true, shape = RoundedCornerShape(10.dp), keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number))
                IconButton(onClick = { onScan(false) { barcode = it; saveError = "" } }, modifier = Modifier.size(48.dp)) { GygGlyph("scan", MaterialTheme.colorScheme.primary, 21.dp) }
            }
            OutlinedTextField(cost, { cost = it.filter(Char::isDigit).take(9) }, modifier = Modifier.fillMaxWidth(), label = { Text("Costo por unidad · opcional") }, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number))
            OutlinedTextField(price, { price = it.filter(Char::isDigit); saveError = "" }, modifier = Modifier.fillMaxWidth(), label = { Text("Precio por unidad · CLP") }, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), shape = RoundedCornerShape(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                OutlinedTextField(stock, { stock = it.filter(Char::isDigit); saveError = "" }, label = { Text("Stock (unidades)") }, modifier = Modifier.weight(1f), singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), shape = RoundedCornerShape(10.dp))
                OutlinedTextField(minStock, { minStock = it.filter(Char::isDigit); saveError = "" }, label = { Text("Avisar bajo") }, modifier = Modifier.weight(1f), singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), shape = RoundedCornerShape(10.dp))
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            Row(Modifier.fillMaxWidth().clickable { hasPack = !hasPack }.padding(vertical = 1.dp), verticalAlignment = Alignment.CenterVertically) {
                Checkbox(checked = hasPack, onCheckedChange = { hasPack = it }, colors = CheckboxDefaults.colors(checkedColor = MaterialTheme.colorScheme.primary))
                Column(Modifier.weight(1f)) { Text("También se vende en pack", fontWeight = FontWeight.SemiBold); Text("Actívalo solo si este producto tiene otro código de pack.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
            }
            if (hasPack) {
                Column(Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surfaceContainerLow, RoundedCornerShape(10.dp)).padding(11.dp), verticalArrangement = Arrangement.spacedBy(9.dp)) {
                    Text("PRESENTACIÓN PACK", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)
                    OutlinedTextField(packName, { packName = it }, modifier = Modifier.fillMaxWidth(), label = { Text("Nombre") }, placeholder = { Text("Pack de 6") }, singleLine = true, shape = RoundedCornerShape(9.dp))
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        OutlinedTextField(packBarcode, { packBarcode = it; saveError = "" }, modifier = Modifier.weight(1f), label = { Text("Código del pack") }, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), shape = RoundedCornerShape(9.dp))
                        IconButton(onClick = { onScan(true) { packBarcode = it; saveError = "" } }, modifier = Modifier.size(46.dp)) { GygGlyph("scan", MaterialTheme.colorScheme.primary, 20.dp) }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(packUnits, { packUnits = it.filter(Char::isDigit); saveError = "" }, modifier = Modifier.weight(0.8f), label = { Text("Unidades") }, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), shape = RoundedCornerShape(9.dp))
                        OutlinedTextField(packPrice, { packPrice = it.filter(Char::isDigit); saveError = "" }, modifier = Modifier.weight(1.2f), label = { Text("Precio pack · CLP") }, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), shape = RoundedCornerShape(9.dp))
                    }
                    Text("Al vender un pack, se descontarán sus unidades del stock compartido.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            if (saveError.isNotBlank()) Text(saveError, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
        } },
        confirmButton = { Button(enabled = !saving, onClick = {
            saveError = ""
            val basePrice = price.toLongOrNull() ?: 0L
            val units = packUnits.toLongOrNull() ?: 0L
            val packValue = packPrice.toLongOrNull() ?: 0L
            if (name.isBlank()) saveError = "Escribe el nombre del producto."
            else if ((stock.toLongOrNull() ?: -1L) !in 0L..10000000L || (minStock.toLongOrNull() ?: -1L) !in 0L..10000000L) saveError = "Ingresa stock y mínimo entre 0 y 10.000.000."
            else if ((cost.toLongOrNull() ?: 0L) > 100000000L) saveError = "Revisa el costo."
            else if (basePrice > 100000000L || (hasPack && (units > 1000L || packValue > 100000000L))) saveError = "Máximo 1.000 unidades por pack y $100.000.000 por precio."
            else if (basePrice <= 0) saveError = "Ingresa el precio por unidad."
            else if (hasPack && (packName.isBlank() || packBarcode.isBlank() || units <= 1 || packValue <= 0)) saveError = "Completa el código, nombre, unidades y precio del pack."
            else {
                saving = true
                val presentations = if (hasPack) listOf(ProductPresentation(packName.trim(), packBarcode.trim(), packValue, units)) else emptyList()
                onSave(product.copy(cost = cost.toLongOrNull(), name = name.trim(), barcode = barcode.trim(), price = basePrice, stock = stock.toLongOrNull() ?: 0L, minStock = minStock.toLongOrNull() ?: 0L, presentations = presentations)) { message -> saving = false; saveError = message.orEmpty() }
            }
        }, shape = RoundedCornerShape(9.dp), colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary)) { Text(if (saving) "Guardando…" else "Guardar producto", fontWeight = FontWeight.SemiBold) } },
        dismissButton = { TextButton(enabled = !saving, onClick = onDismiss) { Text("Cancelar") } }
    )
}

@Composable
private fun ChangeDialog(total: Long, dismiss: () -> Unit, confirm: (Long) -> Unit) {
    var cash by remember(total) { mutableStateOf("") }
    val received = cash.toLongOrNull() ?: 0L
    val change = received - total
    AlertDialog(
        onDismissRequest = dismiss,
        title = { Text("Cobrar " + clp(total), fontWeight = FontWeight.Bold) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(cash, { cash = it.filter(Char::isDigit).take(10) },
                    label = { Text("Efectivo recibido") }, singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.fillMaxWidth())
                val options = listOf(1000L, 2000L, 5000L, 10000L, 20000L)
                    .map { (total / it + 1) * it }.distinct().take(3)
                (listOf(total) + options).chunked(2).forEach { pair ->
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        pair.forEach { value ->
                            OutlinedButton(onClick = { cash = value.toString() }, modifier = Modifier.weight(1f),
                                contentPadding = PaddingValues(4.dp)) {
                                Text(if (value == total) "Exacto" else clp(value))
                            }
                        }
                    }
                }
                if (cash.isNotBlank()) {
                    Surface(color = if (change < 0) MaterialTheme.colorScheme.errorContainer else MaterialTheme.colorScheme.primaryContainer,
                        shape = RoundedCornerShape(12.dp)) {
                        Column(Modifier.fillMaxWidth().padding(14.dp)) {
                            Text(if (change < 0) "Falta por recibir" else "Vuelto a entregar")
                            Text(clp(kotlin.math.abs(change)), style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        },
        confirmButton = { Button(enabled = change >= 0, onClick = { confirm(change) }) { Text("Registrar venta") } },
        dismissButton = { TextButton(onClick = dismiss) { Text("Volver") } }
    )
}

@Composable
private fun PurchaseList(items: List<Product>, dismiss: () -> Unit) {
    val selected = remember { mutableStateMapOf<String, Boolean>() }
    var preview by remember { mutableStateOf(false) }
    val included = items.filter { selected[it.id] != false }
    AlertDialog(onDismissRequest = dismiss,
        title = { Text("Lista de compras") },
        text = {
            Column {
                Text("Selecciona qué llevar al proveedor. Las cantidades se expresan en unidades.", style = MaterialTheme.typography.bodyMedium)
                LazyColumn(Modifier.heightIn(max = 300.dp)) {
                    items(if (preview) included else items, key = { it.id }) { product ->
                        val checked = selected[product.id] != false
                        Row(Modifier.fillMaxWidth().clickable { if (!preview) selected[product.id] = !checked }.padding(vertical = 9.dp),
                            verticalAlignment = Alignment.CenterVertically) {
                            Checkbox(checked, null)
                            Column(Modifier.padding(start = 10.dp)) {
                                Text(product.name, fontWeight = FontWeight.Bold)
                                Text("Quedan ${product.stock} · Mínimo ${product.minStock}", style = MaterialTheme.typography.bodySmall)
                            }
                        }
                        HorizontalDivider()
                    }
                }
            }
        },
        confirmButton = {
            Button(enabled = included.isNotEmpty(), onClick = {
                preview = !preview
            }) { Text(if (preview) "Editar" else "Ver selección (${included.size})") }
        },
        dismissButton = { TextButton(onClick = dismiss) { Text("Cerrar") } })
}

@Composable private fun SalesScreen(products: List<Product>, cart: Map<String, Pair<Product, Long>>, onQty: (Product, Long) -> Unit, onSearch: (String) -> Unit, query: String, onScan: () -> Unit, busy: Boolean, onConfirm: (Long?, String) -> Unit) {
    val filtered = searchProducts(products, query)
    val reserved = cart.values.groupBy { it.first.id }.mapValues { (_, rows) -> rows.sumOf { it.first.unitsPerSale * it.second } }
    val shortage = cart.values.firstOrNull { reserved.getValue(it.first.id) > it.first.stock }?.first
    val total = cart.values.sumOf { it.first.price * it.second }
    Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).padding(horizontal = 16.dp)) {
        Row(Modifier.fillMaxWidth().padding(top = 12.dp, bottom = 12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text("Venta", color = MaterialTheme.colorScheme.onSurface, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                Text("${products.count { it.stock > reserved.getOrDefault(it.id, 0L) }} disponibles", color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
            }
            FilledTonalButton(enabled = !busy, onClick = onScan, colors = ButtonDefaults.filledTonalButtonColors(containerColor = MaterialTheme.colorScheme.primary, contentColor = Color.White), shape = RoundedCornerShape(10.dp), contentPadding = PaddingValues(horizontal = 15.dp), modifier = Modifier.height(46.dp)) {
                GygGlyph("scan", Color.White, 18.dp); Spacer(Modifier.width(8.dp)); Text("Escanear", fontWeight = FontWeight.SemiBold)
            }
        }
        OutlinedTextField(query, onSearch, trailingIcon = { if (query.isNotEmpty()) TextButton(onClick = { onSearch("") }) { Text("Borrar") } }, modifier = Modifier.fillMaxWidth(), singleLine = true, shape = RoundedCornerShape(13.dp), leadingIcon = { Icon(Icons.Filled.Search, "Buscar", tint = MaterialTheme.colorScheme.onSurfaceVariant) }, label = { Text("Buscar producto") }, placeholder = { Text("Nombre o código de barras") }, colors = OutlinedTextFieldDefaults.colors(unfocusedContainerColor = MaterialTheme.colorScheme.surface, focusedContainerColor = MaterialTheme.colorScheme.surface, unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant))
        Row(Modifier.fillMaxWidth().padding(top = 13.dp, bottom = 5.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text("Productos", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurface)
            Text("${filtered.size} artículos", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(9.dp), contentPadding = PaddingValues(vertical = 4.dp)) {
            items(filtered, key = { it.id }) { p ->
                val available = (p.stock - reserved.getOrDefault(p.id, 0L)).coerceAtLeast(0L)
                Column {
                Row(Modifier.fillMaxWidth().padding(horizontal = 2.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(11.dp)) {
                    Box(Modifier.size(36.dp).background(MaterialTheme.colorScheme.surfaceContainer, RoundedCornerShape(8.dp)), contentAlignment = Alignment.Center) { GygGlyph("stock", MaterialTheme.colorScheme.primary, 18.dp) }
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(p.name, fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.titleSmall, maxLines = 1)
                        Text(when { p.stock == 0L -> "Agotado"; available == 0L -> "Todo en carrito"; else -> "$available disponibles" }, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Text(clp(p.price), fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)

                        TextButton(enabled = !busy && available >= 1, onClick = { onQty(p, 1) }, contentPadding = PaddingValues(horizontal = 7.dp, vertical = 0.dp), modifier = Modifier.height(32.dp)) { Text("+ Unidad", fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.labelMedium) }
                        p.presentations.firstOrNull()?.let { option ->
                            TextButton(enabled = !busy && available >= option.units, onClick = { onQty(p.copy(barcode = option.barcode, price = option.price, unitsPerSale = option.units, saleLabel = option.name), 1) }, contentPadding = PaddingValues(horizontal = 7.dp, vertical = 0.dp), modifier = Modifier.height(32.dp)) { Text("+ ${option.name} · ${clp(option.price)}", fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.labelMedium) }
                        }
                    }
                }
                if (p != filtered.lastOrNull()) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                }
            }
        }
        Card(Modifier.fillMaxWidth().padding(top = 7.dp), shape = RoundedCornerShape(13.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface), elevation = CardDefaults.cardElevation(defaultElevation = 0.dp), border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)) {
            Column(Modifier.fillMaxWidth().padding(horizontal = 15.dp, vertical = 11.dp)) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Box(Modifier.size(30.dp).background(MaterialTheme.colorScheme.primaryContainer, CircleShape), contentAlignment = Alignment.Center) { Icon(Icons.Filled.ShoppingCart, null, tint = MaterialTheme.colorScheme.onPrimaryContainer, modifier = Modifier.size(16.dp)) }
                        Text("Carrito", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                    }
                    Text(if (cart.values.sumOf { it.first.unitsPerSale * it.second } == 1L) "1 unidad" else "${cart.values.sumOf { it.first.unitsPerSale * it.second }} unidades", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                if (cart.isEmpty()) Text("Escanea un producto para empezar la venta", modifier = Modifier.padding(vertical = 9.dp), color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
                else Column(Modifier.heightIn(max = 144.dp).verticalScroll(rememberScrollState())) { cart.values.forEach { (p, qty) ->
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text("${qty} × ${p.name}${if (p.unitsPerSale > 1) " · ${p.saleLabel}" else ""}", Modifier.weight(1f), maxLines = 1, style = MaterialTheme.typography.bodySmall)
                        TextButton(enabled = !busy, onClick = { onQty(p, -1) }, contentPadding = PaddingValues(horizontal = 7.dp)) { Text("−", style = MaterialTheme.typography.titleLarge) }
                        Text("$qty", fontWeight = FontWeight.Bold)
                        TextButton(enabled = !busy && reserved.getValue(p.id) + p.unitsPerSale <= p.stock, onClick = { onQty(p, 1) }, contentPadding = PaddingValues(horizontal = 7.dp)) { Text("+", style = MaterialTheme.typography.titleLarge) }
                        Text(clp(p.price * qty), fontWeight = FontWeight.Bold, style = MaterialTheme.typography.bodyMedium)
                    }
                }
                }
                if (shortage != null) Text("Stock insuficiente para ${shortage.name}. Reduce la cantidad.", color = MaterialTheme.colorScheme.error)
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant, modifier = Modifier.padding(vertical = 6.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Column { Text("TOTAL A PAGAR", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurfaceVariant); Text(clp(total), fontWeight = FontWeight.ExtraBold, style = MaterialTheme.typography.headlineSmall, color = MaterialTheme.colorScheme.primary) }
                    Text("${cart.values.sumOf { it.first.unitsPerSale * it.second }} un.", color = MaterialTheme.colorScheme.onSecondaryContainer, modifier = Modifier.background(MaterialTheme.colorScheme.secondaryContainer, RoundedCornerShape(20.dp)).padding(horizontal = 12.dp, vertical = 7.dp), style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                }
            }
        }
        if (cart.size > 56) Text("Máximo 56 productos o formatos distintos por venta. Reduce el carrito para cobrar.", color = MaterialTheme.colorScheme.error)
        val ready = cart.size in 1..56 && shortage == null && !busy
        var calculator by remember(cart.toMap()) { mutableStateOf(false) }
        if (calculator && ready) ChangeDialog(total, { calculator = false }) { change ->
            calculator = false
            onConfirm(change, "Efectivo")
        }
        Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedButton(enabled = ready, onClick = { calculator = true }, modifier = Modifier.heightIn(min = 50.dp), shape = RoundedCornerShape(10.dp), contentPadding = PaddingValues(horizontal = 12.dp)) { Text("Vuelto") }
        var paying by remember(cart.toMap()) { mutableStateOf(false) }
        if (paying && ready) AlertDialog(
            onDismissRequest = { paying = false },
            title = { Text("Cobrar " + clp(total)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Selecciona el pago recibido para registrar la venta.")
                    listOf("Efectivo", "Tarjeta", "Transferencia").forEach { payment ->
                        Button(modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp), onClick = {
                            paying = false
                            onConfirm(null, payment)
                        }) { Text(payment) }
                    }
                    TextButton(onClick = { paying = false; calculator = true }) { Text("Calcular vuelto") }
                }
            }, confirmButton = { TextButton(onClick = { paying = false }) { Text("Volver") } })
        Button(onClick = { paying = true }, enabled = ready, modifier = Modifier.weight(1f).heightIn(min = 50.dp), shape = RoundedCornerShape(10.dp), colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary)) { Text(if (busy) "Guardando venta…" else "Cobrar", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold) }
        }
    }
}

@Composable private fun MonthlyReportScreen(
    month: YearMonth,
    sales: List<Sale>,
    loading: Boolean,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
) {
    val total = sales.sumOf { it.total }
    val monthLabel = month.atDay(1).format(DateTimeFormatter.ofPattern("MMMM yyyy", Locale("es", "CL")))
        .replaceFirstChar { it.uppercase(Locale("es", "CL")) }
    val daily = sales.groupBy { it.dayKey }.entries.sortedByDescending { it.key }
    val bestSellers = sales.flatMap { it.lines }
        .groupBy { it.name }
        .mapValues { (_, lines) -> lines.sumOf { it.quantity } }
        .entries.sortedByDescending { it.value }.take(5)

    Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).padding(horizontal = 16.dp)) {
        Row(Modifier.fillMaxWidth().padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
            TextButton(onClick = onPrevious) { Text("‹ Anterior") }
            Text(monthLabel, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            TextButton(onClick = onNext) { Text("Siguiente ›") }
        }
        if (loading) {
            Box(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
        } else if (sales.isEmpty()) {
            EmptyState("Mes sin ventas", "No hay ventas registradas en $monthLabel.")
        } else {
            Row(Modifier.fillMaxWidth().padding(bottom = 14.dp).background(MaterialTheme.colorScheme.surface, RoundedCornerShape(10.dp)).padding(horizontal = 14.dp, vertical = 12.dp), horizontalArrangement = Arrangement.spacedBy(20.dp)) {
                Column(Modifier.weight(1f)) {
                    Text("Total vendido", color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.labelMedium)
                    Text(clp(total), color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                }
                Column(Modifier.weight(0.7f)) {
                    Text("Transacciones", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(sales.size.toString(), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
                }
            }
            val lines = sales.flatMap { it.lines }
            val known = lines.filter { it.cost != null }
            val margin = known.sumOf { it.total - it.stockUnits * requireNotNull(it.cost) }
            Text(if (known.isEmpty()) "Agrega costos para conocer el margen" else "Margen bruto estimado " + clp(margin), fontWeight = FontWeight.Bold)
            if (known.size < lines.size) Text("Se excluyen ${lines.size - known.size} líneas sin costo.", style = MaterialTheme.typography.bodySmall)
            Text("Resumen por día", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(bottom = 6.dp))
            LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(7.dp), contentPadding = PaddingValues(bottom = 18.dp)) {
                items(daily, key = { it.key }) { (day, dayEntries) ->
                    Column(Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surface, RoundedCornerShape(8.dp))) {
                        Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 11.dp), verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(formatDay(day), fontWeight = FontWeight.Medium)
                                Text("${dayEntries.size} ${if (dayEntries.size == 1) "venta" else "ventas"}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            Text(clp(dayEntries.sumOf { it.total }), fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                        }
                        if (day != daily.lastOrNull()?.key) HorizontalDivider(Modifier.padding(horizontal = 12.dp), color = MaterialTheme.colorScheme.outlineVariant)
                    }
                }
                item {
                    Text("Productos más vendidos", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 8.dp, bottom = 2.dp))
                    Card(Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(horizontal = 14.dp, vertical = 6.dp)) {
                            bestSellers.forEachIndexed { index, (name, quantity) ->
                                Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                                    Text("${index + 1}. $name", Modifier.weight(1f), maxLines = 2)
                                    Text("$quantity un.", color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.SemiBold)
                                }
                                if (index < bestSellers.lastIndex) HorizontalDivider(color = MaterialTheme.colorScheme.surfaceVariant)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable private fun ExpensesScreen(products: List<Product>, vendors: List<Supplier>,
    expenses: List<Expense>, month: YearMonth, onMonthChange: (YearMonth) -> Unit,
    onAddManual: () -> Unit, onScanInvoice: () -> Unit
) {
    val total = expenses.sumOf { it.amount }
    val monthLabel = month.atDay(1).format(DateTimeFormatter.ofPattern("MMMM yyyy", Locale("es", "CL"))).replaceFirstChar { it.uppercase(Locale("es", "CL")) }
    Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).padding(horizontal = 16.dp)) {
        Row(Modifier.fillMaxWidth().padding(top = 11.dp, bottom = 12.dp), verticalAlignment = Alignment.Bottom) {
            Column(Modifier.weight(1f)) {
                Text("Gastos", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                Text("Salidas de caja · ${expenses.size} registros", color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
            }
            Column(horizontalAlignment = Alignment.End) {
                Text("TOTAL DEL MES", color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.SemiBold)
                Text(clp(total), color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            }
        }
        Row(Modifier.fillMaxWidth().padding(bottom = 12.dp), horizontalArrangement = Arrangement.spacedBy(9.dp)) {
            Button(onClick = onScanInvoice, modifier = Modifier.weight(1f).height(46.dp), shape = RoundedCornerShape(9.dp), colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary, contentColor = Color.White)) { GygGlyph("scan", Color.White, 18.dp); Spacer(Modifier.width(7.dp)); Text("Leer factura", fontWeight = FontWeight.SemiBold) }
            OutlinedButton(onClick = onAddManual, modifier = Modifier.weight(1f).height(46.dp), shape = RoundedCornerShape(9.dp), border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outline)) { Icon(Icons.Filled.Add, null, modifier = Modifier.size(18.dp)); Spacer(Modifier.width(5.dp)); Text("Añadir gasto", fontWeight = FontWeight.SemiBold) }
        }
        Row(Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surface, RoundedCornerShape(9.dp)).padding(start = 12.dp, end = 4.dp, top = 3.dp, bottom = 3.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
            Text(monthLabel, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
            Row { TextButton(onClick = { onMonthChange(month.minusMonths(1)) }) { Text("‹") }; TextButton(onClick = { if (month < YearMonth.now(ZoneId.of("America/Santiago"))) onMonthChange(month.plusMonths(1)) }) { Text("›") } }
        }
        if (expenses.isEmpty()) {
            Column(Modifier.fillMaxWidth().padding(top = 42.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(7.dp)) {
                GygGlyph("receipt", MaterialTheme.colorScheme.onSurfaceVariant, 24.dp)
                Text("Sin gastos este mes", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                Text("Los gastos que registres aparecerán aquí.", color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
            }
        } else LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp), contentPadding = PaddingValues(bottom = 20.dp)) {
            items(expenses, key = { it.id }) { expense ->
                Column {
                    Row(Modifier.fillMaxWidth().padding(vertical = 11.dp, horizontal = 2.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(11.dp)) {
                        Box(Modifier.size(34.dp).background(MaterialTheme.colorScheme.surfaceContainer, RoundedCornerShape(8.dp)), contentAlignment = Alignment.Center) { GygGlyph(if (expense.source.contains("OCR")) "receipt" else "sale", MaterialTheme.colorScheme.primary, 18.dp) }
                        Column(Modifier.weight(1f)) { Text(expense.description, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, maxLines = 2); Text("${expense.category} · ${formatDay(expense.dayKey)}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                        Text(clp(expense.amount), fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurface, style = MaterialTheme.typography.titleSmall)
                    }
                    if (expense.fromTill) Text("Descontado de caja", color = MaterialTheme.colorScheme.primary)
                    if (expense.supplier.isNotBlank()) {
                        val name = vendors.find { it.id == expense.supplier }?.name ?: "Proveedor"
                        Text(name + if (expense.folio.isBlank()) "" else " · Folio " + expense.folio, style = MaterialTheme.typography.bodySmall)
                    }
                    expense.received.forEach { (id, qty) ->
                        Text("+$qty un. · " + (products.find { it.id == id }?.name ?: "Producto retirado"), style = MaterialTheme.typography.bodySmall)
                    }
                    if (expense != expenses.lastOrNull()) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                }
            }
        }
    }
}

@Composable private fun ExpenseEditorDialog(products: List<Product>, vendors: List<Supplier>, manage: () -> Unit, scan: ((String) -> Unit) -> Unit,
    initialDescription: String, initialAmount: String, source: String, ocrNote: String, receiptText: String, retry: () -> Unit,
    onDismiss: () -> Unit, onSave: (String, Long, String, String, Delivery, (String?) -> Unit) -> Unit
) {
    var description by remember(initialDescription, source) { mutableStateOf(initialDescription) }
    var amount by remember(initialAmount, source) { mutableStateOf(initialAmount) }
    var category by remember(source) { mutableStateOf("Compras") }
    var expanded by remember { mutableStateOf(false) }
    var saving by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf("") }
    var fromTill by remember { mutableStateOf(false) }
    var vendor by remember { mutableStateOf<Supplier?>(null) }
    var picking by remember { mutableStateOf(false) }
    var folio by remember { mutableStateOf("") }
    var receive by remember { mutableStateOf(false) }
    var search by remember { mutableStateOf("") }
    val quantities = remember { mutableStateMapOf<String, String>() }
    val formats = remember { mutableStateMapOf<String, Product>() }
    fun include(item: Product) {
        val key = cartKey(item)
        val count = quantities[key]?.toLongOrNull() ?: 0L
        if (count >= 10000000L || (key !in formats && formats.values.map { it.id }.distinct().size >= 50 && formats.values.none { it.id == item.id })) {
            error = "Revisa la cantidad. Máximo 50 productos distintos por recepción."
            return
        }
        formats.putIfAbsent(key, item)
        quantities[key] = (count + 1L).toString()
        search = ""
        error = ""
    }
    val received = formats.values.groupBy { it.id }.mapValues { (_, entries) ->
        entries.sumOf { (quantities[cartKey(it)]?.toLongOrNull() ?: 0L) * it.unitsPerSale }
    }
    val categories = listOf("Compras", "Servicios", "Transporte", "Mantención", "Otros")
    AlertDialog(
        onDismissRequest = { if (!saving) onDismiss() },
        title = { Column { Text(if (source.contains("OCR")) "Revisar factura" else "Registrar gasto", fontWeight = FontWeight.Bold); Text(if (source.contains("OCR")) "Confirma los datos antes de guardar." else "Salida de dinero desde la caja.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) } },
        text = { Column(Modifier.heightIn(max = 460.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            if (ocrNote.isNotBlank()) Text(ocrNote, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSecondaryContainer, modifier = Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.secondaryContainer, RoundedCornerShape(12.dp)).padding(11.dp))
            if (source.contains("OCR")) {
                var preview by remember { mutableStateOf(false) }
                Row {
                    TextButton(enabled = !saving, onClick = retry) { Text("Repetir foto") }
                    if (receiptText.isNotBlank()) TextButton(onClick = { preview = !preview }) { Text(if (preview) "Ocultar texto" else "Ver texto") }
                }
                if (preview) androidx.compose.foundation.text.selection.SelectionContainer { Text(receiptText, style = MaterialTheme.typography.bodySmall) }
            }
            OutlinedTextField(description, { description = it; error = "" }, modifier = Modifier.fillMaxWidth(), label = { Text("Detalle o proveedor") }, singleLine = true, shape = RoundedCornerShape(14.dp))
            OutlinedTextField(amount, { amount = it.filter(Char::isDigit); error = "" }, modifier = Modifier.fillMaxWidth(), label = { Text("Monto en pesos (CLP)") }, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), shape = RoundedCornerShape(14.dp))
            Box {
                OutlinedButton(onClick = { expanded = true }, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(14.dp)) { Text("Categoría: $category     ▾") }
                DropdownMenu(expanded, { expanded = false }) { categories.forEach { item -> DropdownMenuItem(text = { Text(item) }, onClick = { category = item; expanded = false }) } }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Checkbox(fromTill, { fromTill = it })
                Text("Pagado con efectivo de caja")
            }
            if (category == "Compras") {
                Box {
                    OutlinedButton(onClick = { picking = true }) { Text(vendor?.name ?: "Elegir proveedor") }
                    DropdownMenu(picking, { picking = false }) {
                        DropdownMenuItem(text = { Text("Sin proveedor") }, onClick = { vendor = null; folio = ""; picking = false })
                        vendors.forEach { v ->
                            DropdownMenuItem(text = { Text(v.name) }, onClick = {
                                vendor = v
                                if (description.isBlank()) description = v.name
                                picking = false
                            })
                        }
                        DropdownMenuItem(text = { Text("Administrar proveedores") }, onClick = { picking = false; manage() })
                    }
                }
                if (vendor != null) OutlinedTextField(folio, { folio = it.take(32) }, label = { Text("Folio de factura") }, singleLine = true)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(receive, { receive = it })
                    Text("Sumar mercadería al inventario")
                }
                if (receive) {
                    OutlinedButton(enabled = !saving, modifier = Modifier.fillMaxWidth(), onClick = {
                        scan { code ->
                            val item = products.firstNotNullOfOrNull { if (it.active) it.optionForBarcode(code) else null }
                            if (item == null) error = "Código sin producto activo. Revisa el inventario." else include(item)
                        }
                    }) { Text("Escanear unidad o pack") }
                    OutlinedTextField(search, { search = it }, label = { Text("Nombre o código") }, singleLine = true)
                    if (search.isNotBlank()) searchProducts(products.filter { it.active }, search).take(5).forEach { item ->
                        Text(item.name, fontWeight = FontWeight.SemiBold)
                        Row(Modifier.horizontalScroll(rememberScrollState())) {
                            TextButton(onClick = { include(item) }) { Text("+ Unidad") }
                            item.presentations.forEach { pack ->
                                TextButton(onClick = { item.optionForBarcode(pack.barcode)?.let { include(it) } }) {
                                    Text("+ ${pack.name} × ${pack.units}")
                                }
                            }
                        }
                    }
                    if (received.isNotEmpty()) Text("Ingreso total · ${received.values.sum()} unidades", fontWeight = FontWeight.Bold)
                    received.forEach { (id, units) ->
                        val current = products.find { it.id == id }
                        HorizontalDivider()
                        Text(current?.name ?: "Producto retirado", fontWeight = FontWeight.Bold)
                        formats.values.filter { it.id == id }.forEach { item ->
                            val key = cartKey(item)
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                OutlinedTextField(quantities[key].orEmpty(), { quantities[key] = it.filter(Char::isDigit).take(8); error = "" },
                                    modifier = Modifier.weight(1f), label = { Text(if (item.unitsPerSale == 1L) "Unidades" else "${item.saleLabel} × ${item.unitsPerSale}") },
                                    singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number))
                                TextButton(onClick = { quantities.remove(key); formats.remove(key) }) { Text("Quitar") }
                            }
                        }
                        if (current != null) Text("Stock  ${current.stock} + $units = ${current.stock + units}", color = MaterialTheme.colorScheme.primary)
                    }
                }
            }
            if (error.isNotBlank()) Text(error, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
        } },
        confirmButton = { Button(enabled = !saving, onClick = { val value = amount.toLongOrNull(); if (description.isBlank()) error = "Escribe el detalle del gasto." else if (value == null || value <= 0) error = "Ingresa un monto mayor que cero." else if (value > 1000000000L || description.length > 200) error = "Revisa monto y detalle."
        else if (category == "Compras" && receive && (quantities.isEmpty() || received.values.any { it > 10000000L } || quantities.values.any { (it.toLongOrNull() ?: 0L) !in 1L..10000000L })) error = "Agrega productos y cantidades válidas."
        else { saving = true
            val delivery = if (category == "Compras") Delivery(vendor, folio, if (receive) received else emptyMap(), fromTill, if (receive) formats.values.toList() else emptyList()) else Delivery(null,"",emptyMap(), fromTill)
            onSave(description, value, category, source, delivery) { message -> saving = false; error = message.orEmpty() } } }, shape = RoundedCornerShape(13.dp), colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.secondary, contentColor = MaterialTheme.colorScheme.onSecondary)) { Text(if (saving) "Guardando…" else "Guardar gasto", fontWeight = FontWeight.Bold) } },
        dismissButton = { TextButton(enabled = !saving, onClick = onDismiss) { Text("Cancelar") } }
    )
}

@Composable
private fun CashBalance(day: String, sales: List<Sale>, dismiss: () -> Unit) {
    val context = LocalContext.current
    var opening by remember(day) { mutableStateOf("") }
    var removed by remember(day) { mutableStateOf("") }
    var counted by remember(day) { mutableStateOf("") }
    var extra by remember(day) { mutableStateOf("") }
    val byMethod = sales.groupBy { it.payment }.mapValues { entry -> entry.value.sumOf { it.total } }
    val cash = byMethod["Efectivo"] ?: 0L
    val unknown = byMethod["Sin clasificar"] ?: 0L
    val repo = remember { StoreRepository() }
    var outflow by remember(day) { mutableStateOf<Long?>(null) }
    DisposableEffect(day) {
        val reg = repo.observeTill(day) { outflow = it }
        onDispose { reg.remove() }
    }
    val expected = cash - (outflow ?: 0L) + (opening.toLongOrNull() ?: 0L) + (extra.toLongOrNull() ?: 0L) - (removed.toLongOrNull() ?: 0L)
    val delta = (counted.toLongOrNull() ?: 0L) - expected
    val result = when {
        delta == 0L -> "Caja cuadrada"
        delta < 0 -> "Faltan " + clp(-delta)
        else -> "Sobran " + clp(delta)
    }
    val summary = listOf("Efectivo", "Tarjeta", "Transferencia", "Sin clasificar").associateWith { byMethod[it] ?: 0L }
    val complete = counted.isNotEmpty() && opening.isNotEmpty() && unknown == 0L && outflow != null
    val scope = rememberCoroutineScope()
    var saving by remember { mutableStateOf(false) }
    var previous by remember(day) { mutableStateOf("") }
    var message by remember { mutableStateOf("") }
    var viewing by remember { mutableStateOf(false) }
    LaunchedEffect(day) {
        try { previous = repo.latestClose(day) } catch (_: Exception) { message = "No se pudo consultar el cierre anterior." }
    }
    if (viewing) {
        AlertDialog(onDismissRequest = { viewing = false }, title = { Text("Último cierre guardado") },
            text = { Text(previous, Modifier.verticalScroll(rememberScrollState())) },
            confirmButton = { TextButton(onClick = { viewing = false }) { Text("Volver") } })
        return
    }
    AlertDialog(onDismissRequest = { if (!saving) dismiss() }, title = { Text("Caja · " + formatDay(day)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                if (previous.isNotEmpty()) TextButton(onClick = { viewing = true }) { Text("Ver último cierre en la nube") }
                if (message.isNotBlank()) Text(message)
                summary.forEach { (key, value) ->
                    if (key != "Sin clasificar" || value > 0) Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(key); Text(clp(value), fontWeight = FontWeight.Bold)
                    }
                }
                HorizontalDivider()
                if (unknown > 0L) Text("Hay ventas sin medio de pago. La cuadratura queda pendiente.", color = MaterialTheme.colorScheme.error)
                Text(outflow?.let { "Gastos ya descontados " + clp(it) + ". Ingresa solo retiros adicionales." } ?: "Consultando gastos de caja…", style = MaterialTheme.typography.bodySmall)
                @Composable fun field(label: String, value: String, set: (String) -> Unit) {
                    OutlinedTextField(value, { set(it.filter(Char::isDigit).take(11)) }, singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        label = { Text(label) }, modifier = Modifier.fillMaxWidth())
                }
                field("Fondo inicial", opening) { opening = it }
                field("Otras entradas", extra) { extra = it }
                field("Salidas y retiros", removed) { removed = it }
                field("Efectivo contado", counted) { counted = it }
                if (opening.isNotEmpty() && unknown == 0L && outflow != null) {
                    Text("Esperado " + clp(expected))
                    if (complete) Text(result, style = MaterialTheme.typography.titleLarge, color = if (delta == 0L) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error)
                }
            }
        }, confirmButton = {
            Button(enabled = complete && !saving, onClick = {
                val report = buildString {
                    appendLine("Ventas GYG · Cuadratura del $day")
                    appendLine("Ventas registradas: ${sales.size} · ${clp(sales.sumOf { it.total })}")
                    summary.forEach { (key, value) -> appendLine("$key  ${clp(value)}") }
                    appendLine("Fondo inicial  $opening CLP")
                    appendLine("Otras entradas  ${extra.ifEmpty { "0" }} CLP")
                    appendLine("Gastos de caja  $outflow CLP")
                    appendLine("Otros retiros  ${removed.ifEmpty { "0" }} CLP")
                    appendLine("Esperado  ${clp(expected)}")
                    appendLine("Contado  $counted CLP")
                    appendLine(result)
                }
                saving = true
                scope.launch {
                    try {
                        repo.saveClose(day, report)
                        previous = report
                        viewing = true
                        message = "Cierre guardado en la nube."
                    } catch (_: Exception) { message = "No se confirmó el cierre. Revisa tu conexión." }
                    finally { saving = false }
                }
            }) { Text(if (saving) "Guardando…" else "Guardar en nube") }
        }, dismissButton = { TextButton(enabled = !saving, onClick = dismiss) { Text("Volver") } })
}

@Composable private fun HistoryScreen(day: String, sales: List<Sale>, synced: Boolean, onChangeDay: (String) -> Unit, onPick: () -> Unit, onEditSale: (Sale) -> Unit, onDeleteSale: (Sale) -> Unit) {
    val dayTotal = sales.sumOf { it.total }
    Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).padding(horizontal = 16.dp)) {
        Row(Modifier.fillMaxWidth().padding(top = 13.dp, bottom = 13.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) { Text("Historial", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold); Text(formatDay(day), color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall, maxLines = 1) }
            OutlinedButton(onClick = onPick, shape = RoundedCornerShape(9.dp), border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outline)) { Text("Cambiar día", fontWeight = FontWeight.SemiBold) }
        }
        Row(Modifier.fillMaxWidth().padding(bottom = 15.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            SummaryCard("Total vendido", clp(dayTotal), Modifier.weight(1.25f)); SummaryCard("Ventas", sales.size.toString(), Modifier.weight(0.75f))
        }
        var closing by remember(day) { mutableStateOf(false) }
        OutlinedButton(enabled = synced, onClick = { closing = true }, modifier = Modifier.fillMaxWidth()) { Text(if (synced) "Cuadrar caja del día" else "Esperando datos de caja…") }
        if (closing && synced) CashBalance(day, sales) { closing = false }
        Row(Modifier.fillMaxWidth().padding(bottom = 4.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) { Text("Ventas del día", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold); Text("${sales.size} registros", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant) }
        if (sales.isEmpty()) EmptyState("Sin ventas", "No hay ventas registradas para esta fecha.") else LazyColumn(verticalArrangement = Arrangement.spacedBy(1.dp), contentPadding = PaddingValues(top = 4.dp)) {
            items(sales, key = { it.id }) { sale ->
                var expanded by remember { mutableStateOf(false) }
                Column(Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surface, RoundedCornerShape(8.dp))) {
                    Column(Modifier.fillMaxWidth().clickable { expanded = !expanded }.padding(horizontal = 11.dp, vertical = 12.dp)) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(11.dp), verticalAlignment = Alignment.CenterVertically) {
                            Box(Modifier.size(34.dp).background(MaterialTheme.colorScheme.primaryContainer, RoundedCornerShape(8.dp)), contentAlignment = Alignment.Center) { Text("$", color = MaterialTheme.colorScheme.onPrimaryContainer, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleSmall) }
                            Column(Modifier.weight(1f)) { Text(if (sale.createdAtMillis > 0) java.text.SimpleDateFormat("HH:mm", Locale("es", "CL")).format(java.util.Date(sale.createdAtMillis)) else "Guardando…", fontWeight = FontWeight.Bold); Text("${sale.payment} · ${sale.lines.sumOf { it.stockUnits }} un.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                            Column(horizontalAlignment = Alignment.End) { Text(clp(sale.total), fontWeight = FontWeight.ExtraBold, color = MaterialTheme.colorScheme.primary); Text(if (expanded) "Ocultar" else "Ver detalle", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                        }
                        if (expanded) {
                            HorizontalDivider(Modifier.padding(vertical = 9.dp), color = MaterialTheme.colorScheme.outlineVariant)
                            sale.lines.forEach { Text("${it.quantity} × ${it.name} — ${clp(it.total)}", modifier = Modifier.padding(top = 4.dp), style = MaterialTheme.typography.bodySmall) }
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                                TextButton(onClick = { onEditSale(sale) }) { Text("Editar venta") }
                                TextButton(onClick = { onDeleteSale(sale) }) { Text("Anular venta", color = MaterialTheme.colorScheme.error) }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable private fun GygGlyph(kind: String, color: Color, size: androidx.compose.ui.unit.Dp) {
    Canvas(Modifier.size(size)) {
        val s = this.size.width / 24f
        val stroke = 1.8f * s
        fun line(x1: Float, y1: Float, x2: Float, y2: Float) = drawLine(color, androidx.compose.ui.geometry.Offset(x1 * s, y1 * s), androidx.compose.ui.geometry.Offset(x2 * s, y2 * s), strokeWidth = stroke, cap = androidx.compose.ui.graphics.StrokeCap.Round)
        when (kind) {
            "stock" -> {
                drawRoundRect(color, androidx.compose.ui.geometry.Offset(3*s, 4*s), androidx.compose.ui.geometry.Size(18*s, 16*s), androidx.compose.ui.geometry.CornerRadius(2*s), style = androidx.compose.ui.graphics.drawscope.Stroke(stroke))
                line(3f, 9f, 21f, 9f); line(12f, 9f, 12f, 20f); line(7f, 4f, 7f, 9f); line(17f, 4f, 17f, 9f)
            }
            "sale" -> {
                line(3f, 5f, 6f, 5f); line(6f, 5f, 8f, 16f); line(8f, 16f, 19f, 16f); line(19f, 16f, 21f, 8f); line(7f, 8f, 21f, 8f)
                drawCircle(color, 1.35f*s, androidx.compose.ui.geometry.Offset(10*s, 20*s)); drawCircle(color, 1.35f*s, androidx.compose.ui.geometry.Offset(18*s, 20*s))
            }
            "history" -> {
                drawCircle(color, 9*s, androidx.compose.ui.geometry.Offset(12*s, 12*s), style = androidx.compose.ui.graphics.drawscope.Stroke(stroke))
                line(12f, 6f, 12f, 12f); line(12f, 12f, 17f, 14f); line(3f, 5f, 3f, 10f); line(3f, 5f, 8f, 5f)
            }
            "scan" -> {
                line(4f, 9f, 4f, 4f); line(4f, 4f, 9f, 4f); line(15f, 4f, 20f, 4f); line(20f, 4f, 20f, 9f)
                line(4f, 15f, 4f, 20f); line(4f, 20f, 9f, 20f); line(15f, 20f, 20f, 20f); line(20f, 20f, 20f, 15f)
                line(9f, 8f, 9f, 16f); line(12f, 7f, 12f, 17f); line(15f, 9f, 15f, 15f)
            }
            else -> {
                drawRoundRect(color, androidx.compose.ui.geometry.Offset(5*s, 2*s), androidx.compose.ui.geometry.Size(14*s, 20*s), androidx.compose.ui.geometry.CornerRadius(2*s), style = androidx.compose.ui.graphics.drawscope.Stroke(stroke))
                line(8f, 8f, 16f, 8f); line(8f, 12f, 16f, 12f); line(8f, 16f, 14f, 16f)
            }
        }
    }
}

@Composable private fun SummaryCard(title: String, value: String, modifier: Modifier = Modifier) { Card(modifier, shape = RoundedCornerShape(10.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface), elevation = CardDefaults.cardElevation(defaultElevation = 0.dp), border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)) { Column(Modifier.padding(13.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) { Text(title, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Medium, color = MaterialTheme.colorScheme.onSurfaceVariant); Text(value, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary, maxLines = 1) } } }
@Composable private fun EmptyState(title: String, detail: String) { Column(Modifier.fillMaxWidth().padding(28.dp), horizontalAlignment = Alignment.CenterHorizontally) { Text(title, style = MaterialTheme.typography.titleMedium); Text(detail, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) } }
private fun cartKey(product: Product): String = "${product.id}|${product.barcode}"

private fun formatDay(day: String): String = try { LocalDate.parse(day).format(DateTimeFormatter.ofPattern("EEEE d 'de' MMMM yyyy", Locale("es", "CL")).withLocale(Locale("es", "CL"))).replaceFirstChar { it.uppercase(Locale("es", "CL")) } } catch (_: Exception) { day }
private fun pickDate(context: android.content.Context, key: String, onSelected: (String) -> Unit, repo: StoreRepository) { val d = repo.parseDay(key); DatePickerDialog(context, { _, y, m, day -> onSelected(repo.dateKey(LocalDate.of(y, m + 1, day))) }, d.year, d.monthValue - 1, d.dayOfMonth).show() }

@Composable private fun VendorDirectory(vendors: List<Supplier>, repo: StoreRepository, dismiss: () -> Unit) {
    var original by remember { mutableStateOf<Supplier?>(null) }
    var edit by remember { mutableStateOf(Supplier("", "", "")) }
    var message by remember { mutableStateOf("") }
    var saving by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    AlertDialog(onDismissRequest = { if (!saving) dismiss() }, title = { Text("Proveedores") }, text = {
        Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(edit.name, { edit = edit.copy(name = it.take(100)) }, label = { Text("Nombre") }, singleLine = true)
            OutlinedTextField(edit.phone, { edit = edit.copy(phone = it.take(30)) }, label = { Text("Teléfono opcional") }, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone))
            if (message.isNotBlank()) Text(message)
            if (edit.id.isNotBlank()) TextButton(onClick = { edit = Supplier("", "", "") }) { Text("Nuevo proveedor") }
            vendors.forEach { v ->
                HorizontalDivider()
                Column(Modifier.fillMaxWidth().clickable(enabled = !saving) { original = v; edit = v; message = "" }.padding(vertical = 8.dp)) {
                    Text(v.name, fontWeight = FontWeight.Bold)
                    Text(v.phone.ifBlank { "Editar contacto" })
                }
            }
        }
    }, confirmButton = {
        Button(enabled = !saving && edit.name.isNotBlank(), onClick = {
            val draft = edit
            saving = true
            scope.launch {
                try {
                    require(vendors.none { it.id != draft.id && it.name.equals(draft.name.trim(), true) }) { "Ese proveedor ya existe." }
                    repo.saveSupplier(draft, original)
                    edit = Supplier("", "", "")
                    message = "Guardado en la nube."
                } catch (e: Exception) { message = e.message.orEmpty() } finally { saving = false }
            }
        }) { Text("Guardar") }
    }, dismissButton = { TextButton(enabled = !saving, onClick = dismiss) { Text("Volver") } })
}
