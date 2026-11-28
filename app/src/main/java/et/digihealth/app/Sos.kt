@file:OptIn(ExperimentalMaterial3Api::class)

package et.digihealth.app

import android.Manifest
import android.content.ActivityNotFoundException
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.Row
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Call
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp

val SosRed = Color(0xFFC62828)

/** Emergency help for patients: phone now, request an ambulance, or request one with the phone's position filled in. */
@Composable
fun SosSheet(
    profile: AppProfile,
    onDismiss: () -> Unit,
    onRequest: () -> Unit,
    onWithLocation: (String) -> Unit,
) {
    val ctx = LocalContext.current
    var finding by remember { mutableStateOf(false) }
    var failed by remember { mutableStateOf(false) }
    val alive = remember { booleanArrayOf(true) }
    DisposableEffect(Unit) { onDispose { alive[0] = false } }

    fun locate() {
        finding = true
        failed = false
        Locator.find(ctx) { loc ->
            if (!alive[0]) return@find
            finding = false
            if (loc == null) failed = true else onWithLocation(Locator.describe(loc))
        }
    }

    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { grants ->
        if (grants.values.any { it }) locate() else onRequest()
    }

    fun hasLocationPermission(): Boolean =
        ctx.checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED ||
            ctx.checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED

    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 24.dp).padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(stringResource(R.string.sos_title), style = MaterialTheme.typography.headlineSmall)
            Text(stringResource(R.string.sos_note), style = MaterialTheme.typography.bodyMedium)
            if (profile.emergencyNumber.isNotBlank()) {
                Button(
                    onClick = {
                        try {
                            ctx.startActivity(Intent(Intent.ACTION_DIAL, Uri.parse("tel:${profile.emergencyNumber}")))
                        } catch (e: ActivityNotFoundException) {
                            // a tablet without a dialler: the other two choices still work
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
                    colors = ButtonDefaults.buttonColors(containerColor = SosRed, contentColor = Color.White),
                ) {
                    Icon(Icons.Filled.Call, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text(stringResource(R.string.sos_call, profile.emergencyNumber))
                }
            }
            FilledTonalButton(onClick = onRequest, modifier = Modifier.fillMaxWidth()) {
                Text(stringResource(R.string.sos_request))
            }
            OutlinedButton(
                onClick = {
                    if (hasLocationPermission()) locate()
                    else permission.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION))
                },
                enabled = !finding,
                modifier = Modifier.fillMaxWidth(),
            ) {
                if (finding) {
                    CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                    Spacer(Modifier.width(8.dp))
                }
                Text(stringResource(if (finding) R.string.sos_finding else R.string.sos_request_location))
            }
            if (failed) Text(stringResource(R.string.sos_no_location), color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
        }
    }
}
