package com.scamshield.ai.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.scamshield.ai.R
import com.scamshield.ai.ui.components.*
import com.scamshield.ai.ui.theme.shield
import com.scamshield.engine.DetectionAssets

@Composable
fun HelpScreen(onBack: () -> Unit) {
    val e = DetectionAssets.data.emergency; val ctx = LocalContext.current
    Page(stringResource(R.string.help_title), onBack) {
        Text(stringResource(R.string.help_lead), style = MaterialTheme.typography.headlineMedium); Spacer(Modifier.height(16.dp))
        BigButton(stringResource(R.string.call_997), { dial(ctx, e.hotline.number) }, Modifier.heightIn(min = 72.dp).testTag("call_997"), Icons.Rounded.Phone, color = shield.critical, onColor = if (shield.isDark) shield.ink else shield.onElectric); Text("${e.hotline.name}, ${e.hotline.hours.show()}", Modifier.padding(top = 8.dp), color = shield.soft, style = MaterialTheme.typography.bodyMedium)
        Heading(stringResource(R.string.help_order))
        e.steps.forEachIndexed { i, st -> Row(Modifier.padding(vertical = 10.dp)) { Box(Modifier.size(34.dp).clip(CircleShape).background(shield.raised), Alignment.Center) { Text("${i + 1}", style = MaterialTheme.typography.titleSmall) }; Column(Modifier.padding(start = 14.dp)) { Text(st.title.show(), style = MaterialTheme.typography.titleMedium); Soft(st.body.show()) } } }
        Spacer(Modifier.height(12.dp)); QuietButton(stringResource(R.string.call_999), { dial(ctx, e.police.number) }, Modifier.fillMaxWidth(), Icons.Rounded.LocalPolice)
        e.links.filter { it.id != "interpol" }.forEach { l -> Row2(Icons.Rounded.OpenInNew, l.name, l.what.show(), onClick = { open(ctx, l.url) }) }
        Text(stringResource(R.string.checked_on, e.verifiedOn), Modifier.padding(top = 16.dp), color = shield.soft, style = MaterialTheme.typography.bodySmall)
    }
}
