package com.gyg.ventas

import android.app.DatePickerDialog
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.enableEdgeToEdge
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.Image
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.TextStyle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.google.firebase.auth.FirebaseAuth
import com.gyg.ventas.data.Product
import com.gyg.ventas.data.Supplier
import com.gyg.ventas.data.Delivery
import com.gyg.ventas.data.ProductPresentation
import com.gyg.ventas.data.Sale
import com.gyg.ventas.data.Expense
import com.gyg.ventas.data.StoreRepository
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import java.text.NumberFormat
import java.time.LocalDate
import java.time.YearMonth
import java.time.Instant
import java.time.format.DateTimeFormatter
import java.util.Locale

private val money = NumberFormat.getCurrencyInstance(Locale.forLanguageTag("es-CL")).apply { maximumFractionDigits = 0 }
internal fun clp(value: Long) = money.format(value)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(statusBarStyle = SystemBarStyle.light(android.graphics.Color.TRANSPARENT, android.graphics.Color.BLACK))
        if (!BuildConfig.DEBUG) {
            com.google.firebase.appcheck.FirebaseAppCheck.getInstance().installAppCheckProviderFactory(
                com.google.firebase.appcheck.playintegrity.PlayIntegrityAppCheckProviderFactory.getInstance()
            )
        }
        window.addFlags(android.view.WindowManager.LayoutParams.FLAG_SECURE)
        setContent {
            MaterialTheme(colorScheme = lightColorScheme(
                primary = Color(0xFF174C3E), onPrimary = Color(0xFFFFFFFF),
                secondary = Color(0xFFF3B644), onSecondary = Color(0xFF211A10),
                tertiary = Color(0xFF9A4F3B),
                background = Color(0xFFF6F6F1), onBackground = Color(0xFF252923),
                surface = Color(0xFFFFFFFF), onSurface = Color(0xFF252923),
                surfaceVariant = Color(0xFFEAE8E1), onSurfaceVariant = Color(0xFF686D66),
                primaryContainer = Color(0xFFE2EAE4), onPrimaryContainer = Color(0xFF24392F),
                secondaryContainer = Color(0xFFF4E8D1), onSecondaryContainer = Color(0xFF57401E),
                surfaceContainerLowest = Color(0xFFFFFFFF), surfaceContainerLow = Color(0xFFFAF9F5),
                surfaceContainer = Color(0xFFECEFE9), surfaceContainerHigh = Color(0xFFE9E8E2),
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
    val model = viewModel<StoreViewModel>()
    var user by remember { mutableStateOf(auth.currentUser) }
    DisposableEffect(auth) {
        val listener = FirebaseAuth.AuthStateListener {
            if (it.currentUser == null || user?.uid != it.currentUser?.uid) model.reset()
            user = it.currentUser
        }
        auth.addAuthStateListener(listener)
        onDispose { auth.removeAuthStateListener(listener) }
    }
    if (user == null) LoginScreen(onSignedIn = { user = auth.currentUser }) else key(user!!.uid) {
        val uid = user!!.uid
        var allowed by remember { mutableStateOf<Boolean?>(null) }
        DisposableEffect(uid) {
            val registration = StoreRepository().observeAccess(uid) {
                if (!it) model.reset()
                allowed = it
            }
            onDispose { registration.remove() }
        }
        if (allowed == true) {
            val session = remember(uid) { model.sessionFor(uid) }
            StoreScreen(session, onSignOut = { model.reset(); auth.signOut(); user = null })
        }
        else Column(Modifier.fillMaxSize().padding(24.dp), verticalArrangement = Arrangement.Center) {
            Text(if (allowed == null) "Verificando acceso en la nube…" else "Esta cuenta no tiene acceso al negocio.")
            TextButton(onClick = { auth.signOut(); user = null }) { Text("Cambiar cuenta") }
        }
    }
}

@Composable private fun LoginScreen(onSignedIn: () -> Unit) {
    val scope = rememberCoroutineScope(); val auth = remember { FirebaseAuth.getInstance() }
    var email by rememberSaveable { mutableStateOf("") }; var password by remember { mutableStateOf("") }; var error by remember { mutableStateOf("") }; var busy by remember { mutableStateOf(false) }
    Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {

        Column(Modifier.fillMaxSize().safeDrawingPadding().imePadding().verticalScroll(rememberScrollState()).padding(horizontal = 22.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Spacer(Modifier.height(42.dp))
            Box(Modifier.size(108.dp).background(MaterialTheme.colorScheme.primary, RoundedCornerShape(28.dp)).padding(2.dp), contentAlignment = Alignment.Center) {
                Image(painterResource(com.gyg.ventas.R.drawable.ic_launcher_art), contentDescription = "Logo GYG Botillería", modifier = Modifier.fillMaxSize().clip(RoundedCornerShape(26.dp)), contentScale = ContentScale.Crop)
            }
            Spacer(Modifier.height(15.dp))
            Text("GYG Botillería", color = MaterialTheme.colorScheme.primary,
                style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
            Text("Ventas, inventario y caja", color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodyLarge)
            Spacer(Modifier.height(28.dp))
            Card(Modifier.fillMaxWidth().padding(bottom = 24.dp), shape = RoundedCornerShape(18.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface), elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)) {
                Column(Modifier.fillMaxWidth().padding(22.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Text("Iniciar sesión", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
                        Text("Usa tu cuenta del negocio.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    OutlinedTextField(email, { email = it; error = "" }, label = { Text("Correo electrónico") }, singleLine = true, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(15.dp), keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email))
                    OutlinedTextField(password, { password = it; error = "" }, label = { Text("Contraseña") }, singleLine = true, visualTransformation = PasswordVisualTransformation(), modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(15.dp))
                    if (error.isNotBlank()) Text(error, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                    Button(enabled = !busy && email.isNotBlank() && password.isNotBlank(), onClick = { busy = true; scope.launch { try { auth.signInWithEmailAndPassword(email.trim(), password).await(); onSignedIn() } catch (e: Exception) { error = e.localizedMessage ?: "No se pudo iniciar sesión." } finally { busy = false } } }, modifier = Modifier.fillMaxWidth().height(56.dp), shape = RoundedCornerShape(16.dp), colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary, contentColor = MaterialTheme.colorScheme.onPrimary)) { Text(if (busy) "Ingresando…" else "Entrar", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleSmall) }
                }
            }
        }
    }
}



@Composable private fun RestockDialog(product: Product, onDismiss: () -> Unit, onAdd: (Long, (String?) -> Unit) -> Unit) {
    var amount by remember(product.id, product.saleLabel) { mutableStateOf("") }
    var busy by remember(product.id) { mutableStateOf(false) }
    var error by remember(product.id) { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = { if (!busy) onDismiss() },
        title = { Text(if (product.active) "Agregar stock" else "Reactivar producto") },
        text = { Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(product.name, fontWeight = FontWeight.SemiBold)
            Text("Stock actual: ${product.stock}")
            amount.toLongOrNull()?.takeIf { it in 1L..10000000L }?.let {
                Text("Nuevo stock: ${product.stock + it * product.unitsPerSale} unidades", fontWeight = FontWeight.Bold)
            }
            if (!product.active) Text("Este producto fue retirado. Al sumar stock volverá a estar disponible para la venta.")
            OutlinedTextField(amount, { amount = it.filter(Char::isDigit); error = "" }, enabled = !busy, label = { Text(if (product.unitsPerSale > 1) "Packs recibidos" else "Unidades recibidas") }, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number))
            Text(if (product.unitsPerSale > 1) "Cada ${product.saleLabel} suma ${product.unitsPerSale} unidades al inventario." else "La cantidad ingresada se sumará al stock actual.", style = MaterialTheme.typography.bodySmall)
            if (error.isNotBlank()) Text(error, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
        } },
        confirmButton = { Button(enabled = !busy, onClick = {
            val quantity = amount.toLongOrNull()
            if (quantity == null || quantity <= 0) error = "Ingresa una cantidad mayor que cero."
            else if (product.unitsPerSale <= 0L) error = "Revisa las unidades del pack."
            else if (quantity > 10_000_000L / product.unitsPerSale) error = "La cantidad supera 10.000.000 de unidades."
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
                        val qty = quantities[index]
                        val format = if (line.unitsPerSale > 1) "pack de ${line.unitsPerSale}" else "unidad"
                        Text("${clp(line.unitPrice)} por $format", style = MaterialTheme.typography.bodySmall)
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            IconButton(enabled = !busy && qty > 0, onClick = { quantities = quantities.toMutableList().also { it[index]-- }; error = "" },
                                modifier = Modifier.semantics { contentDescription = "Quitar uno de ${line.name}" }) { Text("−") }
                            Text(when {
                                line.unitsPerSale <= 1L -> "$qty un."
                                qty == 1L -> "1 pack"
                                else -> "$qty packs"
                            }, modifier = Modifier.weight(1f), textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                                fontWeight = FontWeight.Bold)
                            IconButton(enabled = !busy && qty < 10_000L, onClick = { quantities = quantities.toMutableList().also { it[index]++ }; error = "" },
                                modifier = Modifier.semantics { contentDescription = "Añadir uno de ${line.name}" }) { Text("+") }
                        }
                        Text("${qty * line.unitsPerSale} un. en total · ${clp(line.unitPrice * qty)}", style = MaterialTheme.typography.bodyMedium)
                        if (quantities[index] == 0L) Text("Este artículo se quitará de la venta.", color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
            HorizontalDivider()
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) { Text("Nuevo total", fontWeight = FontWeight.Bold); Text(clp(total), fontWeight = FontWeight.Bold) }
            if (quantities.all { it == 0L }) Text("Para retirar todos los artículos, anula la venta completa.", color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
            if (total > 1_000_000_000L) Text("La venta supera el monto permitido.", color = MaterialTheme.colorScheme.error)
            if (error.isNotBlank()) Text(error, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
        } },
        confirmButton = { Button(enabled = !busy && total in 1L..1_000_000_000L, onClick = {
            busy = true
            val lines = sale.lines.mapIndexedNotNull { index, line -> quantities[index].takeIf { it > 0 }?.let { line.copy(quantity = it) } }
            onSave(lines) { message -> busy = false; error = message.orEmpty() }
        }) { Text(if (busy) "Guardando…" else "Guardar corrección") } },
        dismissButton = { TextButton(enabled = !busy, onClick = onDismiss) { Text("Cancelar") } }
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable private fun StoreScreen(session: StoreSession, onSignOut: () -> Unit) {
    val repo = remember { StoreRepository() }; val scope = rememberCoroutineScope()
    var tab by session.tab
    var products by remember { mutableStateOf(emptyList<Product>()) }
    var error by session.error
    var info by session.info
    var query by session.query
    var selectedDate by session.selectedDate
    var daySales by remember { mutableStateOf(emptyList<Sale>()) }
    var menuScreen by session.menuScreen
    val showMonthlyReport = menuScreen == MenuScreen.MONTHLY_REPORT
    val showExpenses = menuScreen == MenuScreen.EXPENSES
    var vendors by remember { mutableStateOf(emptyList<Supplier>()) }
    var directory by remember { mutableStateOf(false) }
    var expense by session.expense
    var reportMonth by session.reportMonth
    var monthSales by remember { mutableStateOf(emptyList<Sale>()) }
    var monthExpenses by remember(reportMonth) { mutableStateOf(emptyList<Expense>()) }
    var expensesLoading by remember(reportMonth) { mutableStateOf(true) }
    var expenseError by remember(reportMonth) { mutableStateOf(false) }
    var reportLoading by remember { mutableStateOf(false) }
    var menuExpanded by remember { mutableStateOf(false) }
    val cart = session.cart
    var editor by remember { mutableStateOf<Product?>(null) }; var productToDelete by remember { mutableStateOf<Product?>(null) }
    var productToRestock by remember { mutableStateOf<Product?>(null) }
    var saleToEdit by remember { mutableStateOf<Sale?>(null) }
    var saleToDelete by remember { mutableStateOf<Sale?>(null) }
    var saleActionBusy by remember { mutableStateOf(false) }
    var saleBusy by session.saleBusy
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
            expensesLoading = true
            expenseError = false
            val reg = repo.observeExpenses(reportMonth, {
                monthExpenses = it
                expensesLoading = false
            }, {
                expensesLoading = false
                expenseError = true
            })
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
    var camera by session.camera
    fun openCamera() { camera = true; error = ""; info = "" }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        if (it) openCamera() else {
            val message = "Permite el acceso a la cámara en Ajustes para leer facturas."
            val form = expense
            if (form == null) error = message else form.error.value = message
        }
    }
    fun captureInvoice() {
        if (context.checkSelfPermission(android.Manifest.permission.CAMERA) == android.content.pm.PackageManager.PERMISSION_GRANTED) openCamera()
        else permission.launch(android.Manifest.permission.CAMERA)
    }
    var inventoryQuery by remember { mutableStateOf("") }
    var showScanner by remember { mutableStateOf(false) }
    var scannerCallback by remember { mutableStateOf<((String) -> Unit)?>(null) }
    fun scan(onCode: (String) -> Unit) { scannerCallback = onCode; showScanner = true }
    fun changeQuantity(product: Product, delta: Long) {
        if (saleBusy) return
        val key = cartKey(product)
        val next = (cart[key]?.second ?: 0L) + delta
        val reserved = cart.values.filter { it.first.id == product.id }.sumOf { it.first.unitsPerSale * it.second }
        val available = (product.stock - reserved).coerceAtLeast(0L)
        error = when {
            next > 10_000L && delta > 0 -> "Máximo 10.000 por formato."
            delta > 0 && key !in cart && cart.size >= 56 -> "Máximo 56 productos o formatos distintos por venta."
            delta > 0 && delta * product.unitsPerSale > available ->
                "Stock insuficiente para ${product.name}. Quedan $available unidades fuera del carrito."
            else -> {
                if (next <= 0L) cart.remove(key) else cart[key] = product to next
                ""
            }
        }
        info = ""
    }
    fun selectSection(section: Tab) {
        tab = section
        error = ""
        info = ""
    }
    fun openMenuScreen(screen: MenuScreen) {
        menuExpanded = false
        reportMonth = YearMonth.now(businessZone)
        menuScreen = screen
        error = ""
        info = ""
    }
    fun goBack() {
        if (menuScreen == null) selectSection(Tab.SALE)
        else {
            menuScreen = null
            error = ""
            info = ""
        }
    }
    BackHandler(enabled = menuScreen != null || tab != Tab.SALE, onBack = ::goBack)
    val typing = WindowInsets.ime.getBottom(androidx.compose.ui.platform.LocalDensity.current) > 0
    Scaffold(
        modifier = Modifier.imePadding(),
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            if (!typing) TopAppBar(
                title = { StoreBar(when {
                    showMonthlyReport -> "Informe mensual"
                    showExpenses -> "Gastos y compras"
                    tab == Tab.SALE -> "Nueva venta"
                    else -> tab.label
                }) },
                navigationIcon = {
                    if (menuScreen != null) IconButton(onClick = ::goBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, "Volver")
                    }
                },
                actions = {
                    if (menuScreen == null) {
                        Box {
                            IconButton(onClick = { menuExpanded = true }) { Icon(Icons.Filled.MoreVert, "Más opciones", tint = MaterialTheme.colorScheme.onSurface) }
                            DropdownMenu(expanded = menuExpanded, onDismissRequest = { menuExpanded = false }) {
                                DropdownMenuItem(text = { Text("Informe mensual") }, onClick = {
                                    openMenuScreen(MenuScreen.MONTHLY_REPORT)
                                })
                                DropdownMenuItem(text = { Text("Proveedores") }, onClick = { menuExpanded = false; directory = true })
                                DropdownMenuItem(text = { Text("Gastos y compras") }, onClick = {
                                    openMenuScreen(MenuScreen.EXPENSES)
                                })
                                DropdownMenuItem(text = { Text("Salir") }, onClick = { menuExpanded = false; onSignOut() })
                            }
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background, scrolledContainerColor = MaterialTheme.colorScheme.surface)
            )
        },
        bottomBar = { if (menuScreen == null && !typing) StoreNavigation(tab, ::selectSection) }
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding).background(MaterialTheme.colorScheme.background)) {
            if (error.isNotBlank()) Text(error, color = MaterialTheme.colorScheme.error, modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp))
            if (info.isNotBlank() && !showMonthlyReport) Text(info, color = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp))
            if (showMonthlyReport) {
                MonthlyReportScreen(
                    month = reportMonth,
                    sales = monthSales,
                    loading = reportLoading,
                    onMonthChange = { reportMonth = it },
                )
            } else if (showExpenses) {
                ExpensesScreen(
                    products, vendors, monthExpenses, reportMonth, expensesLoading, expenseError,
                    onMonthChange = { reportMonth = it; info = "" },
                    onAddManual = {
                        expense = ExpenseForm()
                        error = ""
                        info = ""
                    }, onScanInvoice = ::captureInvoice
                )
            } else when (tab) {
                Tab.INVENTORY -> InventoryScreen(products, inventoryQuery, { inventoryQuery = it }, { editor = it }, { productToDelete = it }, { productToRestock = it }, { scan { code ->
                    val matches = products.mapNotNull { it.optionForBarcode(code) }
                    if (matches.size > 1) { error = "Código duplicado. Revisa el inventario."; return@scan }
                    val option = matches.singleOrNull()
                    if (option != null) productToRestock = option else editor = Product(barcode = code)
                } })
                Tab.SALE -> SalesScreen(products.filter { it.active }, cart, ::changeQuantity, { query = it }, query, { scan { code ->
                    val matches = products.mapNotNull { if (it.active) it.optionForBarcode(code) else null }
                    if (matches.size > 1) { error = "Código duplicado. Revisa el inventario."; return@scan }
                    val p = matches.singleOrNull()
                    if (p == null) error = "No hay un producto activo con código $code."
                    else changeQuantity(p, 1)
                } }, saleBusy, { change, payment ->
                    if (!saleBusy) {
                        saleBusy = true
                        val order = cart.values.associate { it.first to it.second }
                        session.scope.launch {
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
    expense?.let { form ->
        ExpenseEditorDialog(products, vendors, { directory = true }, ::scan, form, ::captureInvoice, { expense = null }) {
            description, amount, category, source, delivery ->
            session.scope.launch {
                try {
                    repo.addExpense(description, amount, category, source, delivery)
                    reportMonth = YearMonth.now(businessZone)
                    expense = null
                    error = ""
                    info = "Gasto registrado · " + clp(amount)
                } catch (e: Exception) {
                    form.error.value = e.localizedMessage ?: "No se pudo guardar el gasto."
                } finally { form.saving.value = false }
            }
        }
    }
    // Leave the current draft under the camera so cancelling a retake preserves edits.
    if (camera) ReceiptCamera({ camera = false }) { draft ->
        camera = false
        expense = (expense ?: ExpenseForm()).apply { applyScan(draft, vendors) }
    }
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
            try { repo.updateSale(saleToEdit!!, lines); info = "Venta corregida. Stock y total actualizados."; error = ""; saleToEdit = null; report(null) }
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

internal fun searchProducts(products: List<Product>, query: String): List<Product> {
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
    val editorScroll = rememberScrollState()
    LaunchedEffect(saveError, editorScroll.maxValue) {
        if (saveError.isNotBlank()) editorScroll.scrollTo(editorScroll.maxValue)
    }
    AlertDialog(
        onDismissRequest = { if (!saving) onDismiss() },
        title = { Text(if (product.id.isBlank()) "Agregar producto" else "Editar producto", fontWeight = FontWeight.Bold) },
        text = { Column(Modifier.heightIn(max = 510.dp).verticalScroll(editorScroll), verticalArrangement = Arrangement.spacedBy(11.dp)) {
            OutlinedTextField(name, { name = it; saveError = "" }, modifier = Modifier.fillMaxWidth(), label = { Text("Nombre del producto") }, placeholder = { Text("Ej. Cerveza Lager 350 ml") }, singleLine = true, shape = RoundedCornerShape(10.dp))
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                OutlinedTextField(barcode, { barcode = it; saveError = "" }, label = { Text("Código de la unidad") }, modifier = Modifier.weight(1f), singleLine = true, shape = RoundedCornerShape(10.dp), keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number))
                IconButton(onClick = { onScan(false) { barcode = it; saveError = "" } }, modifier = Modifier.size(48.dp).semantics { contentDescription = "Escanear código de la unidad" }) { GygGlyph("scan", MaterialTheme.colorScheme.primary, 21.dp) }
            }
            OutlinedTextField(cost, { cost = it.filter(Char::isDigit); saveError = "" }, modifier = Modifier.fillMaxWidth(), label = { Text("Costo por unidad · opcional") }, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number))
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
                    OutlinedTextField(packName, { packName = it; saveError = "" }, modifier = Modifier.fillMaxWidth(), label = { Text("Nombre") }, placeholder = { Text("Pack de 6") }, singleLine = true, shape = RoundedCornerShape(9.dp))
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        OutlinedTextField(packBarcode, { packBarcode = it; saveError = "" }, modifier = Modifier.weight(1f), label = { Text("Código del pack") }, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), shape = RoundedCornerShape(9.dp))
                        IconButton(onClick = { onScan(true) { packBarcode = it; saveError = "" } }, modifier = Modifier.size(48.dp).semantics { contentDescription = "Escanear código del pack" }) { GygGlyph("scan", MaterialTheme.colorScheme.primary, 20.dp) }
                    }
                    OutlinedTextField(packUnits, { packUnits = it.filter(Char::isDigit); saveError = "" },
                        modifier = Modifier.fillMaxWidth(), label = { Text("Unidades por pack") }, singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), shape = RoundedCornerShape(9.dp))
                    OutlinedTextField(packPrice, { packPrice = it.filter(Char::isDigit); saveError = "" },
                        modifier = Modifier.fillMaxWidth(), label = { Text("Precio del pack · CLP") }, singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), shape = RoundedCornerShape(9.dp))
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
            else if (name.trim().length > 120) saveError = "El nombre admite hasta 120 caracteres."
            else if (barcode.trim().length > 32 || (hasPack && packBarcode.trim().length > 32)) saveError = "Cada código admite hasta 32 caracteres."
            else if (hasPack && packName.trim().length > 50) saveError = "El nombre del pack admite hasta 50 caracteres."
            else if (hasPack && packBarcode.isNotBlank() && barcode.trim() == packBarcode.trim()) saveError = "La unidad y el pack necesitan códigos distintos."
            else if ((stock.toLongOrNull() ?: -1L) !in 0L..10000000L || (minStock.toLongOrNull() ?: -1L) !in 0L..10000000L) saveError = "Ingresa stock y mínimo entre 0 y 10.000.000."
            else if (cost.isNotBlank() && (cost.toLongOrNull() ?: -1L) !in 0L..100_000_000L) saveError = "Revisa el costo."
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
internal fun ChangeDialog(total: Long, dismiss: () -> Unit, confirm: (Long) -> Unit) {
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
internal fun PurchaseList(items: List<Product>, dismiss: () -> Unit) {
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

@Composable private fun MonthlyReportScreen(
    month: YearMonth,
    sales: List<Sale>,
    loading: Boolean,
    onMonthChange: (YearMonth) -> Unit,
) {
    val total = sales.sumOf { it.total }
    val monthLabel = month.atDay(1).format(DateTimeFormatter.ofPattern("MMMM yyyy", Locale.forLanguageTag("es-CL")))
        .replaceFirstChar { it.uppercase(Locale.forLanguageTag("es-CL")) }
    val daily = sales.groupBy { it.dayKey }.entries.sortedByDescending { it.key }
    val bestSellers = sales.flatMap { it.lines }
        .groupBy { it.productId.ifBlank { "legacy:" + it.name } }
        .values.map { lines ->
            val latest = lines.first()
            val name = if (latest.unitsPerSale > 1) latest.name.substringBeforeLast(" · ") else latest.name
            name to lines.sumOf { it.stockUnits }
        }.sortedByDescending { it.second }.take(5)

    Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).padding(horizontal = 16.dp)) {
        MonthPicker(month, onMonthChange)
        if (loading) {
            Box(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
        } else if (sales.isEmpty()) {
            EmptyState("Mes sin ventas", "No hay ventas registradas en $monthLabel.")
        } else {
            val lines = sales.flatMap { it.lines }
            val known = lines.filter { it.cost != null }
            val margin = known.sumOf { it.total - it.stockUnits * requireNotNull(it.cost) }
            LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(9.dp), contentPadding = PaddingValues(bottom = 18.dp)) {
                item {
                    LedgerSummary("Total vendido", clp(total), "Ventas" to sales.size.toString(),
                        "Margen estimado" to if (known.isEmpty()) "—" else clp(margin))
                    if (known.size < lines.size) Text(
                        if (known.isEmpty()) "Agrega costos para conocer el margen."
                        else "El margen excluye ${lines.size - known.size} líneas sin costo.",
                        style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 9.dp))
                    Text("Resumen por día", style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 14.dp))
                }
                items(daily, key = { it.key }) { (day, dayEntries) ->
                    Column(Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surface, RoundedCornerShape(16.dp))) {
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
                    Card(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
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
                if (previous.isNotEmpty()) TextButton(onClick = {
                    scope.launch {
                        try { previous = repo.latestClose(day); viewing = true }
                        catch (_: Exception) { message = "No se pudo actualizar el cierre." }
                    }
                }) { Text("Ver último cierre en la nube") }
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
                val displayedOutflow = outflow ?: return@Button
                val report = buildString {
                    appendLine("Ventas GYG · Cuadratura del $day")
                    appendLine("Ventas registradas: ${sales.size} · ${clp(sales.sumOf { it.total })}")
                    summary.forEach { (key, value) -> appendLine("$key  ${clp(value)}") }
                    appendLine("Fondo inicial  $opening CLP")
                    appendLine("Otras entradas  ${extra.ifEmpty { "0" }} CLP")
                    appendLine("Gastos de caja  $displayedOutflow CLP")
                    appendLine("Otros retiros  ${removed.ifEmpty { "0" }} CLP")
                    appendLine("Esperado  ${clp(expected)}")
                    appendLine("Contado  $counted CLP")
                    appendLine(result)
                }
                saving = true
                scope.launch {
                    try {
                        if (!repo.saveClose(day, report, sales, displayedOutflow)) {
                            message = "Cambió la caja. Revisa los importes y vuelve a guardar."
                            return@launch
                        }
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
    var closing by remember(day) { mutableStateOf(false) }
    if (closing && synced) CashBalance(day, sales) { closing = false }
    LazyColumn(Modifier.fillMaxSize().padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(9.dp), contentPadding = PaddingValues(bottom = 18.dp)) {
        item {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = { onChangeDay(LocalDate.parse(day).minusDays(1).toString()) }) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, "Día anterior", modifier = Modifier.size(20.dp))
                }
                TextButton(onClick = onPick, modifier = Modifier.weight(1f)) {
                    Text(formatDay(day), fontWeight = FontWeight.SemiBold)
                }
                IconButton(enabled = day < LocalDate.now(businessZone).toString(),
                    onClick = { onChangeDay(LocalDate.parse(day).plusDays(1).toString()) }) {
                    Icon(Icons.AutoMirrored.Filled.ArrowForward, "Día siguiente", modifier = Modifier.size(20.dp))
                }
            }
            LedgerSummary("Total vendido", clp(dayTotal), "Efectivo" to clp(sales.filter { it.payment == "Efectivo" }.sumOf { it.total }),
                "Ventas" to sales.size.toString())
            Button(enabled = synced, onClick = { closing = true }, shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.secondary, contentColor = MaterialTheme.colorScheme.onSecondary),
                modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp).heightIn(min = 50.dp)) {
                Text(if (synced) "Cuadrar caja del día" else "Esperando datos de caja…", fontWeight = FontWeight.Bold)
            }
            Text("Ventas del día", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        }
        if (sales.isEmpty()) item { EmptyState("Sin ventas", "No hay ventas registradas para esta fecha.") }
        items(sales, key = { it.id }) { sale ->
            var expanded by remember { mutableStateOf(false) }
            Column(Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surface, RoundedCornerShape(16.dp))) {
                Column(Modifier.fillMaxWidth().clickable { expanded = !expanded }.padding(horizontal = 11.dp, vertical = 12.dp)) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(11.dp), verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(34.dp).background(MaterialTheme.colorScheme.primaryContainer, RoundedCornerShape(8.dp)), contentAlignment = Alignment.Center) { Text("$", color = MaterialTheme.colorScheme.onPrimaryContainer, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleSmall) }
                        Column(Modifier.weight(1f)) { Text(if (sale.createdAtMillis > 0) businessTime.format(Instant.ofEpochMilli(sale.createdAtMillis)) else "Guardando…", fontWeight = FontWeight.Bold); Text("${sale.payment} · ${sale.lines.sumOf { it.stockUnits }} un.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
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

@Composable internal fun GygGlyph(kind: String, color: Color, size: androidx.compose.ui.unit.Dp) {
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

@Composable internal fun EmptyState(title: String, detail: String) { Column(Modifier.fillMaxWidth().padding(28.dp), horizontalAlignment = Alignment.CenterHorizontally) { Text(title, style = MaterialTheme.typography.titleMedium); Text(detail, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) } }
internal fun cartKey(product: Product): String = "${product.id}|${product.barcode}"

private val businessTime = DateTimeFormatter.ofPattern("HH:mm", Locale.forLanguageTag("es-CL")).withZone(businessZone)
private fun formatDay(day: String): String = try { LocalDate.parse(day).format(DateTimeFormatter.ofPattern("EEEE d 'de' MMMM yyyy", Locale.forLanguageTag("es-CL")).withLocale(Locale.forLanguageTag("es-CL"))).replaceFirstChar { it.uppercase(Locale.forLanguageTag("es-CL")) } } catch (_: Exception) { day }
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
