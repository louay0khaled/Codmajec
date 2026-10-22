package com.louay.storepos.ui.customers

import android.content.Intent
import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.FileDownload
import androidx.compose.material.icons.filled.People
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.Phone
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.louay.storepos.AppContainer
import com.louay.storepos.data.local.CustomerEntity
import com.louay.storepos.data.repo.ExportRepository
import com.louay.storepos.data.repo.ExportedFile
import com.louay.storepos.data.repo.StoreRepository
import com.louay.storepos.ui.components.CustomerFormDialog
import com.louay.storepos.ui.components.EmptyState
import com.louay.storepos.ui.components.PremiumCard
import com.louay.storepos.util.CrashTrap
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.launch

class CustomersViewModel(
    private val storeRepository: StoreRepository,
    private val exportRepository: ExportRepository
) : ViewModel() {
    // Hardened with the crash trap: a DAO throw degrades to an empty list + recorded
    // evidence instead of an uncaught flow exception killing the process.
    val customers = storeRepository.observeCustomers()
        .catch { e ->
            if (e is CancellationException) throw e
            CrashTrap.recordNonFatal(e, "customers_list")
            emit(emptyList())
        }

    fun save(customer: CustomerEntity) {
        viewModelScope.launch {
            if (customer.id == 0L) storeRepository.addCustomer(customer)
            else storeRepository.updateCustomer(customer)
        }
    }

    fun delete(customer: CustomerEntity) {
        viewModelScope.launch { storeRepository.deleteCustomer(customer) }
    }

    suspend fun exportCustomers(): ExportedFile = exportRepository.exportCustomers()
}

@Composable
fun CustomersScreen(
    container: AppContainer,
    onOpenCustomer: (Long) -> Unit
) {
    val viewModel: CustomersViewModel = viewModel(factory = viewModelFactory {
        initializer { CustomersViewModel(container.storeRepository, container.exportRepository) }
    })
    val customers by viewModel.customers.collectAsStateWithLifecycle(initialValue = emptyList())
    var query by remember { mutableStateOf("") }
    var editing by remember { mutableStateOf<CustomerEntity?>(null) }
    var showDialog by remember { mutableStateOf(false) }
    var exporting by remember { mutableStateOf(false) }
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    val filtered = remember(customers, query) {
        if (query.isBlank()) customers
        else customers.filter {
            it.name.contains(query.trim(), ignoreCase = true) || it.phone.contains(query.trim())
        }
    }

    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize()) {
            Row(
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    placeholder = { Text("ابحث بالاسم أو الرقم…") },
                    leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.weight(1f)
                )
                if (exporting) {
                    CircularProgressIndicator(Modifier.size(28.dp))
                } else {
                    IconButton(onClick = {
                        exporting = true
                        scope.launch {
                            runCatching { viewModel.exportCustomers() }
                                .onSuccess { exported ->
                                    Toast.makeText(
                                        context,
                                        "تم حفظ ملف الإكسل في ${exported.downloadsLabel}",
                                        Toast.LENGTH_LONG
                                    ).show()
                                    val intent = container.exportRepository.shareIntent(exported.file)
                                    context.startActivity(Intent.createChooser(intent, "مشاركة ملف الزبائن"))
                                }
                                .onFailure {
                                    Toast.makeText(context, "فشل التصدير: ${it.message}", Toast.LENGTH_LONG).show()
                                }
                            exporting = false
                        }
                    }) {
                        Icon(Icons.Filled.FileDownload, contentDescription = "تصدير إكسل")
                    }
                }
            }
            if (customers.isEmpty()) {
                EmptyState(
                    icon = Icons.Filled.People,
                    title = "لا زبائن بعد",
                    hint = "أضف زبائنك الدائمين لتتبع ديونهم وفواتيرهم بسهولة.",
                    modifier = Modifier.weight(1f)
                )
            } else if (filtered.isEmpty()) {
                EmptyState(
                    icon = Icons.Filled.Search,
                    title = "لا نتائج",
                    hint = "لا يوجد زبون يطابق هذا البحث.",
                    modifier = Modifier.weight(1f)
                )
            } else {
                LazyColumn(
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    items(filtered, key = { it.id }, contentType = { "customer_row" }) { customer ->
                        PremiumCard(onClick = { onOpenCustomer(customer.id) }) {
                            Row(
                                Modifier.padding(16.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(Modifier.weight(1f)) {
                                    Text(
                                        customer.name,
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Icon(
                                            Icons.Filled.Phone, contentDescription = null,
                                            modifier = Modifier.height(14.dp),
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                        Text(
                                            " " + customer.phone,
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                                IconButton(onClick = { editing = customer; showDialog = true }) {
                                    Icon(Icons.Filled.Edit, contentDescription = "تعديل")
                                }
                            }
                        }
                    }
                }
            }
        }
        FloatingActionButton(
            onClick = { editing = null; showDialog = true },
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(16.dp)
        ) {
            Icon(Icons.Filled.PersonAdd, contentDescription = "إضافة زبون")
        }
    }

    if (showDialog) {
        CustomerFormDialog(
            initial = editing,
            onDismiss = { showDialog = false },
            onSave = { customer ->
                viewModel.save(customer)
                showDialog = false
            },
            onDelete = editing?.let { customer ->
                {
                    container.soundManager.play(com.louay.storepos.util.SoundEvent.DELETE)
                    viewModel.delete(customer)
                    showDialog = false
                }
            }
        )
    }
}
