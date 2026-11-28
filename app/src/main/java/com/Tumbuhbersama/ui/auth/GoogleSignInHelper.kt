package com.Tumbuhbersama.ui.auth

import android.app.Activity
import android.content.Context
import android.util.Log
import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.GetCredentialException
import androidx.credentials.exceptions.NoCredentialException
import com.Tumbuhbersama.R
import com.google.android.libraries.identity.googleid.GetGoogleIdOption
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential.Companion.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseAuthException
import com.google.firebase.auth.FirebaseAuthRecentLoginRequiredException
import com.google.firebase.auth.FirebaseAuthUserCollisionException
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.GoogleAuthProvider
import com.google.firebase.auth.auth
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext

private const val TAG = "Auth"

data class AuthAccountSnapshot(
    val uid: String = "",
    val isAnonymous: Boolean = false,
    val email: String? = null,
    val displayName: String? = null,
    val isSignedIn: Boolean = false,
)

fun FirebaseUser?.toAuthSnapshot(): AuthAccountSnapshot {
    if (this == null) return AuthAccountSnapshot()
    return AuthAccountSnapshot(
        uid = uid,
        isAnonymous = isAnonymous,
        email = email,
        displayName = displayName,
        isSignedIn = true,
    )
}

fun observeAuthAccountFlow(auth: FirebaseAuth = Firebase.auth): Flow<AuthAccountSnapshot> = callbackFlow {
    fun emitSnapshot() {
        trySend(auth.currentUser.toAuthSnapshot())
    }
    emitSnapshot()
    val authListener = FirebaseAuth.AuthStateListener { emitSnapshot() }
    val tokenListener = FirebaseAuth.IdTokenListener { emitSnapshot() }
    auth.addAuthStateListener(authListener)
    auth.addIdTokenListener(tokenListener)
    awaitClose {
        auth.removeAuthStateListener(authListener)
        auth.removeIdTokenListener(tokenListener)
    }
}

fun attemptAutoSignIn(
    context: Context,
    credentialManager: CredentialManager,
    scope: CoroutineScope,
    onAuthSuccess: () -> Unit,
    onUnauthenticated: () -> Unit,
) {
    if (runCatching { Firebase.auth.currentUser }.getOrNull() != null) {
        onAuthSuccess()
        return
    }
    val clientId = resolveWebClientId(context)
    if (clientId.isNullOrBlank()) {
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
            val result = credentialManager.getCredential(context, request)
            val cred = result.credential
            if (cred is CustomCredential && cred.type == TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
                val token = GoogleIdTokenCredential.createFrom(cred.data).idToken
                Firebase.auth.signInWithCredential(GoogleAuthProvider.getCredential(token, null)).await()
                onAuthSuccess()
            } else {
                onUnauthenticated()
            }
        } catch (_: Exception) {
            onUnauthenticated()
        }
    }
}

fun onGoogleSignInClicked(
    context: Context,
    credentialManager: CredentialManager,
    scope: CoroutineScope,
    onAuthSuccess: () -> Unit,
    onAuthError: (String) -> Unit,
    onAuthCancelled: () -> Unit,
) {
    val activity = context as? Activity
    if (activity == null) {
        onAuthError("Konteks aktivitas tidak ditemukan.")
        return
    }
    val clientId = resolveWebClientId(context)
    if (clientId.isNullOrBlank()) {
        onAuthError("Konfigurasi Google Sign-In (Web Client ID) belum ada di google-services.json. Aktifkan Google Sign-In & tambahkan SHA-1 di Firebase Console lalu unduh ulang google-services.json.")
        return
    }
    val signInOption = GetSignInWithGoogleOption.Builder(serverClientId = clientId).build()
    val request = GetCredentialRequest.Builder()
        .addCredentialOption(signInOption)
        .build()

    scope.launch {
        try {
            val result = credentialManager.getCredential(activity, request)
            val cred = result.credential
            if (cred is CustomCredential && cred.type == TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
                val token = GoogleIdTokenCredential.createFrom(cred.data).idToken
                Firebase.auth.signInWithCredential(GoogleAuthProvider.getCredential(token, null)).await()
                onAuthSuccess()
            } else {
                onAuthError("Tipe kredensial tidak dikenali.")
            }
        } catch (e: GetCredentialCancellationException) {
            Log.w(TAG, "Google Sign-In cancelled or dismissed: ${e.message}", e)
            onAuthCancelled()
        } catch (e: Exception) {
            Log.e(TAG, "Google Sign-In failed", e)
            onAuthError(formatGoogleSignInError(e))
        }
    }
}

fun linkAnonymousAccountWithGoogle(
    context: Context,
    credentialManager: CredentialManager,
    scope: CoroutineScope,
    onLinkSuccess: () -> Unit,
    onLinkError: (String) -> Unit,
    onLinkCancelled: () -> Unit,
) {
    val activity = context as? Activity
    if (activity == null) {
        onLinkError("Konteks aktivitas tidak ditemukan.")
        return
    }
    val user = Firebase.auth.currentUser
    if (user == null) {
        onLinkError("Sesi pengguna tidak ditemukan.")
        return
    }
    if (!user.isAnonymous) {
        onLinkSuccess()
        return
    }
    val clientId = resolveWebClientId(context)
    if (clientId.isNullOrBlank()) {
        onLinkError("Konfigurasi Google Sign-In (Web Client ID) belum tersedia di google-services.json.")
        return
    }

    val signInOption = GetSignInWithGoogleOption.Builder(serverClientId = clientId).build()
    val request = GetCredentialRequest.Builder()
        .addCredentialOption(signInOption)
        .build()

    scope.launch {
        try {
            val result = credentialManager.getCredential(activity, request)
            val cred = result.credential
            if (cred is CustomCredential && cred.type == TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
                val token = GoogleIdTokenCredential.createFrom(cred.data).idToken
                val googleCred = GoogleAuthProvider.getCredential(token, null)
                user.linkWithCredential(googleCred).await()
                user.reload().await()
                // Force-refresh ID token so Firestore security rules reflect the linked Google provider
                user.getIdToken(true).await()
                onLinkSuccess()
            } else {
                onLinkError("Tipe kredensial Google tidak dikenali.")
            }
        } catch (e: GetCredentialCancellationException) {
            Log.w(TAG, "Google account link cancelled: ${e.message}", e)
            onLinkCancelled()
        } catch (e: FirebaseAuthUserCollisionException) {
            Log.w(TAG, "Google account collision during link", e)
            onLinkError("Akun Google ini sudah terhubung ke akun lain. Pilih akun Google lain untuk menjaga data ruanganmu saat ini.")
        } catch (e: FirebaseAuthException) {
            if (e.errorCode == "ERROR_PROVIDER_ALREADY_LINKED") {
                runCatching {
                    user.reload().await()
                    user.getIdToken(true).await()
                }
                onLinkSuccess()
            } else {
                Log.e(TAG, "FirebaseAuth error linking account: ${e.errorCode}", e)
                onLinkError(e.localizedMessage ?: "Gagal menautkan akun Google.")
            }
        } catch (e: Exception) {
            Log.e(TAG, "Failed to link anonymous account with Google", e)
            onLinkError(formatGoogleSignInError(e, "Gagal menautkan akun Google."))
        }
    }
}

fun signOut(
    credentialManager: CredentialManager,
    scope: CoroutineScope,
    onBeforeSignOut: suspend () -> Unit = {},
    onSignOutComplete: () -> Unit = {},
) {
    scope.launch {
        withContext(NonCancellable) {
            try {
                onBeforeSignOut()
                credentialManager.clearCredentialState(ClearCredentialStateRequest())
            } catch (e: Exception) {
                Log.w(TAG, "Failed to clear credential state: ${e.message}")
            } finally {
                Firebase.auth.signOut()
                onSignOutComplete()
            }
        }
    }
}

/**
 * Deletes the signed-in account for good.
 *
 * The room data owned by the account is removed first (through [onBeforeDelete]) because
 * Firestore writes need a valid session, then the Firebase account itself is deleted. Removing
 * the account requires a recent sign-in, so Google accounts are reauthenticated first.
 */
fun deleteAccount(
    context: Context,
    credentialManager: CredentialManager,
    scope: CoroutineScope,
    onBeforeDelete: suspend () -> Result<Unit>,
    onDeleted: () -> Unit,
    onError: (String) -> Unit,
) {
    val activity = context as? Activity
    if (activity == null) {
        onError("Konteks aktivitas tidak ditemukan.")
        return
    }
    val user = Firebase.auth.currentUser
    if (user == null) {
        onError("Sesi pengguna tidak ditemukan.")
        return
    }
    scope.launch {
        try {
            if (!user.isAnonymous) {
                val clientId = resolveWebClientId(context)
                if (clientId.isNullOrBlank()) {
                    onError("Konfigurasi Google Sign-In belum tersedia di google-services.json.")
                    return@launch
                }
                val request = GetCredentialRequest.Builder()
                    .addCredentialOption(GetSignInWithGoogleOption.Builder(serverClientId = clientId).build())
                    .build()
                val result = credentialManager.getCredential(activity, request)
                val cred = result.credential
                if (cred !is CustomCredential || cred.type != TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
                    onError("Verifikasi akun gagal. Coba lagi.")
                    return@launch
                }
                val token = GoogleIdTokenCredential.createFrom(cred.data).idToken
                user.reauthenticate(GoogleAuthProvider.getCredential(token, null)).await()
            }

            val cleanup = onBeforeDelete()
            cleanup.exceptionOrNull()?.let { error ->
                Log.e(TAG, "Failed to purge data before account deletion", error)
                onError(error.localizedMessage ?: "Gagal menghapus data ruangan. Akun belum dihapus.")
                return@launch
            }

            user.delete().await()
            runCatching { credentialManager.clearCredentialState(ClearCredentialStateRequest()) }
            onDeleted()
        } catch (e: GetCredentialCancellationException) {
            Log.w(TAG, "Account deletion cancelled: ${e.message}")
            onError("Penghapusan akun dibatalkan.")
        } catch (e: FirebaseAuthRecentLoginRequiredException) {
            Log.w(TAG, "Account deletion needs a fresh sign-in", e)
            onError("Sesi sudah terlalu lama. Keluar, masuk lagi, lalu ulangi hapus akun.")
        } catch (e: Exception) {
            Log.e(TAG, "Delete account failed", e)
            onError(formatGoogleSignInError(e, "Gagal menghapus akun."))
        }
    }
}

internal fun formatGoogleSignInError(
    error: Throwable,
    fallbackMessage: String = "Gagal masuk dengan Google.",
): String {
    val rawMessage = error.message.orEmpty()
    return when {
        rawMessage.contains("28444") ||
            rawMessage.contains("Developer console is not set up correctly", ignoreCase = true) ->
            "Konfigurasi OAuth Google (kode 28444) belum cocok untuk build ini. Pastikan SHA-1 sertifikat penandatangan debug/release sudah didaftarkan di Firebase Console dan Google Sign-In aktif."
        error is NoCredentialException ->
            "Belum ada akun Google yang aktif di perangkat/emulator ini. Tambahkan akun Google di Pengaturan perangkat lalu coba lagi."
        error is GetCredentialException && rawMessage.isNotBlank() ->
            rawMessage
        else -> error.localizedMessage?.takeIf { it.isNotBlank() } ?: fallbackMessage
    }
}

private fun resolveWebClientId(context: Context): String? {
    val defaultClientIdRes =
        context.resources.getIdentifier("default_web_client_id", "string", context.packageName)
    if (defaultClientIdRes != 0) {
        val generated = runCatching { context.getString(defaultClientIdRes) }
            .getOrNull()
            ?.takeIf { it.isNotBlank() }
        if (generated != null) return generated
    }
    return runCatching { context.getString(R.string.web_client_id) }
        .getOrNull()
        ?.takeIf { it.isNotBlank() }
}
