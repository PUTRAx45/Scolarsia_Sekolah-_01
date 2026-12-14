package com.example.kawansekolah.ui.login

import android.widget.Toast
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.kawansekolah.R
import com.example.kawansekolah.data.model.User
import com.example.kawansekolah.data.model.UserRole
import com.example.kawansekolah.data.repository.AdminRegistrationRepository
import com.example.kawansekolah.data.repository.AuthRepository
import com.example.kawansekolah.ui.theme.PrimaryBlue
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AdminAuthScreen(
    initialMode: String = "login", // "register" or "login"
    onBackToRoleSelection: () -> Unit = {},
    onLoginSuccessUser: (User) -> Unit = {}
) {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()

    var activeTab by remember(initialMode) { mutableStateOf(if (initialMode == "register") 0 else 1) } // 0: Daftar, 1: Masuk

    // Mode Daftar fields
    var namaSekolah by remember { mutableStateOf("") }
    var namaAdmin by remember { mutableStateOf("") }
    var emailRegister by remember { mutableStateOf("") }
    var passRegister by remember { mutableStateOf("") }
    var showPassRegister by remember { mutableStateOf(false) }

    // Mode Masuk fields
    var emailLogin by remember { mutableStateOf("") }
    var passLogin by remember { mutableStateOf("") }
    var showPassLogin by remember { mutableStateOf(false) }

    var isLoading by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var isPendingApproval by remember { mutableStateOf(false) }
    var pendingSchoolName by remember { mutableStateOf("") }

    var showResetDialog by remember { mutableStateOf(false) }
    var resetEmailInput by remember { mutableStateOf("") }
    var isSendingReset by remember { mutableStateOf(false) }

    fun validateRegisterForm(): String? {
        if (namaSekolah.isBlank() || namaAdmin.isBlank() || emailRegister.isBlank() || passRegister.isBlank()) {
            return "Mohon lengkapi semua kolom pendaftaran."
        }
        if (!android.util.Patterns.EMAIL_ADDRESS.matcher(emailRegister.trim()).matches()) {
            return "Format email admin tidak valid."
        }
        if (passRegister.trim().length < 8) {
            return "Kata sandi minimal 8 karakter."
        }
        return null
    }

    fun validateLoginForm(): String? {
        if (emailLogin.isBlank() || passLogin.isBlank()) {
            return "Mohon isi email dan kata sandi admin."
        }
        if (!android.util.Patterns.EMAIL_ADDRESS.matcher(emailLogin.trim()).matches()) {
            return "Format email admin tidak valid."
        }
        return null
    }

    if (isPendingApproval) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
                .statusBarsPadding()
                .padding(24.dp),
            contentAlignment = Alignment.Center
        ) {
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
            ) {
                Column(
                    modifier = Modifier.padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = "⏳ Pendaftaran Menunggu Persetujuan",
                        fontWeight = FontWeight.Bold,
                        fontSize = 18.sp,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    Text(
                        text = if (pendingSchoolName.isNotBlank())
                            "Permintaan pendaftaran untuk '$pendingSchoolName' telah diterima. Mohon tunggu persetujuan administrator sebelum Anda dapat masuk ke dashboard."
                        else
                            "Pendaftaran akun admin sekolah Anda masih dalam proses peninjauan. Mohon tunggu persetujuan administrator.",
                        fontSize = 13.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(20.dp))
                    Button(
                        onClick = {
                            isPendingApproval = false
                            activeTab = 1
                        },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = PrimaryBlue)
                    ) {
                        Text("Kembali ke Halaman Masuk", fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
        return
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding()
            .navigationBarsPadding()
            .imePadding()
    ) {
        TopAppBar(
            title = { Text("Autentikasi Admin", fontWeight = FontWeight.Bold) },
            navigationIcon = {
                IconButton(onClick = onBackToRoleSelection) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Kembali ke Pilih Peran")
                }
            },
            colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background)
        )

        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp, vertical = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // Header: App Icon, "Scolarsia", Badge "Admin sekolah"
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center
            ) {
                Image(
                    painter = painterResource(id = R.drawable.logo_scolarsia),
                    contentDescription = "Logo Aplikasi",
                    modifier = Modifier.size(36.dp).clip(CircleShape)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "Scolarsia",
                    fontSize = 22.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onBackground
                )
                Spacer(modifier = Modifier.width(8.dp))
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = Color(0xFFEFF6FF)
                ) {
                    Text(
                        text = "Admin sekolah",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = PrimaryBlue,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(20.dp))

            // Segmented Tab Control ("Daftar sekolah" | "Masuk")
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp),
                shape = RoundedCornerShape(24.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
            ) {
                Row(
                    modifier = Modifier.fillMaxSize().padding(4.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .clip(RoundedCornerShape(20.dp))
                            .background(if (activeTab == 0) MaterialTheme.colorScheme.surface else Color.Transparent)
                            .clickable {
                                activeTab = 0
                                errorMessage = null
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "Daftar sekolah",
                            fontSize = 13.sp,
                            fontWeight = if (activeTab == 0) FontWeight.Bold else FontWeight.Medium,
                            color = if (activeTab == 0) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .clip(RoundedCornerShape(20.dp))
                            .background(if (activeTab == 1) MaterialTheme.colorScheme.surface else Color.Transparent)
                            .clickable {
                                activeTab = 1
                                errorMessage = null
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "Masuk",
                            fontSize = 13.sp,
                            fontWeight = if (activeTab == 1) FontWeight.Bold else FontWeight.Medium,
                            color = if (activeTab == 1) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(24.dp))

            if (activeTab == 0) {
                // MODE DAFTAR SEKOLAH
                Text(
                    text = "Daftar Admin Sekolah",
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onBackground
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "Daftarkan sekolahmu untuk mulai mengelola akun",
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                Spacer(modifier = Modifier.height(20.dp))

                OutlinedTextField(
                    value = namaSekolah,
                    onValueChange = { namaSekolah = it },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("Nama sekolah") },
                    placeholder = { Text("Contoh: SMA Scolarsia") },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp)
                )

                Spacer(modifier = Modifier.height(12.dp))

                OutlinedTextField(
                    value = namaAdmin,
                    onValueChange = { namaAdmin = it },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("Nama admin") },
                    placeholder = { Text("Nama lengkap") },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp)
                )

                Spacer(modifier = Modifier.height(12.dp))

                OutlinedTextField(
                    value = emailRegister,
                    onValueChange = { emailRegister = it },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("Email admin") },
                    placeholder = { Text("admin@sekolah.sch.id") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                    shape = RoundedCornerShape(12.dp)
                )

                Spacer(modifier = Modifier.height(12.dp))

                OutlinedTextField(
                    value = passRegister,
                    onValueChange = { passRegister = it },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("Kata sandi") },
                    singleLine = true,
                    visualTransformation = if (showPassRegister) VisualTransformation.None else PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                    trailingIcon = {
                        IconButton(onClick = { showPassRegister = !showPassRegister }) {
                            Icon(
                                imageVector = if (showPassRegister) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                                contentDescription = if (showPassRegister) "Sembunyikan Kata Sandi" else "Tampilkan Kata Sandi"
                            )
                        }
                    },
                    shape = RoundedCornerShape(12.dp)
                )

                if (errorMessage != null) {
                    Spacer(modifier = Modifier.height(12.dp))
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.errorContainer,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = errorMessage!!,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(12.dp)
                        )
                    }
                }

                Spacer(modifier = Modifier.height(20.dp))

                Button(
                    onClick = {
                        errorMessage = null
                        val err = validateRegisterForm()
                        if (err != null) {
                            errorMessage = "⚠️ $err"
                            return@Button
                        }

                        isLoading = true
                        coroutineScope.launch {
                            val res = AdminRegistrationRepository.registerSchool(
                                namaSekolah = namaSekolah,
                                namaAdmin = namaAdmin,
                                email = emailRegister,
                                pass = passRegister
                            )

                            if (res.isSuccess) {
                                pendingSchoolName = namaSekolah
                                isPendingApproval = true
                                namaSekolah = ""
                                namaAdmin = ""
                                emailRegister = ""
                                passRegister = ""
                            } else {
                                val exMsg = res.exceptionOrNull()?.message.orEmpty()
                                errorMessage = when {
                                    exMsg.contains("email-already-in-use", ignoreCase = true) || exMsg.contains("already exists", ignoreCase = true) ->
                                        "❌ Email ini sudah terdaftar di sistem. Silakan gunakan email lain atau masuk."
                                    exMsg.contains("network", ignoreCase = true) ->
                                        "❌ Gagal terhubung ke jaringan. Periksa koneksi internet Anda."
                                    else -> "❌ Gagal mendaftarkan sekolah: $exMsg"
                                }
                            }
                            isLoading = false
                        }
                    },
                    enabled = !isLoading,
                    modifier = Modifier.fillMaxWidth().height(48.dp),
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = PrimaryBlue)
                ) {
                    if (isLoading) {
                        CircularProgressIndicator(modifier = Modifier.size(20.dp), color = Color.White)
                    } else {
                        Text("Daftarkan sekolah", fontWeight = FontWeight.Bold, fontSize = 14.sp)
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                Text(
                    text = "Setelah terdaftar, kamu bisa mendaftarkan akun guru, siswa, dan orang tua.",
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                // MODE MASUK
                Text(
                    text = "Masuk Admin Sekolah",
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onBackground
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "Kelola akun dan data akademik sekolah",
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                Spacer(modifier = Modifier.height(20.dp))

                OutlinedTextField(
                    value = emailLogin,
                    onValueChange = { emailLogin = it },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("Email admin") },
                    placeholder = { Text("admin@sekolah.sch.id") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                    shape = RoundedCornerShape(12.dp)
                )

                Spacer(modifier = Modifier.height(12.dp))

                OutlinedTextField(
                    value = passLogin,
                    onValueChange = { passLogin = it },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("Kata sandi") },
                    singleLine = true,
                    visualTransformation = if (showPassLogin) VisualTransformation.None else PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                    trailingIcon = {
                        IconButton(onClick = { showPassLogin = !showPassLogin }) {
                            Icon(
                                imageVector = if (showPassLogin) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                                contentDescription = if (showPassLogin) "Sembunyikan Kata Sandi" else "Tampilkan Kata Sandi"
                            )
                        }
                    },
                    shape = RoundedCornerShape(12.dp)
                )

                if (errorMessage != null) {
                    Spacer(modifier = Modifier.height(12.dp))
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.errorContainer,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = errorMessage!!,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(12.dp)
                        )
                    }
                }

                Spacer(modifier = Modifier.height(20.dp))

                Button(
                    onClick = {
                        errorMessage = null
                        val err = validateLoginForm()
                        if (err != null) {
                            errorMessage = "⚠️ $err"
                            return@Button
                        }

                        isLoading = true
                        coroutineScope.launch {
                            try {
                                val user = AuthRepository.loginWithEmailOrNis(
                                    identifier = emailLogin.trim(),
                                    pass = passLogin.trim(),
                                    expectedRole = UserRole.ADMIN,
                                    context = context
                                )

                                val isUserAdmin = user.userRole == UserRole.ADMIN || user.role.equals("ADMIN", ignoreCase = true) || "ADMIN" in user.roles.map { it.uppercase() }

                                if (!isUserAdmin) {
                                    val uid = user.uid
                                    val regStatus = AdminRegistrationRepository.checkRegistrationStatus(uid)
                                    Firebase.auth.signOut()

                                    if (regStatus == "pending") {
                                        pendingSchoolName = ""
                                        isPendingApproval = true
                                    } else {
                                        errorMessage = "❌ Akun ini bukan akun admin sekolah."
                                    }
                                } else {
                                    onLoginSuccessUser(user)
                                }
                            } catch (e: Exception) {
                                val exMsg = e.message.orEmpty()
                                errorMessage = when {
                                    exMsg.contains("salah", ignoreCase = true) ->
                                        "❌ Email atau kata sandi admin salah."
                                    exMsg.contains("operation is not allowed", ignoreCase = true) ->
                                        "❌ Metode login Email/Password belum diaktifkan di Firebase Console."
                                    exMsg.contains("network", ignoreCase = true) || exMsg.contains("koneksi", ignoreCase = true) ->
                                        "❌ Gagal terhubung ke server. Periksa koneksi internet Anda."
                                    else -> "❌ $exMsg"
                                }
                            }
                            isLoading = false
                        }
                    },
                    enabled = !isLoading,
                    modifier = Modifier.fillMaxWidth().height(48.dp),
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = PrimaryBlue)
                ) {
                    if (isLoading) {
                        CircularProgressIndicator(modifier = Modifier.size(20.dp), color = Color.White)
                    } else {
                        Text("Masuk", fontWeight = FontWeight.Bold, fontSize = 14.sp)
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                Text(
                    text = "Lupa kata sandi?",
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                    color = PrimaryBlue,
                    modifier = Modifier
                        .clickable {
                            resetEmailInput = emailLogin.ifBlank { "" }
                            showResetDialog = true
                        }
                        .padding(8.dp)
                )
            }
        }
    }

    if (showResetDialog) {
        AlertDialog(
            onDismissRequest = { if (!isSendingReset) showResetDialog = false },
            title = { Text("Lupa Kata Sandi Admin", fontWeight = FontWeight.Bold, fontSize = 16.sp) },
            text = {
                Column {
                    Text(
                        text = "Masukkan email admin Anda untuk menerima tautan instruksi reset kata sandi dari Firebase:",
                        fontSize = 12.sp
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    OutlinedTextField(
                        value = resetEmailInput,
                        onValueChange = { resetEmailInput = it },
                        label = { Text("Email admin") },
                        placeholder = { Text("admin@sekolah.sch.id") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp)
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (resetEmailInput.isBlank() || !android.util.Patterns.EMAIL_ADDRESS.matcher(resetEmailInput.trim()).matches()) {
                            Toast.makeText(context, "Mohon masukkan email yang valid.", Toast.LENGTH_SHORT).show()
                            return@Button
                        }

                        isSendingReset = true
                        coroutineScope.launch {
                            val res = AdminRegistrationRepository.sendPasswordResetEmail(resetEmailInput.trim())
                            isSendingReset = false
                            showResetDialog = false
                            if (res.isSuccess) {
                                Toast.makeText(context, "Tautan reset kata sandi telah dikirimkan ke ${resetEmailInput.trim()}.", Toast.LENGTH_LONG).show()
                            } else {
                                Toast.makeText(context, "Gagal mengirim email reset: ${res.exceptionOrNull()?.message}", Toast.LENGTH_LONG).show()
                            }
                        }
                    },
                    enabled = !isSendingReset
                ) {
                    if (isSendingReset) {
                        CircularProgressIndicator(modifier = Modifier.size(16.dp), color = Color.White)
                    } else {
                        Text("Kirim Reset Password")
                    }
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { showResetDialog = false },
                    enabled = !isSendingReset
                ) {
                    Text("Batal")
                }
            }
        )
    }
}
