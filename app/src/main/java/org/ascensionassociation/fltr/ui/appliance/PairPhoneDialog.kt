package org.ascensionassociation.fltr.ui.appliance

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.SecureFlagPolicy
import com.google.zxing.BarcodeFormat
import com.journeyapps.barcodescanner.BarcodeEncoder

/**
 * The pairing QR code for another parent's phone to scan: with FLTR 0.6.0,
 * a code the appliance made that pairs one phone within 10 minutes
 * ([invited]); before, this phone's own pairing.
 */
@Composable
fun PairPhoneDialog(link: String?, invited: Boolean, onDismiss: () -> Unit) = QrDialog(
    link = link,
    title = "Pair another admin phone",
    text = "On the other phone, join your home Wi-Fi, install FLTR and scan this code. " +
        "It can then do everything this phone can." +
        if (invited) " The code pairs one phone, within 10 minutes." else "",
    note = if (invited) "Show it only to people you trust. You can remove a phone later under Admin phones."
    else "Show it only to people you trust. Removing a phone later unpairs every phone, and each one pairs again.",
    description = "Pairing QR code",
    onDismiss = onDismiss,
)

/**
 * A QR code for another phone to scan, or a spinner until there's a [link].
 * It's a secret, so show the dialog only after the phone's unlock; it keeps
 * out of screenshots and the recent apps screen. [status] says, with a small
 * spinner, what the app is waiting for.
 */
@Composable
internal fun QrDialog(
    link: String?,
    title: String,
    text: String,
    note: String,
    description: String,
    onDismiss: () -> Unit,
    status: String? = null,
) {
    val qr = remember(link) {
        link?.let {
            runCatching { BarcodeEncoder().encodeBitmap(it, BarcodeFormat.QR_CODE, 720, 720).asImageBitmap() }.getOrNull()
        }
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(securePolicy = SecureFlagPolicy.SecureOn),
        title = { Text(title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(text)
                if (link == null) {
                    CircularProgressIndicator(Modifier.padding(24.dp))
                } else if (qr != null) {
                    // Black on white whatever the theme, so every scanner can read it.
                    Image(
                        bitmap = qr,
                        contentDescription = description,
                        filterQuality = FilterQuality.None,
                        modifier = Modifier
                            .widthIn(max = 280.dp)
                            .fillMaxWidth()
                            .aspectRatio(1f)
                            .background(Color.White, MaterialTheme.shapes.small)
                            .padding(8.dp),
                    )
                } else {
                    Text("Couldn't make the QR code.", color = MaterialTheme.colorScheme.error)
                }
                if (link != null && status != null) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                        Text(status, style = MaterialTheme.typography.bodyMedium)
                    }
                }
                Text(
                    note,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        },
        confirmButton = { TextButton(shape = MaterialTheme.shapes.small, onClick = onDismiss) { Text("Done") } },
    )
}
