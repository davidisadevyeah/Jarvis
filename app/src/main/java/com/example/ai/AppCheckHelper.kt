package com.example.ai

import android.content.Context
import android.content.Intent
import android.util.Log
import com.example.BuildConfig
import com.google.firebase.FirebaseApp
import com.google.firebase.appcheck.FirebaseAppCheck
import com.google.firebase.appcheck.debug.DebugAppCheckProviderFactory
import com.google.firebase.appcheck.recaptcha.RecaptchaAppCheckProviderFactory
import java.util.UUID

private const val TAG = "AppCheckInit"

private const val DEBUG_TOKEN_EXTRA = "FIREBASE_APPCHECK_DEBUG_TOKEN"
private const val DEBUG_STORE_PREFIX = "com.google.firebase.appcheck.debug.store."
private const val DEBUG_SECRET_KEY = "com.google.firebase.appcheck.debug.DEBUG_SECRET"
private const val RECAPTCHA_SITE_KEY_RES = "recaptcha_site_key"

data class AppCheckDiagnostics(
    val isDebugBuild: Boolean,
    val firebaseInitialized: Boolean,
    val projectId: String?,
    val applicationId: String?,
    val debugToken: String?,
    val statusNote: String
)

fun configureAppCheck(context: Context, intent: Intent?) {
    try {
        if (FirebaseApp.getApps(context).isEmpty()) {
            FirebaseApp.initializeApp(context)
        }

        if (BuildConfig.DEBUG) {
            val persistenceKey = FirebaseApp.getInstance().persistenceKey
            val prefs = context.getSharedPreferences(
                "$DEBUG_STORE_PREFIX$persistenceKey",
                Context.MODE_PRIVATE
            )
            val debugToken = intent?.getStringExtra(DEBUG_TOKEN_EXTRA)
            if (!debugToken.isNullOrEmpty()) {
                // Folosim commit() sincron pentru ca secretul să fie disponibil înainte de inițializarea providerului.
                prefs.edit()
                    .putString(DEBUG_SECRET_KEY, debugToken)
                    .commit()
                Log.d(TAG, "App Check debug secret configured successfully from Intent.")
            } else if (prefs.getString(DEBUG_SECRET_KEY, null).isNullOrBlank()) {
                val localUuid = UUID.randomUUID().toString()
                prefs.edit()
                    .putString(DEBUG_SECRET_KEY, localUuid)
                    .commit()
                Log.w(TAG, "No debug token in Intent extra; generated persistent local debug secret.")
            } else {
                Log.d(TAG, "Using existing local App Check debug secret.")
            }

            FirebaseAppCheck.getInstance().installAppCheckProviderFactory(
                DebugAppCheckProviderFactory.getInstance()
            )
            Log.d(TAG, "DebugAppCheckProviderFactory installed.")
        } else {
            val resId = context.resources.getIdentifier(
                RECAPTCHA_SITE_KEY_RES,
                "string",
                context.packageName
            )
            if (resId != 0) {
                val siteKey = context.getString(resId)
                if (siteKey.isNotBlank()) {
                    FirebaseAppCheck.getInstance().installAppCheckProviderFactory(
                        RecaptchaAppCheckProviderFactory.getInstance(siteKey)
                    )
                    Log.d(TAG, "RecaptchaAppCheckProviderFactory installed.")
                } else {
                    Log.e(TAG, "recaptcha_site_key resource string is blank.")
                }
            } else {
                Log.e(TAG, "recaptcha_site_key string resource not found in package.")
            }
        }
    } catch (e: Exception) {
        Log.e(TAG, "Failed to initialize Firebase App Check", e)
    }
}

fun getAppCheckDiagnostics(context: Context): AppCheckDiagnostics {
    val isDebug = BuildConfig.DEBUG
    return try {
        if (FirebaseApp.getApps(context).isEmpty()) {
            FirebaseApp.initializeApp(context)
        }
        val apps = FirebaseApp.getApps(context)
        if (apps.isEmpty()) {
            val res = context.resources
            val pkg = context.packageName
            val hasAppId = res.getIdentifier("google_app_id", "string", pkg) != 0
            val hasProjId = res.getIdentifier("project_id", "string", pkg) != 0
            val hasApiKey = res.getIdentifier("google_api_key", "string", pkg) != 0
            return AppCheckDiagnostics(
                isDebugBuild = isDebug,
                firebaseInitialized = false,
                projectId = null,
                applicationId = null,
                debugToken = null,
                statusNote = "APK v${BuildConfig.VERSION_NAME} • Resurse Firebase în APK: google_app_id=${if (hasAppId) "OK" else "LIPSĂ"}, project_id=${if (hasProjId) "OK" else "LIPSĂ"}, google_api_key=${if (hasApiKey) "OK" else "LIPSĂ"}."
            )
        }
        val app = FirebaseApp.getInstance()
        val options = app.options
        val token = if (isDebug) {
            val prefs = context.getSharedPreferences(
                "$DEBUG_STORE_PREFIX${app.persistenceKey}",
                Context.MODE_PRIVATE
            )
            val existing = prefs.getString(DEBUG_SECRET_KEY, null)
            if (!existing.isNullOrBlank()) {
                existing
            } else {
                val created = UUID.randomUUID().toString()
                prefs.edit().putString(DEBUG_SECRET_KEY, created).commit()
                created
            }
        } else {
            null
        }
        val note = when {
            isDebug && !token.isNullOrBlank() ->
                "Build Debug • Adaugă token-ul în Firebase Console → App Check → Apps → com.aistudio.jarvis.vkqrmt → Manage debug tokens."
            !isDebug ->
                "Build Release • Folosește reCAPTCHA Enterprise pentru App Check."
            else ->
                "Nu s-a putut genera token-ul debug."
        }
        AppCheckDiagnostics(
            isDebugBuild = isDebug,
            firebaseInitialized = true,
            projectId = options.projectId,
            applicationId = options.applicationId,
            debugToken = token,
            statusNote = note
        )
    } catch (e: Exception) {
        Log.e(TAG, "Failed to inspect Firebase App Check diagnostics", e)
        AppCheckDiagnostics(
            isDebugBuild = isDebug,
            firebaseInitialized = false,
            projectId = null,
            applicationId = null,
            debugToken = null,
            statusNote = "Eroare inițializare Firebase: ${e.localizedMessage ?: "verifică app/google-services.json"}"
        )
    }
}
