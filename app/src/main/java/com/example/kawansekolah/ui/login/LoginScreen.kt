package com.example.kawansekolah.ui.login

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.autofill.ContentType
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentType
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.kawansekolah.BuildConfig
import com.example.kawansekolah.R
import com.example.kawansekolah.data.model.User
import com.example.kawansekolah.data.model.UserRole
import com.example.kawansekolah.domain.LoginGuard
import com.example.kawansekolah.utils.DevHost
import com.example.kawansekolah.utils.UserSessionManager
import com.google.firebase.Firebase
import com.google.firebase.auth.auth

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LoginScreen(
    initialRole: UserRole = UserRole.SISWA,
    onBackToRoleSelection: () -> Unit = {},
    onLoginSuccessUser: (User) -> Unit
) {
    val authViewModel: AuthViewModel = viewModel()
    val authUiState by authViewModel.uiState.collectAsState()
    val scrollState = rememberScrollState()
    val context = LocalContext.current
    val focusManager = LocalFocusManager.current
    val sessionManager = remember(context) { UserSessionManager(context) }

    BackHandler {
        onBackToRoleSelection()
    }

    var selectedRole by remember { mutableStateOf(initialRole) }
    var identifierInput by remember { mutableStateOf("") }
    var passwordInput by remember { mutableStateOf("") }
    var isPasswordVisible by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf("") }
    var loginSubmitted by remember { mutableStateOf(false) }

    var showServerConfigDialog by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        authViewModel.resetState()
    }

    LaunchedEffect(initialRole) {
        selectedRole = initialRole
        identifierInput = ""
        passwordInput = ""
        errorMessage = ""
        loginSubmitted = false
        authViewModel.resetState()
    }

    val roleTitle = when (selectedRole) {
        UserRole.GURU -> "Guru"
        UserRole.WALI_KELAS -> "Wali kelas"
        UserRole.SISWA -> "Siswa"
        UserRole.ORANG_TUA -> "Orang tua"
        UserRole.ADMIN -> "Admin sekolah"
    }

    val fieldLabel = when (selectedRole) {
        UserRole.SISWA -> "NISN atau email"
        UserRole.ORANG_TUA -> "Email atau nomor HP"
        else -> "Email"
    }

    val emailPlaceholder = when (selectedRole) {
        UserRole.GURU -> "Contoh: guru@sekolah.sch.id"
        UserRole.WALI_KELAS -> "Contoh: walikelas@sekolah.sch.id"
        UserRole.SISWA -> "Contoh: NISN / siswa@sekolah.sch.id"
        UserRole.ORANG_TUA -> "Contoh: orangtua@sekolah.sch.id"
        UserRole.ADMIN -> "Contoh: admin@sekolah.sch.id"
    }

    val passwordPlaceholder = "••••••••"

    LaunchedEffect(authUiState) {
        when (val state = authUiState) {
            is AuthUiState.Success -> {
                val firebaseUser = Firebase.auth.currentUser
                val selected = selectedRole.name
                val verifiedRoles = state.user.roles
                val allowed = LoginGuard.isLoginAllowed(
                    loginSubmitted = loginSubmitted,
                    firebaseUid = firebaseUser?.uid,
                    profileUid = state.user.uid,
                    selectedRole = selected,
                    verifiedRoles = verifiedRoles
                )
                if (allowed) {
                    val finalUser = state.user.copy(
                        role = selected.uppercase(),
                        name = if (state.user.name.isBlank()) "Pengguna ${selectedRole.label}" else state.user.name
                    )
                    sessionManager.saveEmailHistory(finalUser.email)
                    onLoginSuccessUser(finalUser)
                } else {
                    val wasSubmitted = loginSubmitted
                    authViewModel.resetState()
                    loginSubmitted = false
                    if (wasSubmitted) {
                        if (firebaseUser != null) Firebase.auth.signOut()
                        errorMessage = "Akun ini tidak memiliki akses sebagai peran tersebut."
                    }
                }
            }
            is AuthUiState.Error -> {
                errorMessage = state.message
            }
            else -> {}
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding()
            .navigationBarsPadding()
            .imePadding()
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(scrollState)
                .padding(horizontal = 24.dp, vertical = 20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Top
        ) {
            Spacer(modifier = Modifier.height(24.dp))

            Box(
                modifier = Modifier
                    .size(80.dp)
                    .clip(RoundedCornerShape(22.dp))
                    .background(MaterialTheme.colorScheme.primary),
                contentAlignment = Alignment.Center
            ) {
                Image(
                    painter = painterResource(id = R.drawable.logo_scolarsia),
                    contentDescription = "Logo Scolarsia",
                    modifier = Modifier.size(54.dp)
                )
            }

            Spacer(modifier = Modifier.height(12.dp))

            Text(
                text = "Scolarsia",
                fontSize = 26.sp,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onBackground,
                modifier = if (BuildConfig.DEBUG && BuildConfig.USE_EMULATOR) Modifier.clickable { showServerConfigDialog = true } else Modifier
            )

            Surface(
                modifier = Modifier.padding(top = 6.dp),
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.primaryContainer
            ) {
                Text(
                    text = roleTitle,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                )
            }

            Spacer(modifier = Modifier.height(24.dp))

            Text(
                text = "Masuk sebagai $roleTitle",
                fontSize = 22.sp,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onBackground,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center
            )

            Text(
                text = "Gunakan akun yang diberikan sekolah",
                fontSize = 14.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 4.dp),
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center
            )

            Spacer(modifier = Modifier.height(28.dp))

            OutlinedTextField(
                value = identifierInput,
                onValueChange = { identifierInput = it },
                label = { Text(fieldLabel, fontSize = 12.sp) },
                placeholder = {
                    Text(
                        text = emailPlaceholder,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Normal,
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f)
                    )
                },
                textStyle = TextStyle(
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Normal,
                    color = MaterialTheme.colorScheme.onSurface
                ),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = MaterialTheme.colorScheme.primary,
                    unfocusedBorderColor = MaterialTheme.colorScheme.outline,
                    focusedLabelColor = MaterialTheme.colorScheme.primary,
                    unfocusedLabelColor = MaterialTheme.colorScheme.onSurfaceVariant,
                    focusedTextColor = MaterialTheme.colorScheme.onSurface,
                    unfocusedTextColor = MaterialTheme.colorScheme.onSurface,
                    cursorColor = MaterialTheme.colorScheme.primary
                ),
                keyboardOptions = KeyboardOptions(
                    keyboardType = KeyboardType.Email,
                    imeAction = ImeAction.Next
                ),
                keyboardActions = KeyboardActions(
                    onNext = { focusManager.moveFocus(FocusDirection.Down) }
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .semantics { contentType = ContentType.EmailAddress },
                singleLine = true,
                shape = RoundedCornerShape(12.dp)
            )

            Spacer(modifier = Modifier.height(14.dp))

            OutlinedTextField(
                value = passwordInput,
                onValueChange = { passwordInput = it },
                label = { Text("Kata sandi", fontSize = 12.sp) },
                placeholder = {
                    Text(
                        text = passwordPlaceholder,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Normal,
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f)
                    )
                },
                textStyle = TextStyle(
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Normal,
                    color = MaterialTheme.colorScheme.onSurface
                ),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = MaterialTheme.colorScheme.primary,
                    unfocusedBorderColor = MaterialTheme.colorScheme.outline,
                    focusedLabelColor = MaterialTheme.colorScheme.primary,
                    unfocusedLabelColor = MaterialTheme.colorScheme.onSurfaceVariant,
                    focusedTextColor = MaterialTheme.colorScheme.onSurface,
                    unfocusedTextColor = MaterialTheme.colorScheme.onSurface,
                    cursorColor = MaterialTheme.colorScheme.primary
                ),
                trailingIcon = {
                    val icon = if (isPasswordVisible) Icons.Default.Visibility else Icons.Default.VisibilityOff
                    IconButton(onClick = { isPasswordVisible = !isPasswordVisible }) {
                        Icon(imageVector = icon, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                },
                visualTransformation = if (isPasswordVisible) VisualTransformation.None else PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(
                    keyboardType = KeyboardType.Password,
                    imeAction = ImeAction.Done
                ),
                keyboardActions = KeyboardActions(
                    onDone = { focusManager.clearFocus() }
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .semantics { contentType = ContentType.Password },
                singleLine = true,
                shape = RoundedCornerShape(12.dp)
            )

            val activeError = if (errorMessage.isNotBlank()) errorMessage else if (authUiState is AuthUiState.Error) (authUiState as AuthUiState.Error).message else ""

            if (activeError.isNotEmpty()) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.5f),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 10.dp)
                ) {
                    Text(
                        text = activeError,
                        color = MaterialTheme.colorScheme.error,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(12.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(24.dp))

            Button(
                onClick = {
                    errorMessage = ""
                    val targetHost = DevHost.getHost(context)
                    if (BuildConfig.USE_EMULATOR && DevHost.isPhysicalDevice() && targetHost.isBlank()) {
                        errorMessage = "Alamat server belum diatur. Klik ikon roda gigi ⚙️ di pojok kanan atas untuk memasukkan IP Wi-Fi laptop Anda."
                        return@Button
                    }
                    val inputEmail = identifierInput.trim()
                    val inputPass = passwordInput.trim()

                    if (inputEmail.isBlank() || inputPass.isBlank()) {
                        errorMessage = "Email / NISN dan kata sandi tidak boleh kosong."
                        return@Button
                    }

                    if (Firebase.auth.currentUser != null) Firebase.auth.signOut()
                    loginSubmitted = true
                    authViewModel.login(inputEmail, inputPass, selectedRole, context)
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp),
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
                enabled = authUiState !is AuthUiState.Loading
            ) {
                if (authUiState is AuthUiState.Loading) {
                    CircularProgressIndicator(modifier = Modifier.size(20.dp), color = Color.White, strokeWidth = 2.dp)
                } else {
                    Text("Masuk", fontSize = 17.sp, fontWeight = FontWeight.Bold, color = Color.White)
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            Text(
                text = "Lupa kata sandi? Hubungi administrator sekolah",
                fontSize = 13.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )

            Spacer(modifier = Modifier.height(12.dp))

            Text(
                text = "← Ganti peran",
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier
                    .clickable { onBackToRoleSelection() }
                    .padding(8.dp)
            )

            Spacer(modifier = Modifier.height(80.dp))
        }
    }

    if (showServerConfigDialog) {
        ServerConfigDialog(
            onDismiss = { showServerConfigDialog = false }
        )
    }
}
