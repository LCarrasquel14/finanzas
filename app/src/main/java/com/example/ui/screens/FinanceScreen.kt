package com.example.ui.screens

import androidx.compose.animation.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.api.GeminiTransaction
import com.example.data.model.Transaction
import com.example.ui.viewmodel.FinanceViewModel
import com.example.ui.theme.*
import java.util.Locale

// --- Categories and Mapping to Colors & Icons ---

enum class FinanceCategory(
    val title: String,
    val color: Color,
    val icon: ImageVector
) {
    ALIMENTACION("Alimentación", Color(0xFFFF7043), Icons.Default.ShoppingCart),
    VIVIENDA("Vivienda y Servicios", Color(0xFF42A5F5), Icons.Default.Home),
    TRANSPORTE("Transporte", Color(0xAB5C6BC0), Icons.Default.LocationOn),
    ENTRETENIMIENTO("Entretenimiento y Ocio", Color(0xFFEC407A), Icons.Default.Star),
    SALUD("Salud y Bienestar", Color(0xFF26A69A), Icons.Default.Favorite),
    EDUCACION("Educación", Color(0xFFFFB74D), Icons.Default.Info),
    SALARIO("Salario e Ingresos", Color(0xFF66BB6A), Icons.Default.Check),
    AHORRO("Inversiones y Ahorro", Color(0xFF9CCC65), Icons.Default.Refresh),
    OTROS_EGRESO("Otros Egreso / Otros Ingreso", Color(0xFF78909C), Icons.Default.Menu);

    companion object {
        fun fromString(value: String): FinanceCategory {
            return values().firstOrNull { it.title.lowercase() == value.lowercase() } ?: OTROS_EGRESO
        }
    }
}

// Helper formatting method
fun Double.toCurrencyString(): String {
    return String.format(Locale.getDefault(), "$%.2f", this)
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun FinanceScreen(
    viewModel: FinanceViewModel,
    modifier: Modifier = Modifier
) {
    val transactions by viewModel.transactions.collectAsStateWithLifecycle()
    val isAiLoading by viewModel.isAiLoading.collectAsStateWithLifecycle()
    val aiParseResult by viewModel.aiParseResult.collectAsStateWithLifecycle()
    val errorMessage by viewModel.errorMessage.collectAsStateWithLifecycle()

    val focusManager = LocalFocusManager.current

    // AI free-text state
    var aiInputText by remember { mutableStateOf("") }

    // Manual form state
    var isManualFormExpanded by remember { mutableStateOf(false) }
    var manualDescription by remember { mutableStateOf("") }
    var manualAmount by remember { mutableStateOf("") }
    var manualType by remember { mutableStateOf("egreso") } // "ingreso" or "egreso"
    var manualCategory by remember { mutableStateOf(FinanceCategory.ALIMENTACION) }
    var manualDate by remember { mutableStateOf("") }

    // Init manual date with today's date
    LaunchedEffect(viewModel.currentDateString) {
        manualDate = viewModel.currentDateString
    }

    // Filter state
    var selectedFilterType by remember { mutableStateOf("Todos") } // "Todos", "Ingreso", "Egreso"
    var selectedFilterCategory by remember { mutableStateOf<FinanceCategory?>(null) }
    var searchKeyword by remember { mutableStateOf("") }
    
    // Bottom Tab state (0 = Inicio, 1 = Reportes, 2 = Billetera, 3 = Ajustes)
    var currentSelectedTab by remember { mutableStateOf(0) }

    // AI Parsing Modal review state
    var showConfirmationDialog by remember { mutableStateOf(false) }
    var confirmedDescription by remember { mutableStateOf("") }
    var confirmedAmount by remember { mutableStateOf(0.0) }
    var confirmedType by remember { mutableStateOf("egreso") }
    var confirmedCategory by remember { mutableStateOf(FinanceCategory.ALIMENTACION) }
    var confirmedDate by remember { mutableStateOf("") }

    // Watch AI parsing result to show Dialog
    LaunchedEffect(aiParseResult) {
        val result = aiParseResult
        if (result != null && result.valido && result.transaccion != null) {
            val trans = result.transaccion
            confirmedDescription = trans.descripcion
            confirmedAmount = trans.monto
            confirmedType = trans.tipo
            confirmedCategory = FinanceCategory.fromString(trans.categoria)
            confirmedDate = trans.fechaRegistro ?: viewModel.currentDateString
            showConfirmationDialog = true
            viewModel.clearAiParsedResult()
        }
    }

    // Calculations
    val totalIncome = transactions.filter { it.type == "ingreso" }.sumOf { it.amount }
    val totalExpense = transactions.filter { it.type == "egreso" }.sumOf { it.amount }
    val netBalance = totalIncome - totalExpense

    // Categories Breakdown (only Expenses for better visualization)
    val expenseTransactions = transactions.filter { it.type == "egreso" }
    val expenseCategorySums = expenseTransactions.groupBy { it.category }
        .mapValues { entry -> entry.value.sumOf { it.amount } }

    val filteredTransactions = transactions.filter { trans ->
        val typeMatch = when (selectedFilterType) {
            "Ingreso" -> trans.type == "ingreso"
            "Egreso" -> trans.type == "egreso"
            else -> true
        }
        val categoryMatch = selectedFilterCategory == null || trans.category == selectedFilterCategory?.title
        val searchMatch = searchKeyword.isBlank() || trans.description.contains(searchKeyword, ignoreCase = true)
        typeMatch && categoryMatch && searchMatch
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        topBar = {
            Column {
                Spacer(modifier = Modifier.height(28.dp)) // Safe area padding
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column {
                        val headerTitle = when (currentSelectedTab) {
                            0 -> "Mayo" // Capitalized spanish context month name
                            1 -> "Reportes"
                            2 -> "Mi Billetera"
                            else -> "Ajustes"
                        }
                        val headerSubtitle = when (currentSelectedTab) {
                            0 -> "Balance Mensual"
                            1 -> "Análisis de Gastos"
                            2 -> "Servicios & Cuentas"
                            else -> "Preferencias locales"
                        }
                        Text(
                            text = headerTitle,
                            style = MaterialTheme.typography.headlineMedium.copy(
                                fontWeight = FontWeight.Normal,
                                color = MaterialTheme.colorScheme.onSurface,
                                fontSize = 24.sp
                            )
                        )
                        Text(
                            text = headerSubtitle,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    
                    // Profile Avatar Circle & Action row matching layout specs
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        if (currentSelectedTab == 0) {
                            IconButton(
                                onClick = {
                                    // Reset filters
                                    selectedFilterType = "Todos"
                                    selectedFilterCategory = null
                                    searchKeyword = ""
                                },
                                modifier = Modifier.size(40.dp),
                                colors = IconButtonDefaults.iconButtonColors(
                                    containerColor = MaterialTheme.colorScheme.surfaceVariant
                                )
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Refresh,
                                    contentDescription = "Limpiar Filtros",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                        Box(
                            modifier = Modifier
                                .size(40.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.surfaceVariant)
                                .border(1.dp, MaterialTheme.colorScheme.outline, CircleShape),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.Person,
                                contentDescription = "Perfil",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }
            }
        },
        bottomBar = {
            // M3 polished bottom navigation bar
            NavigationBar(
                containerColor = MaterialTheme.colorScheme.surfaceVariant,
                tonalElevation = 8.dp,
                windowInsets = WindowInsets.navigationBars
            ) {
                NavigationBarItem(
                    selected = currentSelectedTab == 0,
                    onClick = { currentSelectedTab = 0 },
                    icon = { Icon(Icons.Default.Home, contentDescription = "Inicio") },
                    label = { Text("Inicio") }
                )
                NavigationBarItem(
                    selected = currentSelectedTab == 1,
                    onClick = { currentSelectedTab = 1 },
                    icon = { Icon(Icons.Default.List, contentDescription = "Reportes") },
                    label = { Text("Reportes") }
                )
                NavigationBarItem(
                    selected = currentSelectedTab == 2,
                    onClick = { currentSelectedTab = 2 },
                    icon = { Icon(Icons.Default.AccountBox, contentDescription = "Billetera") },
                    label = { Text("Billetera") }
                )
                NavigationBarItem(
                    selected = currentSelectedTab == 3,
                    onClick = { currentSelectedTab = 3 },
                    icon = { Icon(Icons.Default.Settings, contentDescription = "Ajustes") },
                    label = { Text("Ajustes") }
                )
            }
        },
        floatingActionButton = {
            if (currentSelectedTab == 0) {
                FloatingActionButton(
                    onClick = { isManualFormExpanded = !isManualFormExpanded },
                    containerColor = MaterialTheme.colorScheme.primaryContainer,
                    contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                    shape = RoundedCornerShape(16.dp)
                ) {
                    Icon(
                        imageVector = if (isManualFormExpanded) Icons.Default.Clear else Icons.Default.Add,
                        contentDescription = "Agregar manual",
                        modifier = Modifier.size(24.dp)
                    )
                }
            }
        }
    ) { innerPadding ->
        when (currentSelectedTab) {
            0 -> {
                // INICIO Tab content
                LazyColumn(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    // Main Balance Purple Card
                    item {
                        Card(
                            modifier = Modifier.fillMaxWidth().height(160.dp),
                            shape = RoundedCornerShape(28.dp),
                            colors = CardDefaults.cardColors(
                                containerColor = MaterialTheme.colorScheme.primaryContainer
                            )
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(24.dp),
                                verticalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column {
                                    Text(
                                        text = "Saldo disponible",
                                        style = MaterialTheme.typography.labelLarge,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                                        fontWeight = FontWeight.Medium
                                    )
                                    Spacer(modifier = Modifier.height(4.dp))
                                    Text(
                                        text = netBalance.toCurrencyString(),
                                        style = MaterialTheme.typography.headlineLarge.copy(
                                            fontWeight = FontWeight.SemiBold,
                                            color = MaterialTheme.colorScheme.onPrimaryContainer
                                        )
                                    )
                                }
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .clip(CircleShape)
                                            .background(MaterialTheme.colorScheme.onPrimaryContainer)
                                            .padding(horizontal = 12.dp, vertical = 6.dp)
                                    ) {
                                        Text(
                                            text = if (netBalance >= 0) "+12% vs feb" else "-8% vs feb",
                                            color = Color.White,
                                            style = MaterialTheme.typography.bodySmall,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                    Icon(
                                        imageVector = if (netBalance >= 0) Icons.Default.Add else Icons.Default.Clear,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                        modifier = Modifier.size(32.dp)
                                    )
                                }
                            }
                        }
                    }

                    // Stats Income/Expense Grid
                    item {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            // Ingresos
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .background(Color.White, RoundedCornerShape(16.dp))
                                    .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(16.dp))
                                    .padding(16.dp)
                            ) {
                                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(8.dp)
                                                .background(PositiveGreen, CircleShape)
                                        )
                                        Text(
                                            text = "Ingresos",
                                            style = MaterialTheme.typography.labelSmall.copy(
                                                fontWeight = FontWeight.Bold,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                letterSpacing = 1.sp
                                            )
                                        )
                                    }
                                    Text(
                                        text = totalIncome.toCurrencyString(),
                                        style = MaterialTheme.typography.titleMedium.copy(
                                            fontWeight = FontWeight.SemiBold,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                    )
                                }
                            }
                            // Gastos
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .background(Color.White, RoundedCornerShape(16.dp))
                                    .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(16.dp))
                                    .padding(16.dp)
                            ) {
                                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(8.dp)
                                                .background(NegativeRed, CircleShape)
                                        )
                                        Text(
                                            text = "Gastos",
                                            style = MaterialTheme.typography.labelSmall.copy(
                                                fontWeight = FontWeight.Bold,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                letterSpacing = 1.sp
                                            )
                                        )
                                    }
                                    Text(
                                        text = totalExpense.toCurrencyString(),
                                        style = MaterialTheme.typography.titleMedium.copy(
                                            fontWeight = FontWeight.SemiBold,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                    )
                                }
                            }
                        }
                    }

                    // AI Fast entry Card
                    item {
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(24.dp),
                            colors = CardDefaults.cardColors(
                                containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f)
                            ),
                            border = CardDefaults.outlinedCardBorder(enabled = true).copy(
                                brush = SolidColor(MaterialTheme.colorScheme.primary.copy(alpha = 0.3f)),
                                width = 1.dp
                            )
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(20.dp)
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(
                                        imageVector = Icons.Default.Star,
                                        contentDescription = "AI",
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(24.dp)
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text = "Entrada Rápida con IA",
                                        style = MaterialTheme.typography.titleMedium.copy(
                                            fontWeight = FontWeight.Bold,
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                    )
                                }
                                Spacer(modifier = Modifier.height(6.dp))
                                Text(
                                    text = "Escribe libremente y la IA categorizará por ti. Ej: 'Ayer gasté 45 pesos en cena con amigos' o 'Me pagaron 1200 del bono'.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f)
                                )
                                Spacer(modifier = Modifier.height(12.dp))

                                OutlinedTextField(
                                    value = aiInputText,
                                    onValueChange = { aiInputText = it },
                                    placeholder = { Text("Escribe una transacción...") },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .background(Color.Transparent),
                                    shape = RoundedCornerShape(12.dp),
                                    trailingIcon = {
                                        if (aiInputText.isNotEmpty()) {
                                            IconButton(onClick = { aiInputText = "" }) {
                                                Icon(Icons.Default.Clear, "Limpiar")
                                            }
                                        }
                                    },
                                    maxLines = 3,
                                    colors = OutlinedTextFieldDefaults.colors(
                                        focusedContainerColor = MaterialTheme.colorScheme.surface,
                                        unfocusedContainerColor = MaterialTheme.colorScheme.surface
                                    )
                                )

                                Spacer(modifier = Modifier.height(12.dp))

                                Button(
                                    onClick = {
                                        focusManager.clearFocus()
                                        viewModel.parseTransactionWithAi(aiInputText)
                                    },
                                    enabled = aiInputText.isNotBlank() && !isAiLoading,
                                    modifier = Modifier.fillMaxWidth(),
                                    shape = RoundedCornerShape(12.dp),
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = MaterialTheme.colorScheme.primary
                                    )
                                ) {
                                    if (isAiLoading) {
                                        CircularProgressIndicator(
                                            modifier = Modifier.size(20.dp),
                                            color = MaterialTheme.colorScheme.onPrimary,
                                            strokeWidth = 2.dp
                                        )
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Text("Analizando con Gemini...")
                                    } else {
                                        Icon(Icons.Default.Star, contentDescription = null, modifier = Modifier.size(18.dp))
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Text("Interpretar con IA ✨")
                                    }
                                }

                                // Display processing error message if any
                                errorMessage?.let { err ->
                                    Spacer(modifier = Modifier.height(8.dp))
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(8.dp))
                                            .background(Color(0xFFFFEBEE))
                                            .padding(8.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Icon(Icons.Default.Warning, contentDescription = "Error", tint = Color(0xFFD32F2F), modifier = Modifier.size(16.dp))
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(
                                            text = err,
                                            color = Color(0xFFD32F2F),
                                            style = MaterialTheme.typography.labelSmall,
                                            modifier = Modifier.weight(1f)
                                        )
                                        IconButton(
                                            onClick = { viewModel.clearError() },
                                            modifier = Modifier.size(24.dp)
                                        ) {
                                            Icon(Icons.Default.Clear, contentDescription = "Cerrar", tint = Color(0xFFD32F2F), modifier = Modifier.size(12.dp))
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // Optional Manual input form inside Dashboard Scroll
                    if (isManualFormExpanded) {
                        item {
                            Card(
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(20.dp),
                                colors = CardDefaults.cardColors(
                                    containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
                                )
                            ) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(16.dp),
                                    verticalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    Text(
                                        text = "Nueva Transacción Manual",
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )

                                    // Type selection (Ingreso vs Egreso)
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        FilterChip(
                                            selected = manualType == "egreso",
                                            onClick = { manualType = "egreso" },
                                            label = { Text("🔴 Gasto / Egreso") },
                                            modifier = Modifier.weight(1f)
                                        )
                                        FilterChip(
                                            selected = manualType == "ingreso",
                                            onClick = { manualType = "ingreso" },
                                            label = { Text("🟢 Ingreso") },
                                            modifier = Modifier.weight(1f)
                                        )
                                    }

                                    // Description field
                                    OutlinedTextField(
                                        value = manualDescription,
                                        onValueChange = { manualDescription = it },
                                        label = { Text("Descripción") },
                                        modifier = Modifier.fillMaxWidth()
                                    )

                                    // Amount & Date
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        OutlinedTextField(
                                            value = manualAmount,
                                            onValueChange = { manualAmount = it.filter { char -> char.isDigit() || char == '.' } },
                                            label = { Text("Monto ($)") },
                                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                            modifier = Modifier.weight(1f)
                                        )
                                        OutlinedTextField(
                                            value = manualDate,
                                            onValueChange = { manualDate = it },
                                            label = { Text("Fecha (AAAA-MM-DD)") },
                                            modifier = Modifier.weight(1f)
                                        )
                                    }

                                    // Category configuration
                                    Text(
                                        text = "Categoría:",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )

                                    FlowRow(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        verticalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        FinanceCategory.values().forEach { cat ->
                                            FilterChip(
                                                selected = manualCategory == cat,
                                                onClick = { manualCategory = cat },
                                                label = {
                                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                                        Box(
                                                            modifier = Modifier
                                                                .size(8.dp)
                                                                .background(cat.color, CircleShape)
                                                        )
                                                        Spacer(modifier = Modifier.width(4.dp))
                                                        Text(
                                                            text = cat.title.take(15) + if (cat.title.length > 15) ".." else "",
                                                            fontSize = 11.sp
                                                        )
                                                    }
                                                }
                                            )
                                        }
                                    }

                                    Button(
                                        onClick = {
                                            val amt = manualAmount.toDoubleOrNull() ?: 0.0
                                            if (manualDescription.isNotBlank() && amt > 0.0) {
                                                viewModel.insertTransaction(
                                                    description = manualDescription,
                                                    amount = amt,
                                                    type = manualType,
                                                    category = manualCategory.title,
                                                    date = manualDate.ifBlank { viewModel.currentDateString }
                                                )
                                                // Reset everything
                                                manualDescription = ""
                                                manualAmount = ""
                                                manualType = "egreso"
                                                manualCategory = FinanceCategory.ALIMENTACION
                                                manualDate = viewModel.currentDateString
                                                isManualFormExpanded = false
                                                focusManager.clearFocus()
                                            }
                                        },
                                        enabled = manualDescription.isNotBlank() && (manualAmount.toDoubleOrNull() ?: 0.0) > 0.0,
                                        modifier = Modifier.fillMaxWidth(),
                                        shape = RoundedCornerShape(12.dp)
                                    ) {
                                        Text("Guardar Transacción")
                                    }
                                }
                            }
                        }
                    }

                    // Section header + search chips
                    item {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "Actividad Reciente",
                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                TextButton(
                                    onClick = {
                                        selectedFilterType = "Todos"
                                        selectedFilterCategory = null
                                        searchKeyword = ""
                                    }
                                ) {
                                    Text("Ver todo", style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Bold))
                                }
                            }

                            // Search bar input
                            OutlinedTextField(
                                value = searchKeyword,
                                onValueChange = { searchKeyword = it },
                                placeholder = { Text("Buscar transacciones...") },
                                modifier = Modifier.fillMaxWidth(),
                                leadingIcon = { Icon(Icons.Default.Search, "Buscar") },
                                trailingIcon = {
                                    if (searchKeyword.isNotEmpty()) {
                                        IconButton(onClick = { searchKeyword = "" }) {
                                            Icon(Icons.Default.Clear, "Limpiar")
                                        }
                                    }
                                },
                                shape = RoundedCornerShape(12.dp),
                                singleLine = true
                            )

                            // Type filters
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                listOf("Todos", "Ingreso", "Egreso").forEach { type ->
                                    FilterChip(
                                        selected = selectedFilterType == type,
                                        onClick = { selectedFilterType = type },
                                        label = { Text(type) }
                                    )
                                }
                            }

                            // Category indicator configuration
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "Filtrar Categoría:",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                IconButton(
                                    onClick = { selectedFilterCategory = null },
                                    enabled = selectedFilterCategory != null,
                                    colors = IconButtonDefaults.iconButtonColors(
                                        containerColor = if (selectedFilterCategory == null) Color.Transparent else MaterialTheme.colorScheme.secondaryContainer
                                    ),
                                    modifier = Modifier.size(24.dp)
                                ) {
                                    Icon(Icons.Default.Clear, contentDescription = "Limpiar categoría", modifier = Modifier.size(12.dp))
                                }
                            }

                            FlowRow(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                FinanceCategory.values().forEach { cat ->
                                    val isSelected = selectedFilterCategory == cat
                                    FilterChip(
                                        selected = isSelected,
                                        onClick = {
                                            selectedFilterCategory = if (isSelected) null else cat
                                        },
                                        label = {
                                            Row(verticalAlignment = Alignment.CenterVertically) {
                                                Box(
                                                    modifier = Modifier
                                                        .size(8.dp)
                                                        .background(cat.color, CircleShape)
                                                )
                                                Spacer(modifier = Modifier.width(4.dp))
                                                Text(cat.title, fontSize = 11.sp)
                                            }
                                        }
                                    )
                                }
                            }
                        }
                    }

                    // Activity content matching rounded shape elements and custom color maps
                    if (filteredTransactions.isEmpty()) {
                        item {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 32.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Info,
                                    contentDescription = "No hay datos",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f),
                                    modifier = Modifier.size(48.dp)
                                )
                                Spacer(modifier = Modifier.height(12.dp))
                                Text(
                                    text = "No se encontraron transacciones.",
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    style = MaterialTheme.typography.bodyMedium
                                )
                                if (transactions.isEmpty()) {
                                    Text(
                                        text = "Consigna algo arriba para empezar.",
                                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                                        style = MaterialTheme.typography.bodySmall
                                    )
                                }
                            }
                        }
                    } else {
                        items(filteredTransactions, key = { it.id }) { trans ->
                            val category = FinanceCategory.fromString(trans.category)
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(16.dp))
                                    .background(MaterialTheme.colorScheme.surfaceVariant)
                                    .padding(14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.weight(1f)
                                ) {
                                    // Custom rounded-xl icon container bg-[#E8DEF8] exactly like HTML
                                    Box(
                                        modifier = Modifier
                                            .size(44.dp)
                                            .clip(RoundedCornerShape(12.dp))
                                            .background(MaterialTheme.colorScheme.secondaryContainer),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            imageVector = category.icon,
                                            contentDescription = category.title,
                                            tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                            modifier = Modifier.size(22.dp)
                                        )
                                    }

                                    Spacer(modifier = Modifier.width(14.dp))

                                    // Description & metadata details
                                    Column {
                                        Text(
                                            text = trans.description,
                                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                                            color = MaterialTheme.colorScheme.onSurface,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Spacer(modifier = Modifier.height(2.dp))
                                        Text(
                                            text = "${category.title} • ${trans.date}",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }

                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Text(
                                        text = if (trans.type == "ingreso") "+${trans.amount.toCurrencyString()}" else "-${trans.amount.toCurrencyString()}",
                                        style = MaterialTheme.typography.titleMedium.copy(
                                            fontWeight = FontWeight.Bold,
                                            color = if (trans.type == "ingreso") PositiveGreen else NegativeRed
                                        )
                                    )
                                    IconButton(
                                        onClick = { viewModel.deleteTransaction(trans) },
                                        modifier = Modifier.size(28.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.Delete,
                                            contentDescription = "Eliminar",
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f),
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            1 -> {
                // REPORTES (Distribution Analysis centering Canvas)
                LazyColumn(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding),
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    item {
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(24.dp),
                            colors = CardDefaults.cardColors(
                                containerColor = MaterialTheme.colorScheme.surface
                            ),
                            border = CardDefaults.outlinedCardBorder(enabled = true)
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(20.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Text(
                                    text = "DISTRIBUCIÓN DE GASTOS",
                                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    letterSpacing = 1.5.sp
                                )
                                Spacer(modifier = Modifier.height(16.dp))

                                if (expenseCategorySums.isEmpty()) {
                                    Column(
                                        modifier = Modifier.fillMaxWidth().padding(vertical = 32.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally
                                    ) {
                                        Icon(Icons.Default.List, null, modifier = Modifier.size(64.dp), tint = MaterialTheme.colorScheme.outline)
                                        Spacer(modifier = Modifier.height(12.dp))
                                        Text("No hay suficientes consumos registrados", style = MaterialTheme.typography.bodySmall)
                                    }
                                } else {
                                    val totalExpenseAmount = expenseCategorySums.values.sum()
                                    
                                    // Main Donut Chart centered perfectly, large!
                                    Box(
                                        modifier = Modifier.size(200.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Canvas(modifier = Modifier.fillMaxSize()) {
                                            var currentAngle = -90f
                                            expenseCategorySums.forEach { (catTitle, amount) ->
                                                val category = FinanceCategory.fromString(catTitle)
                                                val sweepAngle = ((amount / totalExpenseAmount) * 360f).toFloat()
                                                drawArc(
                                                    color = category.color,
                                                    startAngle = currentAngle,
                                                    sweepAngle = sweepAngle,
                                                    useCenter = false,
                                                    style = Stroke(width = 30f, cap = StrokeCap.Round)
                                                )
                                                currentAngle += sweepAngle
                                            }
                                        }
                                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                            Text(
                                                text = "Total Gastado",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                            Text(
                                                text = totalExpenseAmount.toCurrencyString(),
                                                style = MaterialTheme.typography.headlineMedium.copy(
                                                    fontWeight = FontWeight.Bold,
                                                    color = MaterialTheme.colorScheme.onSurface
                                                )
                                            )
                                        }
                                    }

                                    Spacer(modifier = Modifier.height(24.dp))

                                    // Category breakdowns lists
                                    Text(
                                        text = "Gastos por categoría",
                                        modifier = Modifier.fillMaxWidth(),
                                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold)
                                    )
                                    Spacer(modifier = Modifier.height(12.dp))

                                    expenseCategorySums.forEach { (catTitle, amount) ->
                                        val category = FinanceCategory.fromString(catTitle)
                                        val percentage = ((amount / totalExpenseAmount) * 100).toInt()
                                        
                                        Column(modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Row(verticalAlignment = Alignment.CenterVertically) {
                                                    Box(modifier = Modifier.size(10.dp).background(category.color, CircleShape))
                                                    Spacer(modifier = Modifier.width(8.dp))
                                                    Text(category.title, style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium))
                                                }
                                                Text(amount.toCurrencyString(), style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold))
                                            }
                                            Spacer(modifier = Modifier.height(4.dp))
                                            LinearProgressIndicator(
                                                progress = { (amount / totalExpenseAmount).toFloat() },
                                                modifier = Modifier.fillMaxWidth().height(6.dp).clip(CircleShape),
                                                color = category.color,
                                                trackColor = MaterialTheme.colorScheme.surfaceVariant
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            2 -> {
                // BILLETERA (Simulated accounts & debit card layout)
                LazyColumn(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding),
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    item {
                        // Custom vector graphic debit card with linear gradient
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(210.dp)
                                .clip(RoundedCornerShape(24.dp))
                                .background(
                                    Brush.linearGradient(
                                        colors = listOf(
                                            MaterialTheme.colorScheme.primary,
                                            MaterialTheme.colorScheme.secondary
                                        )
                                    )
                                )
                                .padding(24.dp)
                        ) {
                            Column(
                                modifier = Modifier.fillMaxSize(),
                                verticalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "Tarjeta Digital",
                                        color = Color.White,
                                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                                    )
                                    Icon(
                                        imageVector = Icons.Default.Star,
                                        contentDescription = null,
                                        tint = Color.White,
                                        modifier = Modifier.size(28.dp)
                                    )
                                }
                                
                                Text(
                                    text = "••••  ••••  ••••  4920",
                                    color = Color.White,
                                    letterSpacing = 2.sp,
                                    style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold)
                                )

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column {
                                        Text("PROPIETARIO", color = Color.White.copy(alpha = 0.6f), style = MaterialTheme.typography.labelSmall)
                                        Text("Lucas García", color = Color.White, style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium))
                                    }
                                    Column(horizontalAlignment = Alignment.End) {
                                        Text("VENCE", color = Color.White.copy(alpha = 0.6f), style = MaterialTheme.typography.labelSmall)
                                        Text("12/28", color = Color.White, style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium))
                                    }
                                }
                            }
                        }
                    }

                    // Linked accounts lists
                    item {
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(20.dp),
                            border = CardDefaults.outlinedCardBorder(enabled = true),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                        ) {
                            Column(
                                modifier = Modifier.fillMaxWidth().padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(16.dp)
                            ) {
                                Text(
                                    text = "Cuentas Enlazadas",
                                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                                )

                                // Wallet 1
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Box(
                                            modifier = Modifier.size(36.dp).clip(CircleShape).background(MaterialTheme.colorScheme.secondaryContainer),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Icon(Icons.Default.Home, null, tint = MaterialTheme.colorScheme.onSecondaryContainer, modifier = Modifier.size(18.dp))
                                        }
                                        Spacer(modifier = Modifier.width(12.dp))
                                        Column {
                                            Text("Banco Principal", style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold))
                                            Text("Cuenta de Ahorros", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        }
                                    }
                                    Text(
                                        text = (netBalance * 0.75).toCurrencyString(),
                                        style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Bold)
                                    )
                                }

                                // Wallet 2
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Box(
                                            modifier = Modifier.size(36.dp).clip(CircleShape).background(MaterialTheme.colorScheme.secondaryContainer),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Icon(Icons.Default.Star, null, tint = MaterialTheme.colorScheme.onSecondaryContainer, modifier = Modifier.size(18.dp))
                                        }
                                        Spacer(modifier = Modifier.width(12.dp))
                                        Column {
                                            Text("Ahorro Inteligente", style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold))
                                            Text("Fondo de Emergencia", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        }
                                    }
                                    Text(
                                        text = (netBalance * 0.25).toCurrencyString(),
                                        style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Bold)
                                    )
                                }
                            }
                        }
                    }
                }
            }

            else -> {
                // AJUSTES Tab contents
                var clearConfirmOpen by remember { mutableStateOf(false) }

                LazyColumn(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding),
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    item {
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(20.dp),
                            border = CardDefaults.outlinedCardBorder(enabled = true),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                        ) {
                            Column(
                                modifier = Modifier.fillMaxWidth().padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Text("Preferencias de la cuenta", style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold))
                                
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text("Moneda Principal", style = MaterialTheme.typography.bodyMedium)
                                    Text("USD ($)", style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold), color = MaterialTheme.colorScheme.primary)
                                }

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text("Idioma", style = MaterialTheme.typography.bodyMedium)
                                    Text("Español", style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold), color = MaterialTheme.colorScheme.primary)
                                }

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text("Notificaciones Push", style = MaterialTheme.typography.bodyMedium)
                                    Switch(checked = true, onCheckedChange = {})
                                }
                            }
                        }
                    }

                    item {
                        // Data Wiping Configuration Box
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(20.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.2f)),
                            border = CardDefaults.outlinedCardBorder(enabled = true).copy(
                                brush = SolidColor(MaterialTheme.colorScheme.error.copy(alpha = 0.4f)),
                                width = 1.dp
                            )
                        ) {
                            Column(
                                modifier = Modifier.fillMaxWidth().padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Text(
                                    text = "Mantenimiento local de datos",
                                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.error)
                                )
                                Text(
                                    text = "Tus registros financieros se guardan de forma segura 100% en una base de datos local SQLite (Room) dentro de tu dispositivo.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    text = "Total transacciones: ${transactions.size}",
                                    style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Bold)
                                )
                                
                                Button(
                                    onClick = { clearConfirmOpen = true },
                                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text("BORRAR TODAS LAS TRANSACCIONES", color = Color.White)
                                }
                            }
                        }
                    }

                    item {
                        // Gemini credits block
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(20.dp),
                            border = CardDefaults.outlinedCardBorder(enabled = true)
                        ) {
                            Column(modifier = Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text("Tecnología Inteligente", style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold))
                                Text(
                                    text = "Impulsado por el modelo de IA Gemini Pro de Google Cloud AI Studio para realizar análisis morfológico de texto libre y clasificar tus transacciones sin necesidad de formularios.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }

                // Delete all transactions confirmation dialog
                if (clearConfirmOpen) {
                    AlertDialog(
                        onDismissRequest = { clearConfirmOpen = false },
                        title = { Text("¿Deseas borrar todo?") },
                        text = { Text("Esta acción eliminará de forma permanente todas tus transacciones de la base de datos local SQLite (Room). No se puede deshacer.") },
                        confirmButton = {
                            TextButton(
                                onClick = {
                                    transactions.forEach { trans ->
                                        viewModel.deleteTransaction(trans)
                                    }
                                    clearConfirmOpen = false
                                }
                            ) {
                                Text("SÍ, BORRAR TODO", color = MaterialTheme.colorScheme.error, fontWeight = FontWeight.Bold)
                            }
                        },
                        dismissButton = {
                            TextButton(onClick = { clearConfirmOpen = false }) {
                                Text("Cancelar")
                            }
                        }
                    )
                }
            }
        }
    }

    // --- Confirmation Dialog for parsed AI content ---
    if (showConfirmationDialog) {
        Dialog(onDismissRequest = { showConfirmationDialog = false }) {
            Card(
                shape = RoundedCornerShape(28.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(8.dp),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surface
                )
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(24.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.CheckCircle, "Listo", tint = Color(0xFF4CAF50), modifier = Modifier.size(28.dp))
                        Spacer(modifier = Modifier.width(10.dp))
                        Text(
                            text = "💡 Interpretado",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                        )
                    }

                    Text(
                        text = "La Inteligencia Artificial extrajo los siguientes datos. Confirma o edita antes de archivar:",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    // Description Field
                    OutlinedTextField(
                        value = confirmedDescription,
                        onValueChange = { confirmedDescription = it },
                        label = { Text("Descripción") },
                        modifier = Modifier.fillMaxWidth()
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        // Amount Field
                        OutlinedTextField(
                            value = confirmedAmount.toString(),
                            onValueChange = { confirmedAmount = it.toDoubleOrNull() ?: 0.0 },
                            label = { Text("Monto ($)") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            modifier = Modifier.weight(1f)
                        )

                        // Date Field
                        OutlinedTextField(
                            value = confirmedDate,
                            onValueChange = { confirmedDate = it },
                            label = { Text("Fecha") },
                            modifier = Modifier.weight(1f)
                        )
                    }

                    // Type switcher
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        FilterChip(
                            selected = confirmedType == "egreso",
                            onClick = { confirmedType = "egreso" },
                            label = { Text("🔴 Gasto") },
                            modifier = Modifier.weight(1f)
                        )
                        FilterChip(
                            selected = confirmedType == "ingreso",
                            onClick = { confirmedType = "ingreso" },
                            label = { Text("🟢 Ingreso") },
                            modifier = Modifier.weight(1f)
                        )
                    }

                    // Category Selector
                    Text("Categoría:", style = MaterialTheme.typography.labelSmall)
                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        FinanceCategory.values().forEach { cat ->
                            FilterChip(
                                selected = confirmedCategory == cat,
                                onClick = { confirmedCategory = cat },
                                label = {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Box(
                                            modifier = Modifier
                                                .size(8.dp)
                                                .background(cat.color, CircleShape)
                                        )
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text(cat.title.take(12) + if (cat.title.length > 12) ".." else "", fontSize = 10.sp)
                                    }
                                }
                            )
                        }
                    }

                    // Confirmation Buttons
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        TextButton(onClick = { showConfirmationDialog = false }) {
                            Text("Cancelar")
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        Button(
                            onClick = {
                                if (confirmedDescription.isNotBlank() && confirmedAmount > 0.0) {
                                    viewModel.insertTransaction(
                                        description = confirmedDescription,
                                        amount = confirmedAmount,
                                        type = confirmedType,
                                        category = confirmedCategory.title,
                                        date = confirmedDate.ifBlank { viewModel.currentDateString }
                                    )
                                    aiInputText = ""
                                    showConfirmationDialog = false
                                }
                            },
                            enabled = confirmedDescription.isNotBlank() && confirmedAmount > 0.0,
                            colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary)
                        ) {
                            Text("Guardar")
                        }
                    }
                }
            }
        }
    }
}

// Float helper for weighting columns gracefully under multiple screen configurations
private fun Int.getVerticalWeight(): Float {
    return this.toFloat()
}
