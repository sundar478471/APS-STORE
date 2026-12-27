package com.abiramipaperstores.inventory

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.util.Log
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.ui.Modifier
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import com.abiramipaperstores.inventory.authentication.LoginViewModel
import com.abiramipaperstores.inventory.authentication.SessionManager
import com.abiramipaperstores.inventory.navigation.AppNavigation
import com.abiramipaperstores.inventory.repository.*
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import com.abiramipaperstores.inventory.backup.CloudflareD1LiveSyncObserver
import com.abiramipaperstores.inventory.ui.theme.ABIRAMIPAPERSTORESTheme
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreSettings
import com.google.firebase.firestore.PersistentCacheSettings

class MainActivity : FragmentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        Log.d("APS_STARTUP", "STARTUP: MainActivity.onCreate started")
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
                try {
                    ActivityCompat.requestPermissions(this, arrayOf(Manifest.permission.POST_NOTIFICATIONS), 1001)
                    Log.d("APS_STARTUP", "STARTUP: POST_NOTIFICATIONS permission requested")
                } catch (ex: Exception) {
                    Log.e("APS_STARTUP", "STARTUP ERROR: Failed to request POST_NOTIFICATIONS permission", ex)
                }
            }
        }

        // Initialize Firebase Firestore safely with persistent cache
        val firestore = try {
            val db = FirebaseFirestore.getInstance()
            try {
                val settings = FirebaseFirestoreSettings.Builder()
                    .setLocalCacheSettings(PersistentCacheSettings.newBuilder().build())
                    .build()
                db.firestoreSettings = settings
                Log.d("APS_STARTUP", "STARTUP: Firebase Firestore initialized successfully with local cache")
            } catch (settingsEx: Exception) {
                Log.w("APS_STARTUP", "STARTUP WARNING: Firestore settings already applied or failed to set cache settings", settingsEx)
            }
            db
        } catch (ex: Exception) {
            Log.e("APS_STARTUP", "STARTUP ERROR: Failed to initialize FirebaseFirestore", ex)
            FirebaseFirestore.getInstance()
        }

        // Initialize Session Manager safely
        val sessionManager = try {
            val sm = SessionManager(applicationContext)
            Log.d("APS_STARTUP", "STARTUP: SessionManager initialized successfully")
            sm
        } catch (ex: Exception) {
            Log.e("APS_STARTUP", "STARTUP ERROR: Failed to initialize SessionManager", ex)
            SessionManager(applicationContext)
        }

        // Initialize Clean Architecture Repositories
        val userRepository = UserRepository(applicationContext, firestore)
        val authRepository: AuthRepository = AuthRepositoryImpl(sessionManager, firestore = firestore)
        val itemRepository = ItemRepository(firestore)
        val stockRepository = StockRepository(applicationContext, firestore)
        val reportRepository = ReportRepository(itemRepository, stockRepository)

        val loginViewModel = LoginViewModel(authRepository, sessionManager)
        Log.d("APS_STARTUP", "STARTUP: All core dependencies and ViewModels initialized successfully")

        // Start 100% automatic real-time sync observer for any Firestore write (local or console/external)
        CloudflareD1LiveSyncObserver.startObserving(firestore)

        setContent {
            val themeSetting by sessionManager.themeSetting.collectAsState()
            ABIRAMIPAPERSTORESTheme(themeSetting = themeSetting) {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background,
                ) {
                    AppNavigation(
                        authRepository = authRepository,
                        itemRepository = itemRepository,
                        stockRepository = stockRepository,
                        reportRepository = reportRepository,
                        userRepository = userRepository,
                        loginViewModel = loginViewModel,
                    )
                }
            }
        }
    }
}

