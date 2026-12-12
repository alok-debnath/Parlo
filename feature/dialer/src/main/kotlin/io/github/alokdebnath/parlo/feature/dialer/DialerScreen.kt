package io.github.alokdebnath.parlo.feature.dialer

import android.Manifest
import android.annotation.SuppressLint
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Backspace
import androidx.compose.material.icons.filled.Call
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.navigation3.runtime.NavKey
import io.github.alokdebnath.parlo.core.designsystem.theme.ParloTheme
import kotlinx.serialization.Serializable

@Serializable
data class DialerKey(val initialNumber: String = "") : NavKey

private val KEYS = listOf(
    listOf("1", "2", "3"),
    listOf("4", "5", "6"),
    listOf("7", "8", "9"),
    listOf("*", "0", "#"),
)

@SuppressLint("MissingPermission") // Checked just before the call is placed.
@Composable
fun DialerScreen(
    initialNumber: String,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: DialerViewModel = androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel(),
) {
    val context = LocalContext.current
    var number by rememberSaveable { mutableStateOf(initialNumber) }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted && number.isNotBlank()) viewModel.call(number)
    }

    Keypad(
        number = number,
        onKey = {
            number += it
            if (viewModel.handleSecretCode(number)) number = ""
        },
        onDelete = { number = number.dropLast(1) },
        onCall = {
            if (number.isBlank()) return@Keypad
            val granted = ContextCompat.checkSelfPermission(context, Manifest.permission.CALL_PHONE) ==
                PackageManager.PERMISSION_GRANTED
            if (granted) viewModel.call(number) else permission.launch(Manifest.permission.CALL_PHONE)
        },
        modifier = modifier,
    )
}

@Composable
private fun Keypad(
    number: String,
    onKey: (String) -> Unit,
    onDelete: () -> Unit,
    onCall: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier.fillMaxSize().padding(24.dp),
        verticalArrangement = Arrangement.Bottom,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = number,
                style = MaterialTheme.typography.displaySmall,
                textAlign = TextAlign.Center,
                maxLines = 1,
                modifier = Modifier.weight(1f),
            )
            if (number.isNotEmpty()) {
                IconButton(onClick = onDelete) {
                    Icon(
                        Icons.AutoMirrored.Filled.Backspace,
                        contentDescription = stringResource(R.string.feature_dialer_delete),
                    )
                }
            }
        }
        Spacer(Modifier.height(24.dp))
        KEYS.forEach { row ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                row.forEach { key ->
                    TextButton(onClick = { onKey(key) }, modifier = Modifier.size(80.dp)) {
                        Text(key, style = MaterialTheme.typography.headlineMedium)
                    }
                }
            }
        }
        Spacer(Modifier.height(16.dp))
        FilledIconButton(
            onClick = onCall,
            modifier = Modifier.size(72.dp),
            colors = IconButtonDefaults.filledIconButtonColors(
                containerColor = MaterialTheme.colorScheme.primary,
            ),
        ) {
            Icon(Icons.Filled.Call, contentDescription = stringResource(R.string.feature_dialer_call))
        }
    }
}

@Preview(showBackground = true)
@Composable
private fun KeypadPreview() {
    ParloTheme {
        Keypad(number = "+91 98765", onKey = {}, onDelete = {}, onCall = {})
    }
}
