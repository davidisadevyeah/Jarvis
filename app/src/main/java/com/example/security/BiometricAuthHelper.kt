package com.example.security

import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.os.Build
import android.provider.Settings
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity

tailrec fun Context.findFragmentActivity(): FragmentActivity? = when (this) {
    is FragmentActivity -> this
    is ContextWrapper -> baseContext?.findFragmentActivity()
    else -> null
}

enum class BiometricAvailability(val labelRo: String) {
    AVAILABLE("Disponibil"),
    NONE_ENROLLED("Neconfigurat pe telefon"),
    UNAVAILABLE("Indisponibil pe acest dispozitiv")
}

object BiometricAuthHelper {

    private fun allowedAuthenticators(): Int {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            BiometricManager.Authenticators.BIOMETRIC_WEAK or
                BiometricManager.Authenticators.DEVICE_CREDENTIAL
        } else {
            BiometricManager.Authenticators.BIOMETRIC_WEAK
        }
    }

    fun checkAvailability(context: Context): BiometricAvailability {
        val manager = BiometricManager.from(context)
        val result = manager.canAuthenticate(allowedAuthenticators())
        return when (result) {
            BiometricManager.BIOMETRIC_SUCCESS -> BiometricAvailability.AVAILABLE
            BiometricManager.BIOMETRIC_ERROR_NONE_ENROLLED -> BiometricAvailability.NONE_ENROLLED
            else -> {
                // Pe Android < 11 verificăm și dacă dispozitivul are măcar biometric disponibil
                val fallback = manager.canAuthenticate(BiometricManager.Authenticators.BIOMETRIC_WEAK)
                when (fallback) {
                    BiometricManager.BIOMETRIC_SUCCESS -> BiometricAvailability.AVAILABLE
                    BiometricManager.BIOMETRIC_ERROR_NONE_ENROLLED -> BiometricAvailability.NONE_ENROLLED
                    else -> BiometricAvailability.UNAVAILABLE
                }
            }
        }
    }

    fun promptAuthentication(
        activity: FragmentActivity,
        title: String = "Autentificare privată JARVIS",
        subtitle: String = "Confirmă cu amprenta sau codul PIN pentru a continua.",
        onSuccess: () -> Unit,
        onCancelOrError: (String) -> Unit
    ) {
        val availability = checkAvailability(activity)
        when (availability) {
            BiometricAvailability.UNAVAILABLE -> {
                onCancelOrError("Senzorul biometric sau autentificarea de securitate nu este disponibilă pe acest dispozitiv.")
                return
            }
            BiometricAvailability.NONE_ENROLLED -> {
                onCancelOrError("Nu ai nicio amprentă sau metodă de blocare configurată pe telefon. Configureaz-o în Setări → Securitate.")
                return
            }
            BiometricAvailability.AVAILABLE -> Unit
        }

        val executor = ContextCompat.getMainExecutor(activity)
        val callback = object : BiometricPrompt.AuthenticationCallback() {
            override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                super.onAuthenticationSucceeded(result)
                onSuccess()
            }

            override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                super.onAuthenticationError(errorCode, errString)
                val message = when (errorCode) {
                    BiometricPrompt.ERROR_USER_CANCELED,
                    BiometricPrompt.ERROR_NEGATIVE_BUTTON,
                    BiometricPrompt.ERROR_CANCELED -> "Autentificarea cu amprentă a fost anulată."
                    BiometricPrompt.ERROR_LOCKOUT,
                    BiometricPrompt.ERROR_LOCKOUT_PERMANENT -> "Prea multe încercări eșuate. Încearcă mai târziu sau folosește codul PIN."
                    else -> errString.toString().ifBlank { "Autentificarea biometrică a eșuat." }
                }
                onCancelOrError(message)
            }

            override fun onAuthenticationFailed() {
                super.onAuthenticationFailed()
                // Utilizatorul poate încerca din nou imediat în același dialog
            }
        }

        val promptInfoBuilder = BiometricPrompt.PromptInfo.Builder()
            .setTitle(title)
            .setSubtitle(subtitle)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            promptInfoBuilder.setAllowedAuthenticators(allowedAuthenticators())
        } else {
            promptInfoBuilder.setNegativeButtonText("Anulează")
            promptInfoBuilder.setAllowedAuthenticators(BiometricManager.Authenticators.BIOMETRIC_WEAK)
        }

        runCatching {
            BiometricPrompt(activity, executor, callback).authenticate(promptInfoBuilder.build())
        }.onFailure { err ->
            onCancelOrError(err.localizedMessage ?: "Nu s-a putut deschide dialogul de amprentă.")
        }
    }

    fun openSecuritySettings(context: Context) {
        val intent = Intent(Settings.ACTION_SECURITY_SETTINGS).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching { context.startActivity(intent) }
    }
}
