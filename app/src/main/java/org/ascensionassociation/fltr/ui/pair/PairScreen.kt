package org.ascensionassociation.fltr.ui.pair

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.QrCodeScanner
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.SecureFlagPolicy
import com.journeyapps.barcodescanner.ScanContract
import com.journeyapps.barcodescanner.ScanOptions
import kotlinx.coroutines.launch
import org.ascensionassociation.fltr.BuildConfig
import org.ascensionassociation.fltr.data.FoundAppliance
import org.ascensionassociation.fltr.protect.ProtectPrefs
import org.ascensionassociation.fltr.ui.PairState
import org.ascensionassociation.fltr.ui.UiPrefs
import org.ascensionassociation.fltr.ui.components.Astronaut
import org.ascensionassociation.fltr.ui.components.StickerCard
import org.ascensionassociation.fltr.ui.protect.RoamingProtectionCard
import org.ascensionassociation.fltr.ui.theme.Brand

@Composable
fun PairScreen(
    state: PairState,
    onCode: (String) -> Unit,
    onFind: () -> Unit,
    onClaim: (FoundAppliance) -> Unit,
    onConfirm: (org.ascensionassociation.fltr.data.Pairing) -> Unit,
    onSaveAnyway: (org.ascensionassociation.fltr.data.Pairing) -> Unit,
    onDismiss: () -> Unit,
) {
    var showPaste by rememberSaveable { mutableStateOf(false) }
    val context = LocalContext.current
    val prefs = UiPrefs.get(context)
    // Until it's opened or closed once, open where protection is already on.
    val basicOpen = prefs.basicOpen ?: remember { ProtectPrefs.get(context).on }
    var managing by rememberSaveable { mutableStateOf(false) }
    var manageTop by remember { mutableIntStateOf(0) }
    val scroll = rememberScrollState()
    val scope = rememberCoroutineScope()
    val scanner = rememberLauncherForActivityResult(ScanContract()) { result ->
        result.contents?.let(onCode)
    }
    val scan = {
        scanner.launch(
            ScanOptions()
                .setDesiredBarcodeFormats(ScanOptions.QR_CODE)
                .setPrompt("Point at the pairing code on the other phone")
                .setBeepEnabled(false)
                .setOrientationLocked(false)
        )
    }

    Box(Modifier.fillMaxSize()) {
        Column(
            Modifier
                .fillMaxSize()
                .verticalScroll(scroll)
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .padding(horizontal = 24.dp, vertical = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Spacer(Modifier.height(16.dp))
            Surface(shape = CircleShape, color = Brand.Backdrop, modifier = Modifier.size(240.dp)) {
                Astronaut(Modifier.padding(28.dp))
            }
            Spacer(Modifier.height(24.dp))
            Text(
                "Welcome to FLTR",
                style = MaterialTheme.typography.headlineLarge,
                color = MaterialTheme.colorScheme.onBackground,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(8.dp))
            Text(
                "Internet protection for all.",
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                modifier = Modifier.widthIn(max = 420.dp),
            )
            Spacer(Modifier.height(24.dp))

            // Some phones only filter themselves (a child's, say), and a parent's gets paired: each opens what it needs.
            // The first part is remembered, so it's what opens there from then on.
            FoldButton("Basic protection", basicOpen, onClick = { prefs.setBasicOpen(!basicOpen) })
            if (basicOpen) {
                RoamingProtectionCard(paired = false, modifier = Modifier.padding(top = 16.dp).fillMaxWidth().widthIn(max = 480.dp))
            }
            Spacer(Modifier.height(if (basicOpen) 24.dp else 12.dp))
            FoldButton(
                "FLTR appliance admin",
                managing,
                onClick = {
                    managing = !managing
                    // Its steps open below the edge of most screens: bring them up.
                    if (managing) scope.launch {
                        repeat(2) { withFrameNanos {} }
                        scroll.animateScrollTo(manageTop)
                    }
                },
                modifier = Modifier.onPlaced { manageTop = it.positionInParent().y.toInt() },
            )
            if (managing) {
                Text(
                    "Plug your FLTR appliance into your router, then tap the Find button below.",
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(vertical = 16.dp),
                )

                StickerCard(Modifier.fillMaxWidth().widthIn(max = 480.dp)) {
                    Step(1, "Join your home Wi-Fi", "Pairing works at home. After that, you can also manage FLTR away from home.")
                    Step(2, "Find your appliance", "The first phone to pair with a new FLTR appliance does it with one tap.")
                    Step(
                        3,
                        "Pairing another phone?",
                        "On a phone that's already paired, open Settings, then Admin phones, and scan its pairing code with this one.",
                    )
                }

                Spacer(Modifier.height(24.dp))
                Button(shape = MaterialTheme.shapes.small, onClick = onFind, modifier = Modifier.fillMaxWidth().widthIn(max = 480.dp).height(56.dp)) {
                    Icon(Icons.Rounded.Search, contentDescription = null)
                    Spacer(Modifier.size(8.dp))
                    Text("Find my FLTR appliance")
                }
                Spacer(Modifier.height(12.dp))
                OutlinedButton(shape = MaterialTheme.shapes.small, onClick = scan, modifier = Modifier.fillMaxWidth().widthIn(max = 480.dp).height(56.dp)) {
                    Icon(Icons.Rounded.QrCodeScanner, contentDescription = null)
                    Spacer(Modifier.size(8.dp))
                    Text("Scan pairing code")
                }
                TextButton(shape = MaterialTheme.shapes.small, onClick = { showPaste = true }, modifier = Modifier.padding(top = 4.dp)) {
                    Icon(Icons.Rounded.ContentPaste, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.size(8.dp))
                    Text("Paste a pairing link instead")
                }
            }

            Text(
                "FLTR ${BuildConfig.VERSION_NAME}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 24.dp),
            )
        }
    }

    if (showPaste) {
        PasteDialog(onDismiss = { showPaste = false }, onSubmit = { showPaste = false; onCode(it) })
    }

    when (state) {
        PairState.Idle -> Unit
        PairState.Checking -> AlertDialog(
            onDismissRequest = onDismiss,
            confirmButton = { TextButton(shape = MaterialTheme.shapes.small, onClick = onDismiss) { Text("Cancel") } },
            title = { Text("Connecting…") },
            text = {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    CircularProgressIndicator(Modifier.size(28.dp))
                    Text("Saying hello to your FLTR appliance.")
                }
            },
        )
        PairState.Searching -> AlertDialog(
            onDismissRequest = onDismiss,
            confirmButton = { TextButton(shape = MaterialTheme.shapes.small, onClick = onDismiss) { Text("Cancel") } },
            title = { Text("Looking for FLTR…") },
            text = {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    CircularProgressIndicator(Modifier.size(28.dp))
                    Text("Checking your Wi-Fi network. This can take up to half a minute.")
                }
            },
        )
        is PairState.Found -> AlertDialog(
            onDismissRequest = onDismiss,
            title = { Text("Pair with this FLTR appliance?") },
            text = {
                val name = state.appliance.name.takeIf { it.isNotBlank() }?.let { "“$it” " }.orEmpty()
                Text(
                    "Found FLTR appliance $name at ${state.appliance.displayHost}. No phone has paired with it yet, " +
                        "so this one will manage it. Only continue if this is your appliance."
                )
            },
            confirmButton = { Button(shape = MaterialTheme.shapes.small, onClick = { onClaim(state.appliance) }) { Text("Pair") } },
            dismissButton = { TextButton(shape = MaterialTheme.shapes.small, onClick = onDismiss) { Text("Cancel") } },
        )
        is PairState.Confirm -> AlertDialog(
            onDismissRequest = onDismiss,
            title = { Text("Pair with this FLTR appliance?") },
            text = {
                Text(
                    "A link asked to pair this phone with the FLTR appliance at ${state.pairing.displayHost}. " +
                        "Only continue if you just scanned your own appliance's code."
                )
            },
            confirmButton = { Button(shape = MaterialTheme.shapes.small, onClick = { onConfirm(state.pairing) }) { Text("Pair") } },
            dismissButton = { TextButton(shape = MaterialTheme.shapes.small, onClick = onDismiss) { Text("Cancel") } },
        )
        is PairState.Failed -> AlertDialog(
            onDismissRequest = onDismiss,
            title = { Text("Couldn't pair") },
            text = { Text(state.message) },
            confirmButton = {
                if (state.canSearchAgain) {
                    Button(shape = MaterialTheme.shapes.small, onClick = onFind) { Text("Search again") }
                } else if (state.pairing != null) {
                    Button(shape = MaterialTheme.shapes.small, onClick = { onConfirm(state.pairing) }) { Text("Try again") }
                } else {
                    Button(shape = MaterialTheme.shapes.small, onClick = { onDismiss(); scan() }) { Text("Scan again") }
                }
            },
            dismissButton = {
                if (state.canSaveAnyway && state.pairing != null) {
                    TextButton(shape = MaterialTheme.shapes.small, onClick = { onSaveAnyway(state.pairing) }) { Text("Save anyway") }
                } else if (state.canSearchAgain) {
                    TextButton(shape = MaterialTheme.shapes.small, onClick = { onDismiss(); scan() }) { Text("Scan code instead") }
                } else {
                    TextButton(shape = MaterialTheme.shapes.small, onClick = onDismiss) { Text("Close") }
                }
            },
        )
    }
}

/** A button that opens and closes the part of the page below it. */
@Composable
private fun FoldButton(text: String, open: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Button(
        shape = MaterialTheme.shapes.small,
        onClick = onClick,
        colors = ButtonDefaults.buttonColors(
            containerColor = MaterialTheme.colorScheme.primaryContainer,
            contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
        ),
        modifier = modifier
            .fillMaxWidth()
            .widthIn(max = 480.dp)
            .height(56.dp)
            .semantics { stateDescription = if (open) "Expanded" else "Collapsed" },
    ) {
        Text(text, style = MaterialTheme.typography.titleMedium)
        Spacer(Modifier.size(8.dp))
        Icon(if (open) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore, contentDescription = null)
    }
}

@Composable
private fun Step(n: Int, title: String, body: String) {
    Row(Modifier.padding(vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
        Surface(shape = CircleShape, color = MaterialTheme.colorScheme.primary, modifier = Modifier.size(30.dp)) {
            Box(contentAlignment = Alignment.Center) {
                Text("$n", color = MaterialTheme.colorScheme.onPrimary, style = MaterialTheme.typography.labelLarge)
            }
        }
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleSmall)
            Text(body, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun PasteDialog(onDismiss: () -> Unit, onSubmit: (String) -> Unit) {
    // Not saveable, and not in screenshots: the link carries the token.
    var text by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(securePolicy = SecureFlagPolicy.SecureOn),
        title = { Text("Paste pairing link") },
        text = {
            OutlinedTextField(
                value = text,
                onValueChange = { text = it },
                placeholder = { Text("fltr://pair?…") },
                textStyle = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                minLines = 3,
                modifier = Modifier.fillMaxWidth(),
            )
        },
        confirmButton = { Button(shape = MaterialTheme.shapes.small, onClick = { onSubmit(text) }, enabled = text.isNotBlank()) { Text("Pair") } },
        dismissButton = { TextButton(shape = MaterialTheme.shapes.small, onClick = onDismiss) { Text("Cancel") } },
    )
}
