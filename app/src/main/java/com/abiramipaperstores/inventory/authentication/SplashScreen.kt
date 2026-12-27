package com.abiramipaperstores.inventory.authentication

import android.util.Log
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.abiramipaperstores.inventory.R
import com.abiramipaperstores.inventory.ui.theme.NavyPrimary
import kotlinx.coroutines.delay
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.time.Duration.Companion.milliseconds

@Composable
fun SplashScreen(
    sessionManager: SessionManager,
    onNavigateToDashboard: () -> Unit,
    onNavigateToLogin: () -> Unit,
) {
    var hasTimedOut by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(Unit) {
        Log.d("APS_STARTUP", "STARTUP: App launched - SplashScreen started")
        try {
            // Safe startup threshold: 3000ms max timeout for initialization / session check
            val isLoggedIn = withTimeoutOrNull(3000.milliseconds) {
                delay(800.milliseconds) // Smooth splash display duration
                Log.d("APS_STARTUP", "STARTUP: Checking session state...")
                sessionManager.isLoggedIn()
            }

            if (isLoggedIn == null) {
                Log.w("APS_STARTUP", "STARTUP WARNING: Initialization timed out after 3000ms. Falling back to login screen.")
                hasTimedOut = true
                errorMessage = "Startup initialization took longer than expected."
                delay(1500)
                onNavigateToLogin()
            } else {
                Log.d("APS_STARTUP", "STARTUP: Auth state checked successfully. isLoggedIn=$isLoggedIn")
                if (isLoggedIn) {
                    Log.d("APS_STARTUP", "STARTUP: User session restored. Opening Dashboard.")
                    onNavigateToDashboard()
                } else {
                    Log.d("APS_STARTUP", "STARTUP: No active session. Opening Login.")
                    onNavigateToLogin()
                }
            }
        } catch (ex: Exception) {
            Log.e("APS_STARTUP", "STARTUP ERROR: Exception during startup initialization", ex)
            errorMessage = ex.localizedMessage ?: "Startup error occurred."
            hasTimedOut = true
            delay(2000)
            onNavigateToLogin()
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(NavyPrimary),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
            modifier = Modifier.padding(32.dp),
        ) {
            Surface(
                color = Color.White,
                shape = RoundedCornerShape(24.dp),
                shadowElevation = 8.dp,
                modifier = Modifier.size(140.dp),
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(12.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Image(
                        painter = painterResource(id = R.drawable.aps_stock_logo),
                        contentDescription = "APS Stock Official Logo",
                        contentScale = ContentScale.Fit,
                        modifier = Modifier.fillMaxSize(),
                    )
                }
            }

            Spacer(modifier = Modifier.height(24.dp))

            Text(
                text = "APS STOCK",
                style = MaterialTheme.typography.headlineMedium.copy(
                    fontWeight = FontWeight.ExtraBold,
                    color = Color.White,
                    letterSpacing = 1.5.sp,
                ),
                textAlign = TextAlign.Center,
            )

            Spacer(modifier = Modifier.height(6.dp))

            Text(
                text = "Track • Manage • Grow",
                style = MaterialTheme.typography.bodyLarge.copy(
                    fontWeight = FontWeight.Bold,
                    color = Color.White.copy(alpha = 0.9f),
                ),
                textAlign = TextAlign.Center,
            )

            Spacer(modifier = Modifier.height(36.dp))

            if (hasTimedOut || errorMessage != null) {
                Text(
                    text = errorMessage ?: "Taking longer than usual...",
                    style = MaterialTheme.typography.bodyMedium.copy(color = Color.White),
                    textAlign = TextAlign.Center,
                )
                Spacer(modifier = Modifier.height(16.dp))
                Button(
                    onClick = { onNavigateToLogin() },
                    colors = ButtonDefaults.buttonColors(containerColor = Color.White, contentColor = NavyPrimary)
                ) {
                    Text("Continue to Login")
                }
            } else {
                CircularProgressIndicator(
                    color = Color.White,
                    strokeWidth = 3.dp,
                    modifier = Modifier.size(32.dp),
                )
            }
        }
    }
}

