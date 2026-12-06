package com.example.auth

import android.app.Activity
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.util.Log
import java.security.MessageDigest
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccountCircle
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.GetCredentialException
import com.google.android.libraries.identity.googleid.GetGoogleIdOption
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential.Companion.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
import com.google.firebase.Firebase
import com.google.firebase.FirebaseApp
import com.google.firebase.auth.GoogleAuthProvider
import com.google.firebase.auth.OAuthProvider
import com.google.firebase.auth.auth
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext

private const val AUTH_TAG = "Auth"

private fun resolveDefaultWebClientId(context: Context): String? {
    val resId = context.resources.getIdentifier(
        "default_web_client_id",
        "string",
        context.packageName,
    )
    if (resId == 0) return null
    return runCatching { context.getString(resId) }.getOrNull()?.takeIf { it.isNotBlank() }
}

fun isFirebaseInitialized(context: Context): Boolean =
    runCatching { FirebaseApp.getApps(context).isNotEmpty() }.getOrDefault(false)

@Suppress("DEPRECATION")
private fun readApkSha1(context: Context): String {
    return runCatching {
        val pm = context.packageManager
        val pkgName = context.packageName
        val certs = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            val info = pm.getPackageInfo(pkgName, PackageManager.GET_SIGNING_CERTIFICATES)
            val signingInfo = info.signingInfo
            if (signingInfo == null) null
            else if (signingInfo.hasMultipleSigners()) signingInfo.apkContentsSigners
            else signingInfo.signingCertificateHistory
        } else {
            pm.getPackageInfo(pkgName, PackageManager.GET_SIGNATURES).signatures
        }
        val firstCert = certs?.firstOrNull() ?: return "unavailable"
        val digest = MessageDigest.getInstance("SHA-1").digest(firstCert.toByteArray())
        digest.joinToString(":") { "%02X".format(it) }
    }.getOrElse { "err:${it.javaClass.simpleName}" }
}

private fun formatAuthError(context: Context, message: String): String {
    val app = runCatching { FirebaseApp.getInstance() }.getOrNull()
    val projectId = app?.options?.projectId ?: "none"
    val appId = app?.options?.applicationId ?: "none"
    val sha1 = readApkSha1(context)
    return "$message\n[pkg=${context.packageName} | proj=$projectId | app=$appId | sha1=$sha1]"
}

fun consumePendingAuthResult(
    context: Context,
    scope: CoroutineScope,
    onAuthSuccess: () -> Unit,
    onAuthError: (String) -> Unit,
) {
    if (!isFirebaseInitialized(context)) return
    if (runCatching { Firebase.auth.currentUser }.getOrNull() != null) {
        onAuthSuccess()
        return
    }
    val pending = runCatching { Firebase.auth.pendingAuthResult }.getOrNull() ?: return
    scope.launch {
        try {
            pending.await()
            if (Firebase.auth.currentUser != null) {
                onAuthSuccess()
            } else {
                onAuthError(formatAuthError(context, "Sign-in completed without an active user session."))
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(AUTH_TAG, "Pending Google auth result failed", e)
            onAuthError(formatAuthError(context, e.localizedMessage ?: "Google Sign-In failed"))
        }
    }
}

fun attemptAutoSignIn(
    context: Context,
    credentialManager: CredentialManager?,
    onAuthSuccess: () -> Unit,
    onUnauthenticated: () -> Unit,
    scope: CoroutineScope,
) {
    if (!isFirebaseInitialized(context) || credentialManager == null) {
        onUnauthenticated()
        return
    }
    if (runCatching { Firebase.auth.currentUser }.getOrNull() != null) {
        onAuthSuccess()
        return
    }
    val clientId = resolveDefaultWebClientId(context) ?: run {
        onUnauthenticated()
        return
    }
    val googleIdOption = GetGoogleIdOption.Builder()
        .setFilterByAuthorizedAccounts(true)
        .setServerClientId(clientId)
        .setAutoSelectEnabled(true)
        .build()
    val request = GetCredentialRequest.Builder()
        .addCredentialOption(googleIdOption)
        .build()

    scope.launch {
        try {
            val cred = credentialManager.getCredential(context, request).credential
            if (cred is CustomCredential && cred.type == TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
                val token = GoogleIdTokenCredential.createFrom(cred.data).idToken
                Firebase.auth.signInWithCredential(GoogleAuthProvider.getCredential(token, null)).await()
                if (Firebase.auth.currentUser != null) {
                    onAuthSuccess()
                } else {
                    onUnauthenticated()
                }
            } else {
                onUnauthenticated()
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            onUnauthenticated()
        }
    }
}

@Composable
fun GoogleSignInButton(
    onAuthSuccess: () -> Unit,
    onAuthError: (String) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    onAuthCancelled: () -> Unit = {},
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) {
        runCatching { CredentialManager.create(context) }.getOrNull()
    }
    var isLoading by remember { mutableStateOf(false) }

    Button(
        onClick = {
            isLoading = true
            onGoogleSignInClicked(
                context = context,
                credentialManager = credentialManager,
                onAuthSuccess = {
                    isLoading = false
                    onAuthSuccess()
                },
                onAuthError = { msg ->
                    isLoading = false
                    onAuthError(msg)
                },
                scope = scope,
                onAuthCancelled = {
                    isLoading = false
                    onAuthCancelled()
                },
            )
        },
        enabled = enabled && !isLoading,
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 54.dp)
            .testTag("google_sign_in_button"),
        shape = MaterialTheme.shapes.medium,
        colors = ButtonDefaults.buttonColors(
            containerColor = MaterialTheme.colorScheme.primary,
            contentColor = MaterialTheme.colorScheme.onPrimary,
        ),
    ) {
        if (isLoading) {
            CircularProgressIndicator(
                modifier = Modifier.size(22.dp),
                color = MaterialTheme.colorScheme.onPrimary,
                strokeWidth = 2.dp,
            )
        } else {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center,
            ) {
                Icon(
                    imageVector = Icons.Rounded.AccountCircle,
                    contentDescription = null,
                    modifier = Modifier.size(22.dp),
                )
                Spacer(modifier = Modifier.width(10.dp))
                Text(
                    text = com.example.ui.i18n.LocalAppStrings.current.signInWithGoogle,
                    style = MaterialTheme.typography.titleMedium,
                )
            }
        }
    }
}

@Composable
fun GoogleBrowserSignInButton(
    onAuthSuccess: () -> Unit,
    onAuthError: (String) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var isLoading by remember { mutableStateOf(false) }

    OutlinedButton(
        onClick = {
            isLoading = true
            signInWithGoogleBrowser(
                context = context,
                scope = scope,
                onAuthSuccess = {
                    isLoading = false
                    onAuthSuccess()
                },
                onAuthError = { msg ->
                    isLoading = false
                    onAuthError(msg)
                },
            )
        },
        enabled = enabled && !isLoading,
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .testTag("google_browser_sign_in_button"),
        shape = MaterialTheme.shapes.medium,
    ) {
        if (isLoading) {
            CircularProgressIndicator(
                modifier = Modifier.size(18.dp),
                strokeWidth = 2.dp,
            )
        } else {
            Icon(
                imageVector = Icons.Rounded.Public,
                contentDescription = null,
                modifier = Modifier.size(18.dp),
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = com.example.ui.i18n.LocalAppStrings.current.signInWithBrowser,
                style = MaterialTheme.typography.labelLarge,
            )
        }
    }
}

private suspend fun performWebGoogleOAuth(activity: Activity): Boolean {
    val provider = OAuthProvider.newBuilder("google.com")
        .setScopes(listOf("email", "profile"))
        .build()
    val pending = Firebase.auth.pendingAuthResult
    if (pending != null) {
        pending.await()
    } else {
        Firebase.auth.startActivityForSignInWithProvider(activity, provider).await()
    }
    return Firebase.auth.currentUser != null
}

fun signInWithGoogleBrowser(
    context: Context,
    scope: CoroutineScope,
    onAuthSuccess: () -> Unit,
    onAuthError: (String) -> Unit,
) {
    if (!isFirebaseInitialized(context)) {
        onAuthError("Firebase is not configured in this build.")
        return
    }
    val activity = context as? Activity ?: run {
        onAuthError("Activity context required for Google Sign-In.")
        return
    }
    scope.launch {
        try {
            if (performWebGoogleOAuth(activity)) {
                onAuthSuccess()
            } else {
                onAuthError(formatAuthError(context, "Google Sign-In did not create an active session."))
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(AUTH_TAG, "Google browser OAuth sign-in failed", e)
            onAuthError(formatAuthError(context, e.localizedMessage ?: "Google Sign-In failed"))
        }
    }
}

fun onGoogleSignInClicked(
    context: Context,
    credentialManager: CredentialManager?,
    onAuthSuccess: () -> Unit,
    onAuthError: (String) -> Unit,
    scope: CoroutineScope,
    onAuthCancelled: () -> Unit = {},
) {
    if (!isFirebaseInitialized(context)) {
        onAuthError("Firebase is not configured in this build.")
        return
    }
    val activity = context as? Activity ?: run {
        onAuthError("Activity context required for Google Sign-In.")
        return
    }

    val clientId = resolveDefaultWebClientId(context)
    if (credentialManager == null || clientId == null) {
        scope.launch {
            try {
                if (performWebGoogleOAuth(activity)) {
                    onAuthSuccess()
                } else {
                    onAuthError(formatAuthError(context, "Google Sign-In did not create an active session."))
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(AUTH_TAG, "Google web fallback sign-in failed", e)
                onAuthError(formatAuthError(context, e.localizedMessage ?: "Google Sign-In failed"))
            }
        }
        return
    }

    val signInOption = GetSignInWithGoogleOption.Builder(serverClientId = clientId).build()
    val request = GetCredentialRequest.Builder()
        .addCredentialOption(signInOption)
        .build()

    scope.launch {
        try {
            val cred = credentialManager.getCredential(activity, request).credential
            if (cred is CustomCredential && cred.type == TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
                val token = GoogleIdTokenCredential.createFrom(cred.data).idToken
                Firebase.auth.signInWithCredential(GoogleAuthProvider.getCredential(token, null)).await()
                if (Firebase.auth.currentUser != null) {
                    onAuthSuccess()
                } else {
                    onAuthError(formatAuthError(context, "Google Sign-In did not create an active session."))
                }
            } else {
                onAuthError(formatAuthError(context, "Unexpected credential type."))
            }
        } catch (e: GetCredentialCancellationException) {
            Log.w(AUTH_TAG, "Google Sign-In cancelled or dismissed: ${e.message}", e)
            val errMsg = e.message?.lowercase().orEmpty()
            val isPlayServicesFailure = errMsg.contains("reauth") ||
                errMsg.contains("16") ||
                errMsg.contains("28444") ||
                errMsg.contains("developer") ||
                errMsg.contains("failed") ||
                errMsg.contains("error") ||
                errMsg.contains("unavailable") ||
                errMsg.contains("configured") ||
                errMsg.contains("caller")
            if (isPlayServicesFailure) {
                try {
                    if (performWebGoogleOAuth(activity)) {
                        onAuthSuccess()
                    } else {
                        onAuthError(formatAuthError(context, "Google Sign-In did not create an active session."))
                    }
                } catch (fallbackError: CancellationException) {
                    throw fallbackError
                } catch (fallbackError: Exception) {
                    Log.e(AUTH_TAG, "Google web fallback sign-in failed", fallbackError)
                    onAuthError(formatAuthError(context, fallbackError.localizedMessage ?: "Google Sign-In failed"))
                }
            } else {
                onAuthCancelled()
            }
        } catch (e: GetCredentialException) {
            Log.w(AUTH_TAG, "CredentialManager failed (${e.javaClass.simpleName}), using web fallback", e)
            try {
                if (performWebGoogleOAuth(activity)) {
                    onAuthSuccess()
                } else {
                    onAuthError(formatAuthError(context, "Google Sign-In did not create an active session."))
                }
            } catch (fallbackError: CancellationException) {
                throw fallbackError
            } catch (fallbackError: Exception) {
                Log.e(AUTH_TAG, "Google web fallback sign-in failed", fallbackError)
                onAuthError(formatAuthError(context, fallbackError.localizedMessage ?: "Google Sign-In failed"))
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(AUTH_TAG, "Google Sign-In failed", e)
            onAuthError(formatAuthError(context, e.localizedMessage ?: "Google Sign-In failed"))
        }
    }
}

fun signOutUser(
    credentialManager: CredentialManager?,
    scope: CoroutineScope,
    onSignOutComplete: () -> Unit = {},
) {
    scope.launch {
        withContext(NonCancellable) {
            try {
                credentialManager?.clearCredentialState(ClearCredentialStateRequest())
            } catch (e: Exception) {
                Log.w(AUTH_TAG, "Failed to clear credential state: ${e.message}")
            } finally {
                runCatching { Firebase.auth.signOut() }
                onSignOutComplete()
            }
        }
    }
}
