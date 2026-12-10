package org.muzzzlo.player.core.designsystem.component

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import org.muzzzlo.player.core.designsystem.R
import org.muzzzlo.player.core.designsystem.theme.MuzzzloColors

/**
 * The window "Turn on …?" of a network button whose service is off (task 2.8.7, without a mockup, agent's version,
 * built like the question of the update check). It says what is sent; "Turn on" switches the service on and
 * goes on with the button, closing the window means "no".
 *
 * @param service the name of the service, for example "MusicBrainz".
 * @param sends what goes out to the service and what never does.
 */
@Composable
fun NetworkConsentDialog(
    service: String,
    sends: String,
    onAnswer: (Boolean) -> Unit,
) {
    MuzzzloDialog(
        title = stringResource(R.string.network_consent_title, service),
        onDismiss = { onAnswer(false) },
    ) {
        Text(text = sends, style = MaterialTheme.typography.bodyLarge, color = MuzzzloColors.TextPrimary)
        Text(
            text = stringResource(R.string.network_consent_settings),
            style = MaterialTheme.typography.bodyMedium,
            color = MuzzzloColors.TextSecondary,
        )
        PillButton(text = stringResource(R.string.network_consent_enable), onClick = { onAnswer(true) }, wide = true)
        ActionRow(
            icon = R.drawable.ic_close,
            text = stringResource(R.string.network_consent_no),
            onClick = { onAnswer(false) },
        )
    }
}
