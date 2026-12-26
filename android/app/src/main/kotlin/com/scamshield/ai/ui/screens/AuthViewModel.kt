package com.scamshield.ai.ui.screens

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.scamshield.ai.R
import com.scamshield.ai.data.*
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import javax.inject.Inject

enum class AuthStep { LOGIN, REGISTER, VERIFY, FORGOT, RESET }
data class AuthState(val step: AuthStep = AuthStep.LOGIN, val email: String = "", val password: String = "", val name: String = "", val code: String = "", val busy: Boolean = false, val error: Int? = null, val info: Int? = null, val server: Boolean = false, val done: Boolean = false)
fun authError(k: AuthResult.Kind) = when (k) { AuthResult.Kind.NO_SERVER -> R.string.ae_server; AuthResult.Kind.OFFLINE -> R.string.err_unreachable; AuthResult.Kind.BAD_LOGIN -> R.string.ae_login; AuthResult.Kind.INVALID -> R.string.ae_invalid; AuthResult.Kind.BAD_CODE -> R.string.ae_code; AuthResult.Kind.TOO_MANY -> R.string.ae_many; AuthResult.Kind.SERVER -> R.string.ae_fail }

@HiltViewModel
class AuthViewModel @Inject constructor(private val repo: AccountRepository, store: SettingsStore) : ViewModel() {
    private val m = MutableStateFlow(AuthState())
    val state = combine(m, store.settings) { a, s -> a.copy(server = s.cloudUrl.isNotBlank()) }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), AuthState())
    init { viewModelScope.launch { store.session.first()?.takeIf { !it.verified }?.let { s -> m.update { it.copy(step = AuthStep.VERIFY, email = s.email) } } } }
    fun edit(f: (AuthState) -> AuthState) = m.update { f(it).copy(error = null) }
    fun secret(v: String) = edit { it.copy(password = v.take(128)) }
    fun go(s: AuthStep) = m.update { it.copy(step = s, error = null, info = null, code = "") }
    fun submit() {
        val s = m.value; if (s.busy) return
        val bad = when { !Regex("^[^@\\s]+@[^@\\s]+\\.[^@\\s]{2,}$").matches(s.email.trim()) -> R.string.ae_email; s.step in setOf(AuthStep.REGISTER, AuthStep.RESET) && s.password.length < 10 -> R.string.ae_short; s.step == AuthStep.LOGIN && s.password.isEmpty() -> R.string.ae_pw; s.step in setOf(AuthStep.VERIFY, AuthStep.RESET) && s.code.trim().length != 6 -> R.string.ae_six; else -> null }
        if (bad != null) { m.update { it.copy(error = bad) }; return }
        viewModelScope.launch {
            m.update { it.copy(busy = true, error = null, info = null) }
            val r = when (s.step) { AuthStep.LOGIN -> repo.login(s.email, s.password); AuthStep.REGISTER -> repo.register(s.email, s.password, s.name); AuthStep.VERIFY -> repo.verify(s.email, s.code); AuthStep.FORGOT -> repo.forgot(s.email); AuthStep.RESET -> repo.reset(s.email, s.code, s.password) }
            m.update { x -> if (r is AuthResult.Error) x.copy(busy = false, error = authError(r.kind)) else when (s.step) {
                AuthStep.LOGIN -> x.copy(busy = false, done = true); AuthStep.REGISTER -> x.copy(busy = false, step = AuthStep.VERIFY, info = R.string.code_sent); AuthStep.FORGOT -> x.copy(busy = false, step = AuthStep.RESET, password = "", info = R.string.code_maybe)
                AuthStep.VERIFY -> if (x.password.isEmpty()) x.copy(busy = false, done = true) else x.copy(busy = false, step = AuthStep.LOGIN, info = R.string.verified_ok, code = ""); AuthStep.RESET -> x.copy(busy = false, step = AuthStep.LOGIN, password = "", code = "", info = R.string.reset_ok) } }
        }
    }
    fun resend() = viewModelScope.launch { val r = repo.resend(m.value.email); m.update { if (r is AuthResult.Error) it.copy(error = authError(r.kind)) else it.copy(info = R.string.code_sent) } }
}
