package com.good4.auth.presentation.login

import good4.composeapp.generated.resources.Res
import good4.composeapp.generated.resources.auth_apple_continue
import good4.composeapp.generated.resources.auth_apple_opening
import good4.composeapp.generated.resources.auth_google_continue
import good4.composeapp.generated.resources.auth_google_opening
import org.jetbrains.compose.resources.stringResource
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.good4.auth.presentation.components.AppleButtonContent

@Composable
actual fun AppleSignInButton(
    enabled: Boolean,
    loading: Boolean,
    onCredential: (idToken: String, rawNonce: String) -> Unit,
    onError: (String) -> Unit
) {
    var busy by remember { mutableStateOf(false) }

    AppleButtonContent(
        text = stringResource(if (busy) Res.string.auth_apple_opening else Res.string.auth_apple_continue),
        enabled = enabled && !busy,
        loading = loading,
        onClick = {
            val launcher = AppleSignInBridge.launcher
            if (launcher == null) {
                onError("Apple ile giriş henüz etkinleştirilmedi. Lütfen Good4 ekibiyle iletişime geçin.")
                return@AppleButtonContent
            }

            busy = true
            launcher.launch(object : AppleSignInCallback {
                override fun complete(idToken: String?, rawNonce: String?, error: String?) {
                    busy = false
                    when {
                        idToken != null && rawNonce != null -> onCredential(idToken, rawNonce)
                        error != null -> onError(error)
                    }
                }
            })
        }
    )
}
