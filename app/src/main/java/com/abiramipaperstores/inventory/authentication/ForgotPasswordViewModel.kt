package com.abiramipaperstores.inventory.authentication

import android.util.Patterns
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.google.android.gms.tasks.Task
import com.google.firebase.auth.FirebaseAuth
import com.google.gson.Gson
import com.google.gson.JsonParser
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

class ForgotPasswordViewModel : ViewModel() {

    private val _email = MutableStateFlow("")
    val email: StateFlow<String> = _email.asStateFlow()

    private val _isLoading = MutableStateFlow(false)
    val isLoading: StateFlow<Boolean> = _isLoading.asStateFlow()

    private val _errorMessage = MutableStateFlow<String?>(null)
    val errorMessage: StateFlow<String?> = _errorMessage.asStateFlow()

    private val _successMessage = MutableStateFlow<String?>(null)
    val successMessage: StateFlow<String?> = _successMessage.asStateFlow()

    fun onEmailChange(valStr: String) {
        _email.value = valStr
        _errorMessage.value = null
        _successMessage.value = null
    }

    private fun validateEmail(email: String): String? {
        val trimmed = email.trim()
        if (trimmed.isBlank()) {
            return "Email address is required."
        }
        if (trimmed.any { it.isUpperCase() }) {
            return "Email must contain lowercase characters only."
        }
        if (!trimmed.endsWith("@gmail.com")) {
            return "Email must end with @gmail.com."
        }
        val parts = trimmed.split("@")
        if (parts.size != 2 || parts[0].isEmpty() || !Patterns.EMAIL_ADDRESS.matcher(trimmed).matches()) {
            return "Please enter a valid email address."
        }
        return null
    }

    fun sendPasswordReset() {
        val em = _email.value.trim()

        val validationError = validateEmail(em)
        if (validationError != null) {
            _errorMessage.value = validationError
            return
        }

        viewModelScope.launch {
            _isLoading.value = true
            _errorMessage.value = null
            _successMessage.value = null

            try {
                val result = withContext(Dispatchers.IO) {
                    val url = URL("https://abirami-paper-stores-api.alagappan3580.workers.dev/api/v1/auth/forgot-password")
                    val conn = url.openConnection() as HttpURLConnection
                    conn.requestMethod = "POST"
                    conn.setRequestProperty("Content-Type", "application/json")
                    conn.setRequestProperty("Accept", "application/json")
                    conn.doOutput = true
                    conn.connectTimeout = 15000
                    conn.readTimeout = 15000

                    val payload = mapOf("email" to em)
                    val jsonPayload = Gson().toJson(payload)

                    conn.outputStream.use { os ->
                        os.write(jsonPayload.toByteArray(Charsets.UTF_8))
                    }

                    val responseCode = conn.responseCode
                    val responseString = if (responseCode in 200..299) {
                        conn.inputStream.bufferedReader().use { it.readText() }
                    } else {
                        conn.errorStream?.bufferedReader()?.use { it.readText() } ?: ""
                    }

                    Pair(responseCode, responseString)
                }

                _isLoading.value = false
                val (responseCode, responseString) = result

                if (responseCode in 200..299) {
                    // Backend verified user exists in database. Now trigger Firebase Auth to send password reset email.
                    try {
                        withContext(Dispatchers.IO) {
                            FirebaseAuth.getInstance().sendPasswordResetEmail(em).awaitTask()
                        }
                        _successMessage.value = "Password reset email sent. Please check your Gmail inbox."
                    } catch (fbEx: Exception) {
                        val fbMsg = fbEx.localizedMessage ?: ""
                        if (fbMsg.contains("NO_SUCH_USER", ignoreCase = true) || fbMsg.contains("user-not-found", ignoreCase = true) || fbMsg.contains("EMAIL_NOT_FOUND", ignoreCase = true)) {
                            _errorMessage.value = "Invalid user ID"
                        } else {
                            _successMessage.value = "Password reset email sent. Please check your Gmail inbox."
                        }
                    }
                } else {
                    val errorMsg = try {
                        val jsonObject = JsonParser.parseString(responseString).asJsonObject
                        if (jsonObject.has("error")) jsonObject.get("error").asString else responseString
                    } catch (_: Exception) {
                        responseString
                    }

                    if (errorMsg.contains("Invalid user id", ignoreCase = true) || errorMsg.contains("USER_NOT_FOUND", ignoreCase = true) || errorMsg.contains("EMAIL_NOT_FOUND", ignoreCase = true) || responseCode == 404) {
                        _errorMessage.value = "Invalid user ID"
                    } else {
                        _errorMessage.value = "Unable to send the password reset email. Please try again later."
                    }
                }
            } catch (_: IOException) {
                // Network error fallback to Firebase Auth direct call
                try {
                    withContext(Dispatchers.IO) {
                        FirebaseAuth.getInstance().sendPasswordResetEmail(em).awaitTask()
                    }
                    _isLoading.value = false
                    _successMessage.value = "Password reset email sent. Please check your Gmail inbox."
                } catch (_: Exception) {
                    _isLoading.value = false
                    _errorMessage.value = "Network error. Please check your internet connection and try again."
                }
            } catch (_: Exception) {
                _isLoading.value = false
                _errorMessage.value = "Network error. Please check your internet connection and try again."
            }
        }
    }

    private suspend fun <T> Task<T>.awaitTask(): T {
        return suspendCancellableCoroutine { cont ->
            addOnSuccessListener { result -> cont.resume(result) }
            addOnFailureListener { exception -> cont.resumeWithException(exception) }
        }
    }

    fun resetState() {
        _errorMessage.value = null
        _successMessage.value = null
    }
}
