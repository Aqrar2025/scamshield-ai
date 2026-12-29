package com.scamshield.ai.ui.screens

import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import com.scamshield.ai.data.remote.PlanAnswer
import com.scamshield.ai.ui.theme.shield
import com.stripe.android.PaymentConfiguration
import com.stripe.android.paymentsheet.PaymentSheet
import com.stripe.android.paymentsheet.PaymentSheetResult

enum class CardResult { DONE, CLOSED, FAILED }

/**
 * Stripe's own card form, which slides up over this page. The card number goes from that form to Stripe and never reaches our code, our website
 * or our database. Stripe's library does nothing until someone opens the form.
 */
@Composable
fun rememberCardForm(email: String, onEnd: (CardResult) -> Unit): (PlanAnswer) -> Unit {
    val ctx = LocalContext.current.applicationContext; val c = shield; val end by rememberUpdatedState(onEnd)
    val sheet = remember { PaymentSheet.Builder { r -> end(when (r) { is PaymentSheetResult.Completed -> CardResult.DONE; is PaymentSheetResult.Canceled -> CardResult.CLOSED; is PaymentSheetResult.Failed -> CardResult.FAILED }) } }.build()
    return { a ->
        val secret = a.secret; val key = a.key
        if (secret == null || key == null) end(CardResult.FAILED) else {
            PaymentConfiguration.init(ctx, key)
            // The app has its own light and dark setting, so both of Stripe's sets get the colours that are on screen now.
            val colours = PaymentSheet.Colors(primary = c.electric, surface = c.panel, component = c.ink, componentBorder = c.line, componentDivider = c.line, onComponent = c.text, subtitle = c.text, placeholderText = c.soft, onSurface = c.text, appBarIcon = c.soft, error = c.critical)
            val look = PaymentSheet.Appearance.Builder().colorsLight(colours).colorsDark(colours).shapes(PaymentSheet.Shapes(16f, 1f)).build()
            val form = PaymentSheet.Configuration.Builder("ScamShield AI").appearance(look).allowsDelayedPaymentMethods(false).defaultBillingDetails(PaymentSheet.BillingDetails(email = email.ifBlank { null }))
            // Google has to approve an app before it may take real payments with Google Pay (docs/WEBSITE.md), so for now it is only there in test mode.
            if (a.test) form.googlePay(PaymentSheet.GooglePayConfiguration(PaymentSheet.GooglePayConfiguration.Environment.Test, "MY", "MYR"))
            if (a.kind == "setup") sheet.presentWithSetupIntent(secret, form.build()) else sheet.presentWithPaymentIntent(secret, form.build())
        }
    }
}
