package com.scamshield.ai

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import com.scamshield.ai.data.AccountRepository
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * Receives com.scamshield.ai://signed-in?code=... after someone said yes on the website. It shows nothing itself: it passes the code on and
 * brings the app back on top of the browser. Any app can open this link, so AccountRepository.finish decides whether it means anything.
 */
@AndroidEntryPoint
class SignedInActivity : ComponentActivity() {
    @Inject lateinit var account: AccountRepository
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val code = intent?.data?.takeIf { it.isHierarchical }?.getQueryParameter("code")
        // Not tied to this screen, which closes right away.
        if (savedInstanceState == null) CoroutineScope(SupervisorJob() + Dispatchers.Default).launch { account.finish(code) }
        startActivity(Intent(this, MainActivity::class.java).setAction(MainActivity.ACTION_OPEN).putExtra(MainActivity.EXTRA_ROUTE, "account").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP))
        finish()
    }
}
