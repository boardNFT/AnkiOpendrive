package de.schwen.openoverdrive.ui.screens

import de.schwen.openoverdrive.tr
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import de.schwen.openoverdrive.ui.components.Backdrop
import de.schwen.openoverdrive.ui.components.TrackLoopLogo
import de.schwen.openoverdrive.ui.theme.Neon

@Composable
fun ComingSoonScreen(title: String, text: String, onBack: () -> Unit) {
    Backdrop {
        Column(Modifier.fillMaxSize().statusBarsPadding().padding(horizontal = 16.dp)) {
            ScreenHeader(title, tr("In Arbeit", "In progress"), onBack)
            Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
                TrackLoopLogo(Modifier.fillMaxWidth().height(140.dp))
                Spacer(Modifier.height(16.dp))
                Text(tr("Kommt bald", "Coming soon"), style = MaterialTheme.typography.headlineMedium, color = Neon.Text)
                Spacer(Modifier.height(8.dp))
                Text(text, color = Neon.Muted, style = MaterialTheme.typography.bodyMedium)
            }
        }
    }
}
