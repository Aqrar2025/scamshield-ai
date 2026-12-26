package com.scamshield.ai.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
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
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.scamshield.ai.BuildConfig
import com.scamshield.ai.R
import com.scamshield.ai.ui.components.*
import com.scamshield.ai.ui.theme.shield
import com.scamshield.engine.Analyzer
import com.scamshield.engine.DetectionAssets

@Composable
fun AuthScreen(onBack: () -> Unit, vm: AuthViewModel = hiltViewModel(), onServer: () -> Unit) {
    val s by vm.state.collectAsStateWithLifecycle(); LaunchedEffect(s.done) { if (s.done) onBack() }
    val t = stringResource(when (s.step) { AuthStep.LOGIN -> R.string.log_in; AuthStep.REGISTER -> R.string.sign_up; AuthStep.VERIFY -> R.string.verify_email; AuthStep.FORGOT -> R.string.forgot; AuthStep.RESET -> R.string.new_password })
    Page(t, onBack) {
        if (!s.server) { Empty(Icons.Rounded.PersonOutline, stringResource(R.string.no_server), stringResource(R.string.no_server_b)) { BigButton(stringResource(R.string.set_server), onServer, icon = Icons.Rounded.Dns); Spacer(Modifier.height(10.dp)); QuietButton(stringResource(R.string.as_guest), onBack, Modifier.fillMaxWidth()) }; return@Page }
        Soft(stringResource(when (s.step) { AuthStep.LOGIN -> R.string.login_b; AuthStep.REGISTER -> R.string.register_b; AuthStep.VERIFY -> R.string.verify_b; AuthStep.FORGOT -> R.string.forgot_b; AuthStep.RESET -> R.string.reset_b })); Spacer(Modifier.height(16.dp))
        s.info?.let { Notice(stringResource(it), shield.cyan, Icons.Rounded.MarkEmailRead); Spacer(Modifier.height(12.dp)) }
        if (s.step == AuthStep.REGISTER) Field(s.name, { v -> vm.edit { it.copy(name = v.take(60)) } }, stringResource(R.string.your_name))
        if (s.step != AuthStep.VERIFY) Field(s.email, { v -> vm.edit { it.copy(email = v.take(254)) } }, stringResource(R.string.email), Modifier.testTag("email"), keyboard = KeyboardOptions(keyboardType = KeyboardType.Email)) else Text(s.email, style = MaterialTheme.typography.titleMedium)
        if (s.step in setOf(AuthStep.VERIFY, AuthStep.RESET)) Field(s.code, { v -> vm.edit { it.copy(code = v.filter(Char::isDigit).take(6)) } }, stringResource(R.string.six_digits), Modifier.testTag("code"), keyboard = KeyboardOptions(keyboardType = KeyboardType.NumberPassword), mono = true)
        if (s.step in setOf(AuthStep.LOGIN, AuthStep.REGISTER, AuthStep.RESET)) Field(s.password, vm::secret, stringResource(if (s.step == AuthStep.LOGIN) R.string.password else R.string.password_new), Modifier.testTag("password"), visual = PasswordVisualTransformation(), keyboard = KeyboardOptions(keyboardType = KeyboardType.Password))
        s.error?.let { Notice(stringResource(it), shield.critical, Icons.Rounded.ErrorOutline, Modifier.padding(top = 12.dp).testTag("auth_error")) }
        Spacer(Modifier.height(18.dp)); BigButton(stringResource(when (s.step) { AuthStep.LOGIN -> R.string.log_in; AuthStep.REGISTER -> R.string.sign_up; AuthStep.VERIFY -> R.string.verify; AuthStep.FORGOT -> R.string.send_code; AuthStep.RESET -> R.string.save_password }), vm::submit, Modifier.testTag("auth_submit"), busy = s.busy); Spacer(Modifier.height(8.dp))
        when (s.step) {
            AuthStep.LOGIN -> { Link(R.string.need_account) { vm.go(AuthStep.REGISTER) }; Link(R.string.forgot) { vm.go(AuthStep.FORGOT) }; Link(R.string.as_guest, onBack) }
            AuthStep.VERIFY -> { Link(R.string.resend) { vm.resend() }; Link(R.string.back_login) { vm.go(AuthStep.LOGIN) } }
            else -> Link(R.string.back_login) { vm.go(AuthStep.LOGIN) }
        }
    }
}
@Composable private fun Link(l: Int, f: () -> Unit) = TextButton(f) { Text(stringResource(l), color = shield.cyan, style = MaterialTheme.typography.labelLarge) }

@Composable
fun HelpScreen(onBack: () -> Unit) {
    val e = DetectionAssets.data.emergency; val ctx = LocalContext.current
    Page(stringResource(R.string.help_title), onBack) {
        Text(stringResource(R.string.help_lead), style = MaterialTheme.typography.headlineMedium); Spacer(Modifier.height(16.dp))
        BigButton(stringResource(R.string.call_997), { dial(ctx, e.hotline.number) }, Modifier.heightIn(min = 72.dp).testTag("call_997"), Icons.Rounded.Phone, color = shield.critical, onColor = if (shield.isDark) shield.ink else shield.onElectric); Text("${e.hotline.name}, ${e.hotline.hours.show()}", Modifier.padding(top = 8.dp), color = shield.soft, style = MaterialTheme.typography.bodyMedium)
        Heading(stringResource(R.string.help_order))
        e.steps.forEachIndexed { i, st -> Row(Modifier.padding(vertical = 10.dp)) { Box(Modifier.size(34.dp).clip(CircleShape).background(shield.raised), Alignment.Center) { Text("${i + 1}", style = MaterialTheme.typography.titleSmall) }; Column(Modifier.padding(start = 14.dp)) { Text(st.title.show(), style = MaterialTheme.typography.titleMedium); Soft(st.body.show()) } } }
        Spacer(Modifier.height(12.dp)); QuietButton(stringResource(R.string.call_999), { dial(ctx, e.police.number) }, Modifier.fillMaxWidth(), Icons.Rounded.LocalPolice)
        e.links.forEach { l -> Row2(Icons.Rounded.OpenInNew, l.name, l.what.show(), onClick = { open(ctx, l.url) }) }
        Text(stringResource(R.string.checked_on, e.verifiedOn), Modifier.padding(top = 16.dp), color = shield.soft, style = MaterialTheme.typography.bodySmall)
    }
}

@Composable
fun LegalScreen(doc: String, onBack: () -> Unit) {
    val (t, b) = when (doc) { "terms" -> R.string.terms to R.string.terms_text; "privacy" -> R.string.policy to R.string.policy_text; else -> R.string.about_app to R.string.about_text }
    Page(stringResource(t), onBack) {
        if (doc == "about") { ShieldMark(72.dp); Spacer(Modifier.height(12.dp)); Text(stringResource(R.string.app_name), style = MaterialTheme.typography.headlineMedium); Soft(stringResource(R.string.version, BuildConfig.VERSION_NAME, Analyzer.ENGINE_VERSION, DetectionAssets.model.version)); Spacer(Modifier.height(16.dp)) }
        stringResource(b).split("\n\n").forEach { p -> if (p.startsWith("# ")) Heading(p.drop(2)) else Text(p, Modifier.padding(bottom = 12.dp), style = MaterialTheme.typography.bodyLarge) }
    }
}
