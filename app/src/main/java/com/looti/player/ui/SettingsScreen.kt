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
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.platform.LocalContext
import androidx.fragment.app.FragmentActivity
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import com.looti.player.data.ProfileDao
import com.looti.player.data.ProfileEntity
import java.util.concurrent.Executor
import java.util.UUID
import com.looti.player.data.SettingsStore
import kotlinx.coroutines.launch

@Composable
fun SettingsScreen(
    showAdminPanel: Boolean = false,
    onCloseAdminPanel: () -> Unit = {},
    profileDao: ProfileDao? = null,
    onAdminUnlockedChanged: (Boolean) -> Unit = {}
) {
    val context = LocalContext.current
    val store = remember(context) { SettingsStore(context) }
    val ageConfirmed by store.ageConfirmed.collectAsState(initial = false)
    val hasPin by store.hasAdminPin.collectAsState(initial = false)
    val scope = rememberCoroutineScope()
    val activity = context as? FragmentActivity
    val profiles by (profileDao?.observeProfiles() ?: kotlinx.coroutines.flow.flowOf(emptyList())).collectAsState(initial = emptyList())
    var newProfileName by remember { mutableStateOf("") }
    var biometricMessage by remember { mutableStateOf<String?>(null) }

    var newPin by remember { mutableStateOf("") }
    var confirmPin by remember { mutableStateOf("") }
    var loginPin by remember { mutableStateOf("") }
    var unlocked by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }

    LaunchedEffect(unlocked, showAdminPanel) { onAdminUnlockedChanged(unlocked && showAdminPanel) }
    LaunchedEffect(showAdminPanel) { if (!showAdminPanel) unlocked = false }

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
                    if (activity != null && BiometricManager.from(context).canAuthenticate(BiometricManager.Authenticators.BIOMETRIC_STRONG) == BiometricManager.BIOMETRIC_SUCCESS) {
                        Button(
                            onClick = {
                                val prompt = BiometricPrompt(activity, context.mainExecutor, object : BiometricPrompt.AuthenticationCallback() {
                                    override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                                        unlocked = true
                                        biometricMessage = "ورود مدیر با اثر انگشت موفق بود."
                                    }
                                    override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                                        biometricMessage = "احراز هویت انجام نشد: $errString"
                                    }
                                    override fun onAuthenticationFailed() {
                                        biometricMessage = "اثر انگشت شناسایی نشد؛ دوباره تلاش کن."
                                    }
                                })
                                prompt.authenticate(
                                    BiometricPrompt.PromptInfo.Builder()
                                        .setTitle("ورود مدیر Looti")
                                        .setSubtitle("یا با PIN وارد شو")
                                        .setNegativeButtonText("انصراف")
                                        .build()
                                )
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) { Text("ورود مدیر با اثر انگشت") }
                    }
                    biometricMessage?.let { Text(it, color = MaterialTheme.colorScheme.primary) }
                } else {
                    Text("دسترسی مدیریت فعال است.")
                    Text("PIN به‌صورت متن خام ذخیره نمی‌شود؛ از نمک تصادفی و PBKDF2-HMAC-SHA256 استفاده می‌شود.")
                    if (activity != null && BiometricManager.from(context).canAuthenticate(BiometricManager.Authenticators.BIOMETRIC_STRONG) == BiometricManager.BIOMETRIC_SUCCESS) {
                        Button(
                            onClick = {
                                val executor: Executor = context.mainExecutor
                                val prompt = BiometricPrompt(activity, executor, object : BiometricPrompt.AuthenticationCallback() {
                                    override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                                        biometricMessage = "اثر انگشت تأیید شد."
                                    }
                                    override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                                        biometricMessage = "احراز هویت انجام نشد: $errString"
                                    }
                                    override fun onAuthenticationFailed() {
                                        biometricMessage = "اثر انگشت شناسایی نشد؛ دوباره تلاش کن."
                                    }
                                })
                                prompt.authenticate(
                                    BiometricPrompt.PromptInfo.Builder()
                                        .setTitle("تأیید مدیر Looti")
                                        .setSubtitle("برای تأیید دسترسی مدیریتی از اثر انگشت استفاده کن")
                                        .setNegativeButtonText("انصراف")
                                        .build()
                                )
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) { Text("تأیید مدیر با اثر انگشت") }
                    } else {
                        Text("اثر انگشت قوی روی این دستگاه در دسترس نیست؛ ورود با PIN فعال می‌ماند.", style = MaterialTheme.typography.bodySmall)
                    }
                    biometricMessage?.let { Text(it, color = MaterialTheme.colorScheme.primary) }
                    if (profileDao != null) {
                        Spacer(Modifier.height(8.dp))
                        Text("مدیریت پروفایل‌های محلی", style = MaterialTheme.typography.titleMedium)
                        Text("پروفایل‌ها فقط روی همین دستگاه ذخیره می‌شوند. هر پروفایل فهرست ویدئوهای شخصی جداگانه خواهد داشت.", style = MaterialTheme.typography.bodySmall)
                        OutlinedTextField(
                            value = newProfileName,
                            onValueChange = { newProfileName = it.take(32) },
                            modifier = Modifier.fillMaxWidth(),
                            label = { Text("نام پروفایل جدید") },
                            singleLine = true
                        )
                        Button(
                            enabled = newProfileName.isNotBlank(),
                            onClick = {
                                val name = newProfileName.trim()
                                scope.launch {
                                    runCatching {
                                        profileDao.insert(
                                            ProfileEntity(
                                                id = UUID.randomUUID().toString(),
                                                name = name,
                                                role = ProfileEntity.ROLE_USER
                                            )
                                        )
                                    }.onSuccess {
                                        newProfileName = ""
                                        message = "پروفایل ساخته شد."
                                    }.onFailure {
                                        message = "ساخت پروفایل ناموفق بود."
                                    }
                                }
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) { Text("ایجاد پروفایل") }
                        profiles.filter { it.role == ProfileEntity.ROLE_USER }.forEach { profile ->
                            androidx.compose.foundation.layout.Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = androidx.compose.foundation.layout.Arrangement.SpaceBetween,
                                verticalAlignment = androidx.compose.ui.Alignment.CenterVertically
                            ) {
                                Text(profile.name, modifier = Modifier.weight(1f))
                                TextButton(onClick = {
                                    scope.launch {
                                        profileDao.deleteUserProfile(profile.id)
                                        message = "پروفایل و فهرست رسانه‌های شخصی آن حذف شد."
                                    }
                                }) { Text("حذف") }
                            }
                        }
                    }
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
                    Button(onClick = { unlocked = false; onAdminUnlockedChanged(false) }, modifier = Modifier.fillMaxWidth()) {
                        Text("قفل‌کردن پنل")
                    }
                }
                message?.let { Text(it, color = MaterialTheme.colorScheme.primary) }
                Button(onClick = { unlocked = false; onAdminUnlockedChanged(false); loginPin = ""; onCloseAdminPanel() }, modifier = Modifier.fillMaxWidth()) {
                    Text("بستن پنل مدیریت")
                }
            }
        }
        }
        Text("Looti Player • نسخه 1.0.0", style = MaterialTheme.typography.bodySmall)
    }
}
