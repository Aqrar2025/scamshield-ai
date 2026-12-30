package com.scamshield.ai.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.autofill.ContentType
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.scamshield.ai.R
import com.scamshield.ai.data.AccountRepository
import com.scamshield.ai.data.InAppSignIn
import com.scamshield.ai.data.Reply
import com.scamshield.ai.data.remote.*
import com.scamshield.ai.ui.components.*
import com.scamshield.ai.ui.theme.shield
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import javax.inject.Inject

/** One line about what just happened: our own text, or the website's in both languages. */
data class Said(val good: Boolean, val res: Int = 0, val text: Message = Message())
/** What moving up costs today, asked from Stripe before the person says yes. Null [sen] when Stripe did not say. */
data class UpPrice(val plan: String, val yearly: Boolean, val sen: Int?)
data class ManageState(val busy: Boolean = false, val me: MyAccount? = null, /** The page itself could not be loaded. */ val offline: Boolean = false, val said: Said? = null, val form: PlanAnswer? = null, val up: UpPrice? = null, val receipts: List<Receipt>? = null, /** Changes when a password was saved, so the fields are emptied. */ val saved: Int = 0)

@HiltViewModel
class ManageViewModel @Inject constructor(private val account: AccountRepository) : ViewModel() {
    val member = account.state.map { it.member }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null as Member?)
    /** True once this phone is signed out, for example because the account was deleted. */
    val gone = account.state.map { it.member == null }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), false)
    private val _s = MutableStateFlow(ManageState()); val state = _s.asStateFlow()
    init { load() }

    fun load() = work { read() }
    private suspend fun read() { when (val r = account.mine()) { is Reply.Ok -> _s.update { it.copy(me = r.value, offline = false) }; Reply.SignedOut -> Unit; else -> _s.update { it.copy(offline = true) } } }
    private fun work(f: suspend () -> Unit) { if (_s.value.busy) return; _s.update { it.copy(busy = true, said = null) }; viewModelScope.launch { try { f() } finally { _s.update { it.copy(busy = false) } } } }
    private fun say(good: Boolean, res: Int = 0, text: Message = Message()) = _s.update { it.copy(said = Said(good, res, text)) }
    /** Says why it did not work. A change to a plan may have gone through although the answer was lost, so the page is read again. */
    private suspend fun trouble(r: Reply<*>) { when (r) { is Reply.No -> say(false, R.string.m_failed, r.why); Reply.Offline -> say(false, R.string.m_offline); else -> Unit }; if (r is Reply.No) read() }

    fun change(b: AccountChange) = work { when (val r = account.manage(b)) {
        is Reply.Ok -> if (b.what != "delete") { say(true, R.string.m_done, r.value); _s.update { it.copy(saved = it.saved + 1) }; read(); account.refresh() } else Unit
        else -> trouble(r)
    } }
    fun askUp(plan: String, yearly: Boolean) = work { val r = account.plan(PlanRequest("price", plan, every = every(yearly))); if (r is Reply.Offline) say(false, R.string.m_offline) else _s.update { it.copy(up = UpPrice(plan, yearly, (r as? Reply.Ok)?.value?.sen)) } }
    fun closeUp() = _s.update { it.copy(up = null) }
    /** buy, change, cancel, keep or card. Some of them open Stripe's form first. */
    fun plan(b: PlanRequest) = work { when (val r = account.plan(b)) {
        is Reply.Ok -> if (r.value.secret != null) _s.update { it.copy(form = r.value) } else { read(); account.refresh(); say(true, if (b.what == "change") R.string.m_plan_changed else R.string.m_done) }
        else -> trouble(r)
    } }
    fun opened() = _s.update { it.copy(form = null) }
    /** Stripe's form closed. [card] names the request to save a card, or is null when it was a payment. Waits its turn, because the page may still be loading if Android had closed the app. */
    fun closed(how: CardResult, card: String?) { viewModelScope.launch { _s.first { !it.busy }; work { finish(how, card) } } }
    private suspend fun finish(how: CardResult, card: String?) {
        if (how != CardResult.DONE) { if (card == null) account.plan(PlanRequest("stop")); say(false, if (how == CardResult.FAILED) R.string.m_pay_failed else if (card == null) R.string.m_pay_closed else R.string.m_card_closed); read(); return }
        if (card != null) { val r = account.plan(PlanRequest("card_done", id = card)); if (r is Reply.Ok) { read(); say(true, R.string.m_card_saved) } else trouble(r); return }
        // Stripe says yes to the form a moment before the plan itself starts. The website also hears it from Stripe, so nothing depends on this phone.
        val had = _s.value.me?.plan?.paid ?: "free"
        repeat(5) { n -> if (n > 0) delay(1500); val now = (account.plan(PlanRequest("done")) as? Reply.Ok)?.value?.plan; if (now != null && now != "free" && now != had) { read(); account.refresh(); say(true, R.string.m_paid); return } }
        read(); account.refresh(); say(true, R.string.m_paid_wait)
    }
    fun receipts() = work { when (val r = account.plan(PlanRequest("receipts"))) { is Reply.Ok -> _s.update { it.copy(receipts = r.value.receipts) }; else -> trouble(r) } }
}

private fun every(yearly: Boolean) = if (yearly) "year" else "month"
private fun rm(sen: Int) = "RM" + String.format(java.util.Locale.ROOT, "%.2f", sen / 100.0)
@Composable private fun nameOf(plan: String) = if (plan == "pro") "Pro" else if (plan == "plus") "Plus" else stringResource(R.string.acc_free)
@Composable private fun day(at: String) = date(remember(at) { malaysianDay(at) }, "d MMMM yyyy")

/** Everything the website's account page can change, on the app's own screen. */
@Composable
fun ManageScreen(onBack: () -> Unit, vm: ManageViewModel = hiltViewModel()) {
    val s by vm.state.collectAsStateWithLifecycle(); val m by vm.member.collectAsStateWithLifecycle(); val gone by vm.gone.collectAsStateWithLifecycle(); val focus = LocalFocusManager.current
    LaunchedEffect(gone) { if (gone) onBack() }
    // Kept while Stripe's form is open, also if Android closes the app behind it. It names the request, not the card.
    var card by rememberSaveable { mutableStateOf<String?>(null) }
    val open = rememberCardForm(s.me?.email.orEmpty()) { vm.closed(it, card) }
    LaunchedEffect(s.form) { s.form?.let { f -> card = if (f.kind == "setup") f.secret?.substringBefore("_secret_") else null; vm.opened(); open(f) } }
    val act = { b: AccountChange -> focus.clearFocus(); vm.change(b); Unit }
    Page(stringResource(R.string.acc_manage), onBack, actions = { IconButton({ vm.load() }, Modifier.testTag("manage_refresh"), enabled = !s.busy) { Icon(Icons.Rounded.Refresh, stringResource(R.string.d_refresh), tint = shield.cyan) } }, bottom = { WhatHappened(s) }) {
        val me = s.me; val who = m
        if (me == null || who == null) {
            if (s.offline) { Notice(stringResource(R.string.m_unread), modifier = Modifier.testTag("manage_offline"), icon = Icons.Rounded.CloudOff); Spacer(Modifier.height(14.dp)); QuietButton(stringResource(R.string.m_again), { vm.load() }, Modifier.fillMaxWidth(), Icons.Rounded.Refresh, enabled = !s.busy) }
            else { Skeleton(Modifier.fillMaxWidth().height(150.dp)); Spacer(Modifier.height(14.dp)); Skeleton(Modifier.fillMaxWidth().height(110.dp)) }
            return@Page
        }
        if (s.offline) Notice(stringResource(R.string.m_old), modifier = Modifier.padding(bottom = 14.dp), icon = Icons.Rounded.CloudOff)
        PlanPart(who, me.plan, s, vm)
        SignInPart(me, s, act)
        Phones(me.phones, s.busy, act)
        Leave(me, s.busy, act)
    }
}

/** What is happening and what came of it. It stays at the bottom of the screen, because the button that was pressed can be anywhere on a long page. */
@Composable
private fun WhatHappened(s: ManageState) {
    if (!s.busy && s.said == null) return
    Column(Modifier.fillMaxWidth().background(shield.panel).navigationBarsPadding().semantics { liveRegion = LiveRegionMode.Polite }) {
        if (s.busy) LinearProgressIndicator(Modifier.fillMaxWidth().testTag("manage_busy"), color = shield.cyan, trackColor = shield.line)
        s.said?.let { x -> val t = (if (lang == "ms") x.text.ms else x.text.message).ifBlank { stringResource(x.res) }; val m = Modifier.padding(horizontal = 20.dp)
            if (x.good) Done(t, m.testTag("manage_done")) else { Spacer(Modifier.height(14.dp)); Notice(t, modifier = m.testTag("manage_error"), icon = Icons.Rounded.ErrorOutline) }; Spacer(Modifier.height(14.dp)) }
    }
}

@Composable
private fun PlanPart(m: Member, p: MyPlan, s: ManageState, vm: ManageViewModel) {
    var buying by remember { mutableStateOf<String?>(null) }; var down by remember { mutableStateOf(false) }; var ending by remember { mutableStateOf(false) }
    val free = !s.busy; val paid = p.paid != "free"; val name = nameOf(p.paid); val until = p.until?.let { day(it) } ?: stringResource(R.string.m_month_end); val price: @Composable (String, Boolean) -> String = { x, year -> if (year) stringResource(R.string.m_a_year, p.pricesYear[x].orEmpty()) else stringResource(R.string.m_a_month, p.prices[x].orEmpty()) }
    var year by rememberSaveable { mutableStateOf(false) }; var back by remember { mutableStateOf(false) }; val years = p.pricesYear.isNotEmpty()
    Heading(stringResource(R.string.m_plan))
    Panel(padding = 16.dp, modifier = Modifier.testTag("manage_plan")) {
        Text(planName(m), style = MaterialTheme.typography.titleLarge)
        if (m.admin) Soft(stringResource(R.string.m_admin), Modifier.padding(top = 4.dp))
        else m.gift?.takeIf { it.plan == m.plan && m.paid != m.plan }?.let { g -> Soft(g.until?.let { stringResource(R.string.acc_gift_until, day(it)) } ?: stringResource(R.string.acc_gift), Modifier.padding(top = 4.dp)) }
        val next = p.next
        if (paid) Text(when {
            p.late -> stringResource(R.string.m_late, name)
            p.ending -> stringResource(R.string.m_ending, name, until)
            next != null -> stringResource(R.string.m_next, name, until, nameOf(next), price(next, p.nextYearly))
            else -> stringResource(R.string.m_renews, name, price(p.paid, p.yearly), until)
        }, Modifier.padding(top = 8.dp).testTag("plan_state"), style = MaterialTheme.typography.bodyMedium)
        else if (!m.admin && !m.plus) Soft(stringResource(R.string.m_free, p.opinions["free"] ?: 3), Modifier.padding(top = 4.dp))
        if (!p.open) Soft(stringResource(R.string.m_not_on_sale, price("plus", false), price("pro", false)), Modifier.padding(top = 8.dp).testTag("not_on_sale"))
        if (p.open && p.test) Notice(stringResource(R.string.m_test), modifier = Modifier.padding(top = 12.dp), icon = Icons.Rounded.Science)
        if (paid && !p.live) Notice(stringResource(R.string.m_no_stripe), modifier = Modifier.padding(top = 12.dp), icon = Icons.Rounded.CloudOff)
    }
    if (p.open && !paid && !m.blocked && years) { Spacer(Modifier.height(12.dp)); Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { Box(Modifier.testTag("pay_month")) { Chip(stringResource(R.string.m_monthly), !year) { year = false } }; Box(Modifier.testTag("pay_year")) { Chip(stringResource(R.string.m_yearly), year) { year = true } } } }
    if (p.open && !paid && !m.blocked) listOf("plus" to R.string.m_plus_b, "pro" to R.string.m_pro_b).forEach { (id, text) ->
        Spacer(Modifier.height(12.dp)); Panel(padding = 16.dp) {
            Text(stringResource(R.string.m_offer, nameOf(id), price(id, year)), style = MaterialTheme.typography.titleMedium); Soft(stringResource(text, p.opinions[id] ?: 0), Modifier.padding(top = 4.dp, bottom = 12.dp))
            BigButton(stringResource(R.string.m_get, nameOf(id)), { buying = id }, Modifier.testTag("buy_$id"), enabled = free)
        }
    }
    if (p.open && paid && p.live) {
        Spacer(Modifier.height(12.dp)); Panel(padding = 14.dp) {
            val c = p.card
            Row2(Icons.Rounded.CreditCard, if (c == null) stringResource(R.string.m_card) else if (c.last4.isEmpty()) c.brand.replaceFirstChar { it.uppercase() } else stringResource(R.string.m_card_is, c.brand.replaceFirstChar { it.uppercase() }, c.last4), if (c == null || c.until.isEmpty()) stringResource(R.string.m_card_b) else stringResource(R.string.m_card_until, c.until)) {
                TextButton({ vm.plan(PlanRequest("card")) }, Modifier.testTag("card_change"), enabled = free) { Text(stringResource(R.string.m_change), color = shield.cyan, style = MaterialTheme.typography.labelLarge) } }
        }
        Spacer(Modifier.height(12.dp))
        if (p.ending || p.next != null) BigButton(stringResource(R.string.m_keep, name), { vm.plan(PlanRequest("keep")) }, Modifier.testTag("keep"), enabled = free)
        else if (!p.late && !m.blocked) QuietButton(stringResource(if (p.paid == "plus") R.string.m_up else R.string.m_down), { if (p.paid == "plus") vm.askUp("pro", p.yearly) else down = true }, Modifier.fillMaxWidth().testTag("switch"), Icons.Rounded.SwapVert, enabled = free)
        if (years && !p.ending && p.next == null && !p.late && !m.blocked) { Spacer(Modifier.height(10.dp)); QuietButton(stringResource(if (p.yearly) R.string.m_to_month else R.string.m_to_year), { if (p.yearly) back = true else vm.askUp(p.paid, true) }, Modifier.fillMaxWidth().testTag("switch_year"), Icons.Rounded.CalendarMonth, enabled = free) }
        if (!p.ending) { Spacer(Modifier.height(10.dp)); QuietButton(stringResource(R.string.m_cancel), { ending = true }, Modifier.fillMaxWidth().testTag("cancel_plan"), Icons.Rounded.EventBusy, enabled = free) }
    }
    if (p.receipts) {
        Spacer(Modifier.height(12.dp)); Panel(padding = 14.dp) {
            val r = s.receipts
            if (r == null) Row2(Icons.Rounded.ReceiptLong, stringResource(R.string.m_receipts), stringResource(R.string.m_receipts_b), onClick = if (free) ({ vm.receipts(); Unit }) else null) { Icon(Icons.Rounded.ExpandMore, null, tint = shield.soft) }
            else { Text(stringResource(R.string.m_receipts), Modifier.testTag("receipts"), style = MaterialTheme.typography.titleSmall); if (r.isEmpty()) Soft(stringResource(R.string.m_receipts_none), Modifier.padding(top = 6.dp))
                r.forEach { x -> Row(Modifier.fillMaxWidth().padding(top = 10.dp)) { Column(Modifier.weight(1f)) { Text(x.at?.let { day(it) }.orEmpty(), style = MaterialTheme.typography.bodyMedium); Text(x.number, color = shield.soft, style = MaterialTheme.typography.bodySmall) }; Text(rm(x.sen), style = MaterialTheme.typography.titleSmall) } }
                Soft(stringResource(R.string.m_receipts_c), Modifier.padding(top = 10.dp)) }
        }
    }
    buying?.let { x -> Confirm(stringResource(R.string.m_get, nameOf(x)), stringResource(if (year) R.string.m_buy_c_year else R.string.m_buy_c, nameOf(x), price(x, year)), stringResource(R.string.m_go_pay), { vm.plan(PlanRequest("buy", x, every = every(year))) }, { buying = null }, danger = false) }
    s.up?.let { u -> val longer = u.plan == p.paid   // the same plan, paid by the year from now on
        Confirm(stringResource(if (longer) R.string.m_to_year else R.string.m_up), if (u.sen != null) stringResource(if (longer) R.string.m_year_c else R.string.m_up_c, rm(u.sen), price(u.plan, u.yearly), nameOf(u.plan)) else stringResource(if (longer) R.string.m_year_c2 else R.string.m_up_c2, price(u.plan, u.yearly), nameOf(u.plan)), stringResource(if (longer) R.string.m_year_yes else R.string.m_up_yes), { vm.plan(PlanRequest("change", u.plan, every = every(u.yearly))) }, { vm.closeUp() }, danger = false) }
    if (down) Confirm(stringResource(R.string.m_down), stringResource(R.string.m_down_c, until, price("plus", p.yearly)), stringResource(R.string.m_down), { vm.plan(PlanRequest("change", "plus", every = every(p.yearly))) }, { down = false }, danger = false)
    if (back) Confirm(stringResource(R.string.m_to_month), stringResource(R.string.m_month_c, name, until, price(p.paid, false)), stringResource(R.string.m_to_month), { vm.plan(PlanRequest("change", p.paid, every = every(false))) }, { back = false }, danger = false)
    if (ending) Confirm(stringResource(R.string.m_cancel_t, name), stringResource(R.string.m_cancel_c, name, until), stringResource(R.string.m_cancel), { vm.plan(PlanRequest("cancel")) }, { ending = false })
}

/** Passwords live in memory only, as on the sign-in screen. */
@Composable
private fun SignInPart(me: MyAccount, s: ManageState, act: (AccountChange) -> Unit) {
    var name by rememberSaveable(me.username) { mutableStateOf(me.username) }; var now by remember(s.saved) { mutableStateOf("") }; var next by remember(s.saved) { mutableStateOf("") }; var changing by remember(s.saved) { mutableStateOf(false) }
    Heading(stringResource(R.string.m_sign_in))
    Panel(padding = 16.dp) {
        Name(name) { name = it }
        if (name != me.username) { val ok = InAppSignIn.NAME.matches(name); if (!ok) Soft(stringResource(R.string.si_e_name), Modifier.padding(top = 6.dp)); Spacer(Modifier.height(10.dp)); BigButton(stringResource(R.string.m_save_name), { act(AccountChange("username", username = name)) }, Modifier.testTag("name_save"), enabled = ok && !s.busy) }
        Spacer(Modifier.height(6.dp)); Row2(Icons.Rounded.AlternateEmail, me.email, stringResource(if (me.google) R.string.m_email_google else R.string.m_email_b))
        if (!me.password) Row2(Icons.Rounded.Key, stringResource(R.string.m_no_password), stringResource(R.string.m_no_password_b))
        else if (!changing) Row2(Icons.Rounded.Key, stringResource(R.string.si_password), stringResource(R.string.m_password_b)) { TextButton({ changing = true }, Modifier.testTag("password_change")) { Text(stringResource(R.string.m_change), color = shield.cyan, style = MaterialTheme.typography.labelLarge) } }
        else {
            Spacer(Modifier.height(10.dp)); Password(now, { now = it }, stringResource(R.string.m_password_now), ContentType.Password, "password_now"); Spacer(Modifier.height(10.dp)); Password(next, { next = it }, stringResource(R.string.si_new_password), ContentType.NewPassword, "password_next")
            Soft(stringResource(R.string.si_password_hint, InAppSignIn.SHORTEST), Modifier.padding(top = 6.dp)); Soft(stringResource(R.string.m_password_c), Modifier.padding(top = 6.dp, bottom = 12.dp))
            BigButton(stringResource(R.string.m_save_password), { act(AccountChange("password", now = now, next = next)) }, Modifier.testTag("password_save"), enabled = !s.busy && now.isNotEmpty() && next.length >= InAppSignIn.SHORTEST)
            Spacer(Modifier.height(8.dp)); QuietButton(stringResource(R.string.cancel), { now = ""; next = ""; changing = false }, Modifier.fillMaxWidth())
        }
    }
}

@Composable
private fun Phones(list: List<SignedInPhone>, busy: Boolean, act: (AccountChange) -> Unit) {
    Heading(stringResource(R.string.m_phones))
    Panel(padding = 14.dp, modifier = Modifier.testTag("phones")) {
        list.sortedByDescending { it.current }.forEach { Row2(Icons.Rounded.PhoneAndroid, stringResource(if (it.current) R.string.m_this_phone else R.string.m_other_phone), stringResource(R.string.m_phone_since, day(it.since))) }
        val others = list.count { !it.current }
        if (others > 0) { Spacer(Modifier.height(8.dp)); QuietButton(pluralStringResource(R.plurals.m_end_others, others, others), { act(AccountChange("phones")) }, Modifier.fillMaxWidth().testTag("end_others"), Icons.Rounded.PhonelinkErase, enabled = !busy) }
    }
}

@Composable
private fun Leave(me: MyAccount, busy: Boolean, act: (AccountChange) -> Unit) {
    var sure by remember { mutableStateOf(false) }; var typed by remember { mutableStateOf("") }; val word = stringResource(R.string.m_delete_word)
    Heading(stringResource(R.string.m_delete))
    Panel(padding = 16.dp) {
        Text(stringResource(if (me.plan.paid != "free") R.string.m_delete_paid else R.string.m_delete_b), style = MaterialTheme.typography.bodyMedium); Spacer(Modifier.height(12.dp))
        if (!sure) QuietButton(stringResource(R.string.m_delete), { sure = true }, Modifier.fillMaxWidth().testTag("delete_account"), Icons.Rounded.DeleteForever, enabled = !busy)
        else {
            Field(typed, { typed = it.take(20) }, stringResource(R.string.m_delete_type, word), Modifier.testTag("delete_word"), keyboard = KeyboardOptions(autoCorrectEnabled = false, capitalization = KeyboardCapitalization.Characters)); Spacer(Modifier.height(12.dp))
            BigButton(stringResource(R.string.m_delete_yes), { act(AccountChange("delete", confirm = "delete")) }, Modifier.testTag("delete_yes"), enabled = !busy && typed.trim().equals(word, ignoreCase = true), color = shield.danger, onColor = androidx.compose.ui.graphics.Color.White)
            Spacer(Modifier.height(8.dp)); QuietButton(stringResource(R.string.m_delete_no), { sure = false; typed = "" }, Modifier.fillMaxWidth())
        }
    }
}
