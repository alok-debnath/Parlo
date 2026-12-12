package io.github.alokdebnath.parlo.core.designsystem.component

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import io.github.alokdebnath.parlo.core.designsystem.R
import io.github.alokdebnath.parlo.core.model.CallLogEntry
import io.github.alokdebnath.parlo.core.model.NumberPresentation

/** The contact name, or the number, or why there is none ("Private number", "Payphone", "Unknown"). */
@Composable
fun CallLogEntry.displayName(resolvedName: String? = null): String = when {
    resolvedName != null -> resolvedName
    cachedName != null -> cachedName!!
    presentation == NumberPresentation.Restricted -> stringResource(R.string.core_designsystem_private_number)
    presentation == NumberPresentation.Payphone -> stringResource(R.string.core_designsystem_payphone)
    number.isNotEmpty() -> number
    else -> stringResource(R.string.core_designsystem_unknown_caller)
}
