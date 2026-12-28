package com.kazik.toyotadiag.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.kazik.toyotadiag.BuildConfig
import com.kazik.toyotadiag.R
import com.kazik.toyotadiag.ui.theme.*

@Composable
fun AboutScreen() {
    val context = LocalContext.current
    Column(
        Modifier.fillMaxSize().padding(20.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Spacer(Modifier.height(16.dp))
        Image(painter = painterResource(R.drawable.ic_launcher_foreground), contentDescription = null, modifier = Modifier.size(80.dp))
        Text("Kazik Toyota diag", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold, color = TextPrimary)
        Text("w${BuildConfig.VERSION_NAME}", color = TextSecondary)
        Spacer(Modifier.height(16.dp))
        Text(
            "Aplikacja wysyła komendy diagnostyczne bezpośrednio do sterowników pojazdu (ELM327 / " +
                "UDS / KWP2000). Używaj na własną odpowiedzialność, tylko w zaparkowanym samochodzie — " +
                "kalibracje i kodowanie mogą zmienić zachowanie systemów bezpieczeństwa.",
            color = TextSecondary,
            style = MaterialTheme.typography.bodyMedium,
        )
        Spacer(Modifier.height(16.dp))
        TextButton(onClick = {
            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://github.com/${BuildConfig.GITHUB_REPO}")))
        }) { Text("Zobacz kod źródłowy na GitHubie") }
    }
}
