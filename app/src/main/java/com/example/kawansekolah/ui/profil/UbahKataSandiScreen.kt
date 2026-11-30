package com.example.kawansekolah.ui.profil

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.kawansekolah.demo.DemoAccounts
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun UbahKataSandiScreen(
    onBackClick: () -> Unit
) {
    val coroutineScope = rememberCoroutineScope()

    val currentAuthUser = Firebase.auth.currentUser
    val currentEmail = currentAuthUser?.email ?: ""
    val demoInfo = remember(currentEmail) { DemoAccounts.getDemoAccountInfo(currentEmail) }

    var oldPass by remember { mutableStateOf("") }
    var newPass by remember { mutableStateOf("") }
    var confirmPass by remember { mutableStateOf("") }

    var isOldVisible by remember { mutableStateOf(false) }
    var isNewVisible by remember { mutableStateOf(false) }
    var isConfirmVisible by remember { mutableStateOf(false) }

    var isSuccess by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf("") }
    var isLoading by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding()
            .navigationBarsPadding()
            .imePadding()
    ) {
        TopAppBar(
            title = { Text("Ubah kata sandi", fontWeight = FontWeight.Bold) },
            navigationIcon = {
                IconButton(onClick = onBackClick) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Kembali")
                }
            },
            colors = TopAppBarDefaults.topAppBarColors(
                containerColor = MaterialTheme.colorScheme.background,
                scrolledContainerColor = MaterialTheme.colorScheme.background
            )
        )

        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(20.dp)
        ) {
            OutlinedTextField(
                value = oldPass,
                onValueChange = {
                    oldPass = it
                    errorMessage = ""
                    isSuccess = false
                },
                label = { Text("Kata sandi saat ini") },
                trailingIcon = {
                    IconButton(onClick = { isOldVisible = !isOldVisible }) {
                        Icon(if (isOldVisible) Icons.Default.Visibility else Icons.Default.VisibilityOff, contentDescription = null)
                    }
                },
                visualTransformation = if (isOldVisible) VisualTransformation.None else PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                shape = RoundedCornerShape(12.dp)
            )

            Spacer(modifier = Modifier.height(16.dp))

            OutlinedTextField(
                value = newPass,
                onValueChange = {
                    newPass = it
                    errorMessage = ""
                    isSuccess = false
                },
                label = { Text("Kata sandi baru") },
                trailingIcon = {
                    IconButton(onClick = { isNewVisible = !isNewVisible }) {
                        Icon(if (isNewVisible) Icons.Default.Visibility else Icons.Default.VisibilityOff, contentDescription = null)
                    }
                },
                visualTransformation = if (isNewVisible) VisualTransformation.None else PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                shape = RoundedCornerShape(12.dp)
            )

            Spacer(modifier = Modifier.height(16.dp))

            OutlinedTextField(
                value = confirmPass,
                onValueChange = {
                    confirmPass = it
                    errorMessage = ""
                    isSuccess = false
                },
                label = { Text("Ulangi kata sandi baru") },
                trailingIcon = {
                    IconButton(onClick = { isConfirmVisible = !isConfirmVisible }) {
                        Icon(if (isConfirmVisible) Icons.Default.Visibility else Icons.Default.VisibilityOff, contentDescription = null)
                    }
                },
                visualTransformation = if (isConfirmVisible) VisualTransformation.None else PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                shape = RoundedCornerShape(12.dp)
            )

            Spacer(modifier = Modifier.height(12.dp))

            Text(
                text = "Minimal 8 karakter, kombinasi huruf dan angka.",
                fontSize = 11.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            if (errorMessage.isNotBlank()) {
                Spacer(modifier = Modifier.height(12.dp))
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.errorContainer,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = errorMessage,
                        fontWeight = FontWeight.Bold,
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onErrorContainer,
                        modifier = Modifier.padding(12.dp)
                    )
                }
            }

            if (isSuccess) {
                Spacer(modifier = Modifier.height(12.dp))
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.primaryContainer,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "✅ Kata sandi berhasil diperbarui!",
                        fontWeight = FontWeight.Bold,
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.padding(12.dp)
                    )
                }
            }
        }

        Button(
            onClick = {
                errorMessage = ""
                isSuccess = false

                if (oldPass.isBlank()) {
                    errorMessage = "Kata sandi saat ini tidak boleh kosong."
                    return@Button
                }

                if (demoInfo != null && oldPass != demoInfo.password) {
                    errorMessage = "Kata sandi saat ini tidak sesuai."
                    return@Button
                }

                val hasValidLength = newPass.length >= 8
                val hasDigit = newPass.any { it.isDigit() }
                val hasLetter = newPass.any { it.isLetter() }

                if (!hasValidLength || !hasDigit || !hasLetter) {
                    errorMessage = "Kata sandi baru minimal 8 karakter dengan kombinasi huruf dan angka."
                    return@Button
                }

                if (newPass != confirmPass) {
                    errorMessage = "Konfirmasi kata sandi baru tidak cocok."
                    return@Button
                }

                isLoading = true
                coroutineScope.launch {
                    try {
                        if (currentAuthUser != null) {
                            currentAuthUser.updatePassword(newPass).await()
                        }
                        if (currentEmail.isNotBlank()) {
                            DemoAccounts.updateDemoPassword(currentEmail, newPass)
                        }
                        isSuccess = true
                        oldPass = ""
                        newPass = ""
                        confirmPass = ""
                    } catch (e: Exception) {
                        if (demoInfo != null && currentEmail.isNotBlank()) {
                            DemoAccounts.updateDemoPassword(currentEmail, newPass)
                            isSuccess = true
                            oldPass = ""
                            newPass = ""
                            confirmPass = ""
                        } else {
                            errorMessage = "Gagal memperbarui kata sandi: ${e.message}"
                        }
                    } finally {
                        isLoading = false
                    }
                }
            },
            enabled = !isLoading,
            modifier = Modifier
                .fillMaxWidth()
                .padding(20.dp)
                .height(50.dp),
            shape = RoundedCornerShape(12.dp)
        ) {
            if (isLoading) {
                CircularProgressIndicator(modifier = Modifier.size(20.dp), color = MaterialTheme.colorScheme.onPrimary, strokeWidth = 2.dp)
            } else {
                Text("Simpan kata sandi", fontWeight = FontWeight.Bold, fontSize = 15.sp)
            }
        }
    }
}
