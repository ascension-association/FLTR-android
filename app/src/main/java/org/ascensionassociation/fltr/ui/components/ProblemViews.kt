package org.ascensionassociation.fltr.ui.components

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.LinkOff
import androidx.compose.material.icons.rounded.WifiOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import org.ascensionassociation.fltr.data.LOCAL_NETWORK_PERMISSION
import org.ascensionassociation.fltr.ui.Problem

private fun Problem.title(): String = when (this) {
    is Problem.OffHomeNetwork -> if (onLocalNetwork) "Can't reach FLTR" else "Connect to your home Wi-Fi"
    Problem.AwayUnreachable -> "Can't reach FLTR"
    Problem.LocalNetworkBlocked -> "Allow FLTR on your home Wi-Fi"
    Problem.Unpaired -> "This phone was unpaired"
    Problem.WrongAppliance -> "That's not your FLTR appliance"
    is Problem.RateLimited -> "Too many tries"
    is Problem.Other -> "Something went wrong"
}

private fun Problem.body(): String = when (this) {
    is Problem.OffHomeNetwork ->
        if (onLocalNetwork) "FLTR only answers on your home network. Check that this phone is on your home Wi-Fi " +
            "(not a guest network) and that the FLTR appliance is plugged in."
        else "For safety, FLTR can only be managed from your home network. Join your home Wi-Fi and we'll reconnect."
    Problem.AwayUnreachable -> "Your FLTR appliance isn't answering, at home or away. Check that it's plugged in and " +
        "your home internet is working; it can take a minute after the appliance starts."
    Problem.LocalNetworkBlocked -> "Android needs your OK for FLTR to reach the appliance on your home Wi-Fi. " +
        "Tap Allow, then allow Nearby devices."
    Problem.Unpaired -> "Someone reset FLTR's pairing. Show a new code with “ramekin restart fltr”, then scan it."
    Problem.WrongAppliance -> "A different device now answers at your FLTR appliance's address, so we stopped to keep your " +
        "settings safe. If you reinstalled FLTR, pair again."
    is Problem.RateLimited -> "FLTR is pausing logins from this phone" +
        (seconds?.let { " for $it seconds" } ?: "") + ". Try again shortly."
    is Problem.Other -> message
}

/**
 * Asks again for Android 17's local network permission ("Nearby devices"),
 * then calls [onAllowed]. Once Android won't show the prompt any more (it
 * was turned down twice), says what to tap and opens the app's page in
 * Settings instead; coming back from there refreshes anyway, as the app
 * polls when it's on screen.
 */
@Composable
private fun rememberAllowLocalNetwork(onAllowed: () -> Unit): () -> Unit {
    val context = LocalContext.current
    val allowed by rememberUpdatedState(onAllowed)
    var explain by remember { mutableStateOf(false) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) allowed()
    }
    if (explain) {
        AlertDialog(
            onDismissRequest = { explain = false },
            title = { Text("Allow Nearby devices") },
            text = {
                Text(
                    "Android will open FLTR's App info. Tap Permissions, then Nearby devices, then Allow. " +
                        "Then come back to FLTR.",
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    explain = false
                    context.startActivity(
                        Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null)),
                    )
                }) { Text("Open settings") }
            },
            dismissButton = { TextButton(onClick = { explain = false }) { Text("Cancel") } },
        )
    }
    return {
        val activity = context.findActivity()
        if (activity != null && activity.shouldShowRequestPermissionRationale(LOCAL_NETWORK_PERMISSION)) {
            launcher.launch(LOCAL_NETWORK_PERMISSION)
        } else {
            explain = true
        }
    }
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

/** The problem's button: pair again, allow the local network, or try again. */
@Composable
private fun action(problem: Problem, onRetry: () -> Unit, onPairAgain: () -> Unit): Pair<String, () -> Unit> {
    val allow = rememberAllowLocalNetwork(onRetry)
    return when (problem) {
        Problem.Unpaired, Problem.WrongAppliance -> "Pair again" to onPairAgain
        Problem.LocalNetworkBlocked -> "Allow" to allow
        else -> "Try again" to onRetry
    }
}

/** Full-screen problem, for when there is nothing loaded to show underneath. */
@Composable
fun ProblemState(problem: Problem, onRetry: () -> Unit, onPairAgain: () -> Unit, modifier: Modifier = Modifier) {
    val primary = action(problem, onRetry, onPairAgain)
    Illustrated(
        title = problem.title(),
        body = problem.body(),
        modifier = modifier,
        primary = primary,
        secondary = if (primary.first != "Try again") "Try again" to onRetry else null,
    )
}

/** Slim banner above stale data. */
@Composable
fun ProblemBanner(problem: Problem, onRetry: () -> Unit, onPairAgain: () -> Unit, modifier: Modifier = Modifier) {
    val needsPairing = problem is Problem.Unpaired || problem is Problem.WrongAppliance
    val (label, onClick) = action(problem, onRetry, onPairAgain)
    Surface(
        modifier = modifier.fillMaxWidth(),
        color = MaterialTheme.colorScheme.tertiaryContainer,
        contentColor = MaterialTheme.colorScheme.onTertiaryContainer,
        shape = MaterialTheme.shapes.medium,
    ) {
        Row(
            Modifier.padding(start = 16.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Icon(
                if (needsPairing) Icons.Rounded.LinkOff else Icons.Rounded.WifiOff,
                contentDescription = null,
                modifier = Modifier.size(20.dp),
            )
            Text(problem.title(), style = MaterialTheme.typography.labelLarge, modifier = Modifier.weight(1f))
            TextButton(shape = MaterialTheme.shapes.small, onClick = onClick) {
                Text(if (label == "Try again") "Retry" else label)
            }
        }
    }
}
