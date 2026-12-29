package com.scamshield.ai.ui.screens

import android.content.Context
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.autofill.ContentType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentType
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.GetCredentialException
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.android.libraries.identity.googleid.GoogleIdTokenParsingException
import com.scamshield.ai.BuildConfig
import com.scamshield.ai.R
import com.scamshield.ai.data.InAppSignIn
import com.scamshield.ai.data.SignInError
import com.scamshield.ai.data.SignInState
import com.scamshield.ai.data.SignInStep
import com.scamshield.ai.ui.components.*
import com.scamshield.ai.ui.theme.shield
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class SignInViewModel @Inject constructor(private val flow: InAppSignIn) : ViewModel() {
    val state = flow.state
    fun go(step: SignInStep) = flow.start(step)
    fun act(f: suspend InAppSignIn.() -> Unit) = viewModelScope.launch { flow.f() }
    /** Android's own account picker, over the app. [website] is the way out for phones where Google's picker does not work. */
    fun google(ctx: Context, website: () -> Unit) = viewModelScope.launch {
        val client = flow.googleClient() ?: return@launch
        when (val g = pickGoogle(ctx, client)) { is Picked.Token -> flow.google(g.value); Picked.Closed -> Unit; Picked.Unavailable -> website() }
    }
}

private sealed interface Picked { data class Token(val value: String) : Picked; data object Closed : Picked; data object Unavailable : Picked }

private suspend fun pickGoogle(ctx: Context, client: String): Picked = try {
    val c = CredentialManager.create(ctx).getCredential(ctx, GetCredentialRequest.Builder().addCredentialOption(GetSignInWithGoogleOption.Builder(client).build()).build()).credential
    if (c is CustomCredential && c.type == GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) Picked.Token(GoogleIdTokenCredential.createFrom(c.data).idToken) else Picked.Unavailable
} catch (e: GetCredentialCancellationException) {
    // Google also reports "[16] Account reauth failed" as a cancellation when the app is not registered with it. Only a real one is silent.
    if (e.message?.startsWith("[16]") == true) Picked.Unavailable else Picked.Closed
} catch (_: GetCredentialException) { Picked.Unavailable } catch (_: GoogleIdTokenParsingException) { Picked.Unavailable }

private fun words(e: SignInError) = when (e) {
    SignInError.EMPTY -> R.string.si_e_empty; SignInError.NO_ACCOUNT -> R.string.si_e_none; SignInError.WRONG_PASSWORD -> R.string.si_e_password; SignInError.NO_PASSWORD -> R.string.si_e_google
    SignInError.WRONG_CODE -> R.string.si_e_code; SignInError.OLD_CODE -> R.string.si_e_old; SignInError.EMAIL_TAKEN -> R.string.si_e_email_taken; SignInError.NAME_TAKEN -> R.string.si_e_name_taken
    SignInError.BAD_EMAIL -> R.string.si_e_email; SignInError.BAD_NAME -> R.string.si_e_name; SignInError.SHORT_PASSWORD -> R.string.si_e_short; SignInError.LEAKED_PASSWORD -> R.string.si_e_leaked
    SignInError.AGREE -> R.string.si_e_agree; SignInError.WAIT -> R.string.si_e_wait; SignInError.LOCKED -> R.string.si_e_locked; SignInError.OFFLINE -> R.string.acc_e_offline; SignInError.WEBSITE -> R.string.si_e_website
}
fun signInTitle(s: SignInStep) = when (s) { SignInStep.START -> R.string.acc_sign_in; SignInStep.CREATE -> R.string.si_create; SignInStep.DETAILS -> R.string.si_details; SignInStep.CODE -> R.string.si_code_title; SignInStep.NEW_PASSWORD -> R.string.si_new_password }

/** Passwords and codes live in memory only: never in saved state, so Android does not write them anywhere when it puts the app aside. */
@Composable
fun ColumnScope.SignInForm(s: SignInState, vm: SignInViewModel, onWebsite: () -> Unit) {
    val ctx = LocalContext.current; val focus = LocalFocusManager.current
    var who by rememberSaveable { mutableStateOf("") }; var name by rememberSaveable { mutableStateOf("") }; var agreed by rememberSaveable { mutableStateOf(false) }
    var password by remember { mutableStateOf("") }; var code by remember(s.step) { mutableStateOf("") }
    LaunchedEffect(s.step) { if (s.step != SignInStep.CREATE && s.step != SignInStep.START) password = "" }
    fun act(f: suspend InAppSignIn.() -> Unit) { focus.clearFocus(); vm.act(f) }

    s.error?.let { Notice(stringResource(words(it)), modifier = Modifier.padding(bottom = 14.dp).testTag("sign_in_error"), icon = Icons.Rounded.ErrorOutline) }
    // Only for the few accounts these screens cannot handle.
    if (s.error == SignInError.WEBSITE) { QuietButton(stringResource(R.string.si_website), onWebsite, Modifier.fillMaxWidth(), Icons.Rounded.OpenInBrowser); Spacer(Modifier.height(14.dp)) }

    when (s.step) {
        SignInStep.START -> {
            Soft(stringResource(R.string.acc_intro), Modifier.padding(bottom = 16.dp))
            Google(s, vm, ctx, onWebsite)
            Field(who, { who = it.take(254) }, stringResource(R.string.si_who), Modifier.testTag("who").semantics { contentType = ContentType.Username + ContentType.EmailAddress }, keyboard = KeyboardOptions(autoCorrectEnabled = false, keyboardType = KeyboardType.Email))
            Spacer(Modifier.height(10.dp)); Password(password, { password = it }, stringResource(R.string.si_password), ContentType.Password)
            TextButton({ act { forgot(who) } }, Modifier.align(Alignment.End).testTag("forgot"), enabled = !s.busy) { Text(stringResource(R.string.si_forgot), color = shield.cyan, style = MaterialTheme.typography.labelMedium) }
            Spacer(Modifier.height(4.dp)); BigButton(stringResource(if (s.busy) R.string.acc_busy else R.string.acc_sign_in), { act { password(who, password) } }, Modifier.testTag("sign_in"), busy = s.busy)
            Spacer(Modifier.height(10.dp)); QuietButton(stringResource(R.string.si_create), { vm.go(SignInStep.CREATE) }, Modifier.fillMaxWidth().testTag("create"), enabled = !s.busy)
            Spacer(Modifier.height(20.dp)); Panel(padding = 14.dp) { Row2(Icons.Rounded.TravelExplore, stringResource(R.string.acc_p1), stringResource(R.string.acc_p1b)); Row2(Icons.Rounded.Lock, stringResource(R.string.acc_p3), stringResource(R.string.acc_p3b)) }
        }
        SignInStep.CREATE -> {
            Google(s, vm, ctx, onWebsite)
            Field(who, { who = it.take(254) }, stringResource(R.string.si_email), Modifier.testTag("who").semantics { contentType = ContentType.NewUsername + ContentType.EmailAddress }, keyboard = KeyboardOptions(autoCorrectEnabled = false, keyboardType = KeyboardType.Email))
            Spacer(Modifier.height(10.dp)); Name(name) { name = it }
            Spacer(Modifier.height(10.dp)); Password(password, { password = it }, stringResource(R.string.si_password), ContentType.NewPassword); Soft(stringResource(R.string.si_password_hint, InAppSignIn.SHORTEST), Modifier.padding(top = 4.dp))
            Agree(agreed, ctx) { agreed = it }
            BigButton(stringResource(if (s.busy) R.string.acc_busy else R.string.si_create), { act { create(who, name, password, agreed) } }, Modifier.testTag("create_go"), busy = s.busy)
        }
        SignInStep.DETAILS -> {
            Text(stringResource(R.string.si_details_b), Modifier.padding(bottom = 14.dp), style = MaterialTheme.typography.bodyLarge)
            Name(name) { name = it }; Agree(agreed, ctx) { agreed = it }
            BigButton(stringResource(if (s.busy) R.string.acc_busy else R.string.si_create), { act { details(name, agreed) } }, Modifier.testTag("details_go"), busy = s.busy)
        }
        SignInStep.CODE -> {
            Text(stringResource(R.string.si_code_b, s.sentTo), Modifier.padding(bottom = 14.dp), style = MaterialTheme.typography.bodyLarge)
            Field(code, { v -> code = v.filter { it.isDigit() }.take(6) }, stringResource(R.string.si_code), Modifier.testTag("code").semantics { contentType = ContentType.SmsOtpCode }, mono = true, keyboard = KeyboardOptions(keyboardType = KeyboardType.NumberPassword))
            Spacer(Modifier.height(14.dp)); BigButton(stringResource(if (s.busy) R.string.acc_busy else R.string.si_continue), { act { code(code) } }, Modifier.testTag("code_go"), busy = s.busy)
            Spacer(Modifier.height(10.dp)); QuietButton(stringResource(R.string.si_resend), { act { resend() } }, Modifier.fillMaxWidth(), Icons.Rounded.Refresh, enabled = !s.busy)
            if (s.resent) Done(stringResource(R.string.si_resent))
            Soft(stringResource(R.string.si_code_warn), Modifier.padding(top = 14.dp))
        }
        SignInStep.NEW_PASSWORD -> {
            Password(password, { password = it }, stringResource(R.string.si_new_password), ContentType.NewPassword); Soft(stringResource(R.string.si_password_hint, InAppSignIn.SHORTEST), Modifier.padding(top = 4.dp, bottom = 14.dp))
            BigButton(stringResource(if (s.busy) R.string.acc_busy else R.string.si_save_password), { act { newPassword(password) } }, Modifier.testTag("new_password_go"), busy = s.busy)
        }
    }
}

@Composable
private fun Google(s: SignInState, vm: SignInViewModel, ctx: Context, onWebsite: () -> Unit) {
    QuietButton(stringResource(R.string.si_google), { vm.google(ctx, onWebsite) }, Modifier.fillMaxWidth().testTag("google"), Icons.Rounded.AccountCircle, enabled = !s.busy)
    Row(Modifier.padding(vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) { HorizontalDivider(Modifier.weight(1f), color = shield.line); Soft(stringResource(R.string.si_or), Modifier.padding(horizontal = 12.dp)); HorizontalDivider(Modifier.weight(1f), color = shield.line) }
}

@Composable
internal fun Password(value: String, onChange: (String) -> Unit, label: String, type: ContentType, tag: String = "password") {
    var shown by remember { mutableStateOf(false) }
    Field(value, { onChange(it.take(200)) }, label, Modifier.testTag(tag).semantics { contentType = type }, keyboard = KeyboardOptions(autoCorrectEnabled = false, keyboardType = KeyboardType.Password), visual = if (shown) VisualTransformation.None else PasswordVisualTransformation(),
        trailing = { IconButton({ shown = !shown }) { Icon(if (shown) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility, stringResource(if (shown) R.string.si_hide else R.string.si_show), tint = shield.soft) } })
}

@Composable
internal fun Name(value: String, onChange: (String) -> Unit) = Field(value, { onChange(it.take(64)) }, stringResource(R.string.si_name), Modifier.testTag("name"), keyboard = KeyboardOptions(autoCorrectEnabled = false, keyboardType = KeyboardType.Ascii))

@Composable
private fun Agree(on: Boolean, ctx: Context, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().padding(top = 12.dp).clickable(role = Role.Checkbox) { onChange(!on) }.heightIn(min = 48.dp).testTag("agree"), verticalAlignment = Alignment.CenterVertically) {
        Checkbox(on, null, colors = CheckboxDefaults.colors(checkedColor = shield.electric, uncheckedColor = shield.soft, checkmarkColor = shield.onElectric)); Text(stringResource(R.string.si_agree), Modifier.padding(start = 12.dp), style = MaterialTheme.typography.bodyMedium)
    }
    Row(Modifier.padding(bottom = 10.dp)) { listOf("terms" to R.string.terms, "privacy" to R.string.policy).forEach { (p, t) -> TextButton({ browse(ctx, BuildConfig.SITE_URL + p) }) { Text(stringResource(t), color = shield.cyan, style = MaterialTheme.typography.labelMedium) } } }
}
