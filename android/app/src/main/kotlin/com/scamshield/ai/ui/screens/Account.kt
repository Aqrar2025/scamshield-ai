package com.scamshield.ai.ui.screens

import android.content.ActivityNotFoundException
import android.content.Context
import android.net.Uri
import androidx.browser.customtabs.CustomTabsIntent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.scamshield.ai.BuildConfig
import com.scamshield.ai.R
import com.scamshield.ai.data.AccountError
import com.scamshield.ai.data.AccountRepository
import com.scamshield.ai.data.AccountState
import com.scamshield.ai.data.remote.Member
import com.scamshield.ai.ui.components.*
import com.scamshield.ai.ui.theme.shield
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class AccountViewModel @Inject constructor(private val account: AccountRepository) : ViewModel() {
    /** Null until the saved account has been read, so a signed-in person never sees "Sign in" flash by. */
    val state = account.state.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null as AccountState?)
    fun begin(language: String, open: (String) -> Unit) = viewModelScope.launch { open(account.begin(language)) }
    fun refresh() = viewModelScope.launch { account.refresh() }
    fun signOut() = viewModelScope.launch { account.signOut() }
}

/** Opens a page in the person's own browser, on top of the app. False when the phone has no browser. */
fun browse(ctx: Context, url: String): Boolean = try { CustomTabsIntent.Builder().setShowTitle(true).build().launchUrl(ctx, Uri.parse(url)); true } catch (_: ActivityNotFoundException) { false }

/** The first letter of the name or address, never a picture, which would have to be downloaded. */
@Composable
fun Initial(m: Member, size: Dp) = Box(Modifier.size(size).clip(CircleShape).background(shield.electric), Alignment.Center) { Text(m.name.ifBlank { m.email }.trim().take(1).uppercase().ifEmpty { "?" }, color = shield.onElectric, style = MaterialTheme.typography.titleMedium) }

/** Top right on the home screen, like on the website. */
@Composable
fun AccountButton(vm: AccountViewModel = hiltViewModel(), onClick: () -> Unit) {
    val s by vm.state.collectAsStateWithLifecycle(); val st = s ?: return; val m = st.member; val title = stringResource(R.string.acc_title)
    if (m != null) Box(Modifier.size(48.dp).clip(CircleShape).clickable(role = Role.Button, onClick = onClick).semantics { contentDescription = title }.testTag("account"), Alignment.Center) { Initial(m, 38.dp) }
    else Box(Modifier.heightIn(min = 44.dp).clip(CircleShape).background(shield.electric).clickable(role = Role.Button, onClick = onClick).testTag("account").padding(horizontal = 18.dp), Alignment.Center) { Text(stringResource(R.string.acc_sign_in), color = shield.onElectric, style = MaterialTheme.typography.labelLarge, maxLines = 1) }
}

@Composable
fun leftText(m: Member) = stringResource(R.string.acc_left, m.left, m.limit)

@Composable
fun AccountScreen(onBack: () -> Unit, vm: AccountViewModel = hiltViewModel()) {
    val s by vm.state.collectAsStateWithLifecycle(); val ctx = LocalContext.current; val lg = lang; var noBrowser by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { vm.refresh() }
    Page(stringResource(R.string.acc_title), onBack) {
        val st = s ?: return@Page
        if (st.member == null) st.error?.let { Notice(stringResource(when (it) { AccountError.EXPIRED -> R.string.acc_e_expired; AccountError.OFFLINE -> R.string.acc_e_offline; AccountError.SIGNED_OUT -> R.string.acc_e_out }), modifier = Modifier.padding(bottom = 14.dp).testTag("account_error"), icon = Icons.Rounded.ErrorOutline) }
        if (noBrowser) Notice(stringResource(R.string.acc_no_browser), modifier = Modifier.padding(bottom = 14.dp), icon = Icons.Rounded.ErrorOutline)
        val m = st.member
        if (m == null) {
            Art(R.drawable.art_podium, Modifier.align(Alignment.CenterHorizontally).width(210.dp))
            Text(stringResource(R.string.acc_intro), Modifier.padding(top = 6.dp, bottom = 14.dp), style = MaterialTheme.typography.bodyLarge)
            Panel(padding = 14.dp) {
                Row2(Icons.Rounded.TravelExplore, stringResource(R.string.acc_p1), stringResource(R.string.acc_p1b))
                Row2(Icons.Rounded.Devices, stringResource(R.string.acc_p2), stringResource(R.string.acc_p2b))
                Row2(Icons.Rounded.Password, stringResource(R.string.acc_p3), stringResource(R.string.acc_p3b, Uri.parse(BuildConfig.SITE_URL).host.orEmpty()))
            }
            Spacer(Modifier.height(18.dp))
            BigButton(stringResource(if (st.busy) R.string.acc_busy else R.string.acc_sign_in_long), { vm.begin(lg) { noBrowser = !browse(ctx, it) } }, Modifier.testTag("sign_in"), Icons.Rounded.OpenInBrowser, busy = st.busy)
            return@Page
        }
        Panel { Row(verticalAlignment = Alignment.CenterVertically) { Initial(m, 52.dp); Column(Modifier.padding(start = 14.dp)) {
            Text(m.name.ifBlank { m.email }, Modifier.testTag("member"), style = MaterialTheme.typography.titleLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (m.name.isNotBlank() && m.email.isNotBlank()) Soft(m.email)
        } } }
        Heading(stringResource(if (m.plus) R.string.acc_plus else R.string.acc_free))
        Panel(padding = 16.dp) {
            Text(leftText(m), style = MaterialTheme.typography.titleMedium); Spacer(Modifier.height(10.dp))
            Box(Modifier.fillMaxWidth().height(10.dp).clip(CircleShape).background(shield.line)) { Box(Modifier.fillMaxWidth(if (m.limit > 0) (m.left.toFloat() / m.limit).coerceIn(0f, 1f) else 0f).fillMaxHeight().background(shield.electric)) }
        }
        Spacer(Modifier.height(14.dp))
        Panel(padding = 14.dp) { Row2(Icons.Rounded.ManageAccounts, stringResource(R.string.acc_manage), stringResource(R.string.acc_manage_b), onClick = { noBrowser = !browse(ctx, BuildConfig.SITE_URL + "account") }) { Icon(Icons.Rounded.OpenInNew, null, tint = shield.soft) } }
        Spacer(Modifier.height(18.dp))
        QuietButton(stringResource(R.string.acc_sign_out), { vm.signOut() }, Modifier.fillMaxWidth().testTag("sign_out"), Icons.AutoMirrored.Rounded.Logout)
        Soft(stringResource(R.string.acc_sign_out_b), Modifier.padding(top = 10.dp))
    }
}
