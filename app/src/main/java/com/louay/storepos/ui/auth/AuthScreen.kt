package com.louay.storepos.ui.auth

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Phone
import androidx.compose.material.icons.filled.Storefront
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.louay.storepos.data.session.SessionRepository
import com.louay.storepos.ui.components.GradientButton
import com.louay.storepos.ui.components.PremiumCard
import com.louay.storepos.ui.components.PremiumTextField
import com.louay.storepos.ui.components.primaryGradient
import com.louay.storepos.util.Numbers
import kotlinx.coroutines.launch

/**
 * Fake auth, fully local: first run registers the shop (name + owner phone + optional PIN),
 * later runs just unlock. The shop identity is printed on every invoice — the product's core feature.
 */
@Composable
fun AuthScreen(sessionRepository: SessionRepository) {
    val session by sessionRepository.session.collectAsStateWithLifecycle(initialValue = null)
    val scope = rememberCoroutineScope()

    var storeName by remember { mutableStateOf("") }
    var phone by remember { mutableStateOf("") }
    var pin by remember { mutableStateOf("") }
    var enteredPin by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }

    val current = session
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        // Gradient backdrop band
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(300.dp)
                .background(primaryGradient())
        )
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Spacer(Modifier.height(64.dp))
            // App glyph in a gradient tile
            Box(
                modifier = Modifier
                    .size(84.dp)
                    .clip(RoundedCornerShape(24.dp))
                    .background(Color.White.copy(alpha = 0.18f)),
                contentAlignment = Alignment.Center
            ) {
                Box(
                    modifier = Modifier
                        .size(64.dp)
                        .clip(RoundedCornerShape(18.dp))
                        .background(Color.White),
                    contentAlignment = Alignment.Center
                ) {
                    androidx.compose.material3.Icon(
                        Icons.Filled.Storefront, contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(36.dp)
                    )
                }
            }
            Spacer(Modifier.height(16.dp))
            Text(
                "متجري POS",
                style = MaterialTheme.typography.headlineLarge,
                color = Color.White,
                fontWeight = FontWeight.Bold
            )
            Text(
                "محاسبة ومخزون متجرك — بلا إنترنت",
                style = MaterialTheme.typography.bodyMedium,
                color = Color.White.copy(alpha = 0.85f)
            )
            Spacer(Modifier.height(28.dp))

            PremiumCard(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(24.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    if (current == null) {
                        Text("لحظة…", style = MaterialTheme.typography.titleMedium)
                    } else if (!current.hasProfile) {
                        Text("إعداد متجرك", style = MaterialTheme.typography.titleLarge)
                        Text(
                            "هذه البيانات تظهر في ترويسة كل فاتورة تصدرها.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        PremiumTextField(
                            value = storeName,
                            onValueChange = { storeName = it; error = null },
                            label = "اسم المحل التجاري",
                            leadingIcon = Icons.Filled.Storefront
                        )
                        PremiumTextField(
                            value = phone,
                            onValueChange = { phone = Numbers.sanitizePhone(it); error = null },
                            label = "رقم هاتف صاحب المحل",
                            leadingIcon = Icons.Filled.Phone,
                            keyboardType = KeyboardType.Phone
                        )
                        PremiumTextField(
                            value = pin,
                            onValueChange = {
                                pin = Numbers.sanitizeInteger(it).take(4); error = null
                            },
                            label = "رمز PIN (اختياري — 4 أرقام)",
                            leadingIcon = Icons.Filled.Lock,
                            keyboardType = KeyboardType.NumberPassword,
                            isPassword = true
                        )
                        error?.let {
                            Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium)
                        }
                        GradientButton(
                            text = "إنشاء المتجر والدخول",
                            onClick = {
                                when {
                                    storeName.isBlank() -> error = "أدخل اسم المحل التجاري"
                                    !Numbers.isValidPhone(phone) ->
                                        error = "أدخل رقم هاتف صحيح (7 إلى 15 رقمًا)"
                                    pin.isNotEmpty() && pin.length != 4 ->
                                        error = "رمز PIN يجب أن يكون 4 أرقام أو اتركه فارغًا"
                                    else -> scope.launch {
                                        sessionRepository.setupProfile(storeName.trim(), phone, pin)
                                    }
                                }
                            },
                            modifier = Modifier.fillMaxWidth()
                        )
                    } else {
                        Text("أهلاً بعودتك", style = MaterialTheme.typography.titleLarge)
                        Text(
                            current.storeName,
                            style = MaterialTheme.typography.headlineMedium,
                            color = MaterialTheme.colorScheme.primary
                        )
                        if (current.pin.isNotEmpty()) {
                            PremiumTextField(
                                value = enteredPin,
                                onValueChange = {
                                    enteredPin = Numbers.sanitizeInteger(it).take(4); error = null
                                },
                                label = "رمز PIN",
                                leadingIcon = Icons.Filled.Lock,
                                keyboardType = KeyboardType.NumberPassword,
                                isPassword = true
                            )
                        }
                        error?.let {
                            Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium)
                        }
                        GradientButton(
                            text = "دخول",
                            onClick = {
                                if (current.pin.isNotEmpty() && enteredPin != current.pin) {
                                    error = "رمز PIN غير صحيح"
                                } else {
                                    scope.launch { sessionRepository.unlock() }
                                }
                            },
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            }
            Spacer(Modifier.height(28.dp))
            Text(
                "طُوِّر بواسطة لؤي خالد",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(24.dp))
        }
    }
}
