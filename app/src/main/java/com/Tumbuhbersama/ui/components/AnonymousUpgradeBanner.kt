package com.Tumbuhbersama.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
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
import androidx.credentials.CredentialManager
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.Tumbuhbersama.ui.auth.AuthAccountSnapshot
import com.Tumbuhbersama.ui.auth.linkAnonymousAccountWithGoogle
import com.Tumbuhbersama.ui.auth.observeAuthAccountFlow

@Composable
fun AnonymousUpgradeBanner(
    onUpgradeMessage: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val authSnapshot by remember { observeAuthAccountFlow() }
        .collectAsStateWithLifecycle(initialValue = AuthAccountSnapshot())

    if (!authSnapshot.isSignedIn || !authSnapshot.isAnonymous) return

    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }
    var isLinking by remember { mutableStateOf(false) }

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .testTag("upgrade_to_google_banner"),
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.65f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.secondary),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(
                text = "Sesi Tamu Aktif · Amankan Progres",
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSecondaryContainer,
            )
            Text(
                text = "Tautkan akun Google agar ruangan, EXP pohon, catatan pagi, dan streak kalian tetap tersimpan jika berganti perangkat.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSecondaryContainer,
            )
            Button(
                onClick = {
                    isLinking = true
                    linkAnonymousAccountWithGoogle(
                        context = context,
                        credentialManager = credentialManager,
                        scope = scope,
                        onLinkSuccess = {
                            isLinking = false
                            onUpgradeMessage("Akun Google berhasil ditautkan! Semua data ruangan & progres tetap terjaga 🌱")
                        },
                        onLinkError = { msg ->
                            isLinking = false
                            onUpgradeMessage(msg)
                        },
                        onLinkCancelled = {
                            isLinking = false
                        },
                    )
                },
                enabled = !isLinking,
                shape = RoundedCornerShape(24.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("banner_link_google_button"),
            ) {
                if (isLinking) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(18.dp),
                        color = MaterialTheme.colorScheme.onPrimary,
                        strokeWidth = 2.dp,
                    )
                } else {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Rounded.Link,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Upgrade ke Akun Google")
                    }
                }
            }
        }
    }
}
