package com.looti.player.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.platform.LocalContext
import com.looti.player.data.SettingsStore
import kotlinx.coroutines.launch

@Composable
fun SettingsScreen(
    showAdminPanel: Boolean = false,
    onCloseAdminPanel: () -> Unit = {}
) {
    val context = LocalContext.current
    val store = remember(context) { SettingsStore(context) }
    val ageConfirmed by store.ageConfirmed.collectAsState(initial = false)
    val hasPin by store.hasAdminPin.collectAsState(initial = false)
    val scope = rememberCoroutineScope()

    var newPin by remember { mutableStateOf("") }
    var confirmPin by remember { mutableStateOf("") }
    var loginPin by remember { mutableStateOf("") }
    var unlocked by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier.fillMaxWidth().padding(bottom = 24.dp).verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface), shape = MaterialTheme.shapes.extraLarge, elevation = CardDefaults.cardElevation(defaultElevation = 3.dp)) {
            Column(Modifier.fillMaxWidth().padding(16.dp)) {
                Text("تأیید شرایط سنی", style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(8.dp))
                Text("اگر شرایط سنی محتوایی را که استفاده می‌کنید دارید، تأیید خود را ثبت کنید.")
                Spacer(Modifier.height(8.dp))
                androidx.compose.foundation.layout.Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(if (ageConfirmed) "تأیید ثبت شده" else "هنوز تأیید نشده")
                    Switch(
                        checked = ageConfirmed,
                        onCheckedChange = { value ->
                            scope.launch { store.setAgeConfirmed(value) }
                        }
                    )
                }
                Text(
                    "این گزینه صرفاً ثبت انتخاب شماست و احراز هویت یا بررسی قانونی سن محسوب نمی‌شود.",
                    style = MaterialTheme.typography.bodySmall
                )
            }
        }

        if (showAdminPanel) {
        Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface), shape = MaterialTheme.shapes.extraLarge, elevation = CardDefaults.cardElevation(defaultElevation = 3.dp)) {
            Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("پنل مدیریت", style = MaterialTheme.typography.titleMedium)
                if (!hasPin) {
                    Text("برای فعال‌کردن دسترسی مدیریت، یک PIN عددی ۶ تا ۱۲ رقمی بسازید.")
                    OutlinedTextField(
                        value = newPin, onValueChange = { newPin = it.filter { ch -> ch in '0'..'9' }.take(12) },
                        modifier = Modifier.fillMaxWidth(), label = { Text("PIN جدید") },
                        visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                        singleLine = true
                    )
                    OutlinedTextField(
                        value = confirmPin, onValueChange = { confirmPin = it.filter { ch -> ch in '0'..'9' }.take(12) },
                        modifier = Modifier.fillMaxWidth(), label = { Text("تکرار PIN") },
                        visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                        singleLine = true
                    )
                    Button(
                        enabled = !busy && newPin.length in 6..12 && newPin == confirmPin,
                        onClick = {
                            busy = true
                            scope.launch {
                                runCatching { store.setAdminPin(newPin) }
                                    .onSuccess {
                                        message = "PIN مدیر با موفقیت ثبت شد."
                                        newPin = ""
                                        confirmPin = ""
                                        unlocked = true
                                    }
                                    .onFailure { message = "ثبت PIN ناموفق بود." }
                                busy = false
                            }
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) { Text(if (busy) "در حال ثبت..." else "ساخت PIN مدیر") }
                } else if (!unlocked) {
                    Text("برای ورود به پنل مدیریت، PIN خود را وارد کنید.")
                    OutlinedTextField(
                        value = loginPin, onValueChange = { loginPin = it.filter { ch -> ch in '0'..'9' }.take(12) },
                        modifier = Modifier.fillMaxWidth(), label = { Text("PIN مدیر") },
                        visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                        singleLine = true
                    )
                    Button(
                        enabled = !busy && loginPin.length in 6..12,
                        onClick = {
                            busy = true
                            scope.launch {
                                unlocked = runCatching { store.verifyAdminPin(loginPin) }.getOrDefault(false)
                                message = if (unlocked) "ورود موفق بود." else "PIN نادرست است."
                                loginPin = ""
                                busy = false
                            }
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) { Text(if (busy) "در حال بررسی..." else "ورود به پنل") }
                } else {
                    Text("دسترسی مدیریت فعال است.")
                    Text("PIN به‌صورت متن خام ذخیره نمی‌شود؛ از نمک تصادفی و PBKDF2-HMAC-SHA256 استفاده می‌شود.")
                    OutlinedTextField(
                        value = newPin, onValueChange = { newPin = it.filter { ch -> ch in '0'..'9' }.take(12) },
                        modifier = Modifier.fillMaxWidth(), label = { Text("PIN جدید") },
                        visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                        singleLine = true
                    )
                    OutlinedTextField(
                        value = confirmPin, onValueChange = { confirmPin = it.filter { ch -> ch in '0'..'9' }.take(12) },
                        modifier = Modifier.fillMaxWidth(), label = { Text("تکرار PIN جدید") },
                        visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                        singleLine = true
                    )
                    Button(
                        enabled = !busy && newPin.length in 6..12 && newPin == confirmPin,
                        onClick = {
                            busy = true
                            scope.launch {
                                runCatching { store.setAdminPin(newPin) }
                                    .onSuccess {
                                        message = "PIN جدید ذخیره شد."
                                        newPin = ""
                                        confirmPin = ""
                                    }
                                    .onFailure { message = "تغییر PIN ناموفق بود." }
                                busy = false
                            }
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) { Text("تغییر PIN مدیر") }
                    Button(onClick = { unlocked = false }, modifier = Modifier.fillMaxWidth()) {
                        Text("قفل‌کردن پنل")
                    }
                }
                message?.let { Text(it, color = MaterialTheme.colorScheme.primary) }
                Button(onClick = { unlocked = false; loginPin = ""; onCloseAdminPanel() }, modifier = Modifier.fillMaxWidth()) {
                    Text("بستن پنل مدیریت")
                }
            }
        }
        }
        Text("Looti Player • نسخه 1.0.0", style = MaterialTheme.typography.bodySmall)
    }
}
