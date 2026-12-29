# Stripe integration: what is left to do

The card form is on this site's own `/checkout` page, in a frame that belongs to Stripe. It replaces the page on checkout.stripe.com.

## Values to Replace

No placeholders are left in the code. `mode`, `line_items` and `return_url` already had real values and were kept.

| Field | Current Value | What to Set |
|-------|--------------|-------------|
| `STRIPE_PUBLISHABLE_KEY` in Vercel | see `form` in `/api/health` | The key that starts with `pk_test_`, from the same Stripe account as `STRIPE_SECRET_KEY`. It is not a secret. `/api/health` says `"form": true` when it is there and both keys match. |

## Configured Parameters

These were chosen in Checkout Studio and are set as they were given.

**Files containing these parameters:**
- [web/app/api/checkout/route.ts](web/app/api/checkout/route.ts)
- [web/components/pay-form.tsx](web/components/pay-form.tsx) (appearance and layout)

| Parameter | Value |
|-----------|-------|
| ui_mode | form |
| billing_address_collection | auto |
| phone_number_collection | off |
| automatic_tax | off |
| payment_method_collection | always |
| submit_type | auto |
| name_collection | individual, optional |
| saved_payment_method_options | payment_method_save: enabled |
| integration_identifier | custom_embedded_web_0001 |
| layout | expanded |

**Removed**, because Stripe refuses them with this kind of form: `success_url` (`/account?paid=1`, now `return_url`), `cancel_url` (`/plans`, now a link on the page) and `origin_context` (`web`).

**One difference from the prompt:** the page loads `js.stripe.com/endive/stripe.js`, not `dahlia`. Stripe pairs each script with an API version, and the server uses `2026-12-16.endive`.

## Setup

1. In Vercel, set `STRIPE_SECRET_KEY`, `STRIPE_WEBHOOK_SECRET`, `STRIPE_PUBLISHABLE_KEY` and, while testing, `STRIPE_TESTERS`. Redeploy.
2. In Stripe, register the site's address under Settings > Payment method domains, or Apple Pay and Google Pay stay hidden. Done for the sandbox.
3. Nothing to install. Stripe's script must always come from js.stripe.com.

## New files

- `web/app/checkout/page.tsx`: checks who is signed in and which plan was chosen.
- `web/components/pay-form.tsx`: loads Stripe's form and says what is wrong when it cannot.
- `web/next.config.ts` lets Stripe's scripts and frames in on `/checkout` only.

## How it works

1. **Get Plus** or **Get Pro** opens `/checkout?plan=…`.
2. The page asks `/api/checkout`, which makes sure this person has no plan yet, closes older payment pages and returns a client secret.
3. Stripe's form takes the card and confirms the payment. The card number goes only to Stripe.
4. The person returns to `/account?paid=1`. The plan starts when Stripe's signed message reaches `/api/stripe/webhook`, never because of the return page.

## Testing

| Card | What happens |
|------|--------------|
| 4242 4242 4242 4242 | Works |
| 4000 0025 0000 3155 | The bank asks for confirmation |
| 4000 0000 0000 9995 | Declined |

Any future date and any three digits. Never use a real card in the sandbox.

## The Android app

It has its own card form, made with Stripe's Android library. See "In the Android app" in [docs/WEBSITE.md](docs/WEBSITE.md). The key needs two more permissions for it: write Setup Intents and read Payment Methods.

## Before going live

- Do the setup again in the live Stripe account: both prices with the same lookup keys, the customer portal, the webhook, the payment methods, the address in step 2, and live keys.
- See "Payments" in [docs/WEBSITE.md](docs/WEBSITE.md).

Resources: https://support.stripe.com and https://docs.stripe.com/mcp
