package com.Tumbuhbersama

import androidx.credentials.exceptions.GetCredentialCustomException
import androidx.credentials.exceptions.NoCredentialException
import com.Tumbuhbersama.ui.auth.formatGoogleSignInError
import org.junit.Assert.assertTrue
import org.junit.Test

class GoogleSignInErrorUnitTest {

    @Test
    fun formatGoogleSignInError_explainsDeveloperConsole28444InIndonesian() {
        val ex = GetCredentialCustomException(
            type = "com.google.android.libraries.identity.googleid.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL",
            errorMessage = "[28444] Developer console is not set up correctly.",
        )
        val formatted = formatGoogleSignInError(ex)
        assertTrue(formatted.contains("28444"))
        assertTrue(formatted.contains("SHA-1"))
    }

    @Test
    fun formatGoogleSignInError_handlesNoCredentialException() {
        val ex = NoCredentialException("No credentials available")
        val formatted = formatGoogleSignInError(ex)
        assertTrue(formatted.contains("akun Google"))
    }
}
