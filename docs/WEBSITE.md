# The website

A Next.js site in `web/`, hosted on Vercel. Code is versioned here, the database is on Neon.

| Part | Where | What it does |
|---|---|---|
| Checker | visitor's browser | `web/engine` packs the shared engine into `public/engine.js` at build time. Nothing pasted leaves the browser. mmBERT is fetched from the branch `model`, which `.github/workflows/mmbert-parts.yml` writes; run it after changing `shared/mmbert/mmbert.json` |
| Second opinion | `/api/opinion` | Signed-in only. Sends the text through our Neon server to scam.ai. 3 a month on Free, 100 on Plus, 300 on Pro. Not counted when scam.ai does not answer |
| Accounts | Clerk | Pages and routes that need an account check it themselves with `auth()` |
| Payments | Stripe | Checkout and customer portal on Stripe's pages. `/api/stripe/webhook` believes only signed messages and then reads the current state from Stripe |
| Email | Resend | Welcome, plan started, ending, ended, payment failed, account deleted, and the contact form |
| Statistics | PostHog EU | Only after a visitor says yes. Page views and the `data-track` name of a pressed button. Automatic capture and recordings are off |
| Database | Neon, schema `scamshield_web` | `neon/migrations/002_website.sql`. Own narrow login, row-level security per member, no checked text |

## Settings

Listed in `web/.env.example`, set in Vercel under Project, Settings, Environment Variables. Never in the repository or a chat.

`WEB_DATA_KEY` keys the hashes used to count requests. It also encrypted the addresses in `scamshield_web.interest`, left by people who asked to hear when the app was out (removed from the site once the download was added), so do not change it until they have been written to.

## Languages

`components/lang.tsx` holds one choice, English or Malay, for the whole site and remembers it in the browser. Texts sit side by side as `<T en ms />`, and routes answer with `message` and `ms`. The privacy policy and terms are in both, and the English version applies if they differ. Sign-in forms come from Clerk. `components/accounts.tsx` gives it its own Malay texts, changed to say "log masuk" like the rest of the site, and they are fetched only when Malay is chosen.

## Scam guide, practice and working offline

`/scams` describes ten common scams, from `shared/guide.json`, which the app shows too. The build also writes `public/rules/3/`, where the app looks for newer rules. `/practice` is a quiz built from `shared/practice.json`, the same messages as in the app; answers stay in the page. `public/sw.js` keeps the checker, the guide and the practice for use without internet. It always prefers the live version and never touches accounts, payments or anything sent. The site can be added to a phone's Home Screen (`app/manifest.ts`). The number of warning signs and the model version on the home page are read from `shared/` at build time.

## Signing in from the Android app

The account is optional in the app, and it is the same one. From version 3.3.0 people sign in on the app's own screens (`InAppSignIn.kt`):

1. The app sends the email and password, a code, or Google's signed token to Clerk through this site's `/__clerk` address, the way Clerk's own Android library does. Clerk's Native API must stay on for this.
2. Clerk gives the app a session. The app shows it to `/api/connect` with the hash of a fresh secret, gets a one-time code, and swaps it as in step 3 below. Then it ends the session.

Google's account picker works only when the app is registered with Google: in the same Google Cloud project as the web client, an OAuth client of type Android with the package name `com.scamshield.ai` and the SHA-1 of the release certificate. Until then the Google button uses the website, as below.

Accounts that need something these screens do not have use the website:

1. The app makes a random secret and opens `/connect?c=<its SHA-256>` in the person's browser. The page asks them to sign in first if needed.
2. They see which account it is and press Yes. `/api/connect` makes a one-time code, valid for two minutes, and the page opens the app's own link, `com.scamshield.ai://signed-in?code=...`.
3. The app sends the code and its secret to `/api/app/token` and gets a key. Another app that caught the link has no secret, and one wrong try burns the code. This is PKCE, RFC 7636.
4. With the key, `/api/app/me` returns the name, address, plan and what is left, and `/api/app/opinion` asks scam.ai. Both ask Clerk whether the account still exists.

Codes and keys are stored as SHA-256 only (`neon/migrations/003_app_sign_in.sql`). A key ends after 180 days, on signing out, from the account page, or when the account is deleted. Ten phones at most.

## The dashboard

`/account` and the account page in the app show the same thing, because both ask `lib/activity.ts` for it: second opinions left, checks this month, the last 14 days, risk levels, kinds, scam types and recent activity. The website asks again when the page is opened or looked at, and every half minute. The app asks when it opens, and every half minute on its account page. Each says when its numbers are old.

Checks run on the person's own device, so the account only learns about them after a yes to "Save my checks", asked once for the whole account (`members.sync`). Then `/api/activity` and `/api/app/activity` receive a random id, date, kind, score, level and scam type, never the text, and refuse anything else. In the app, `ActivitySync.kt` sends what is new or deleted within a second, and keeps it in the phone's database until the website has it. Nothing from live protection is sent. Checks are kept for a year (`neon/migrations/004_dashboard.sql`). A second opinion that scam.ai did not give is listed without a result and is not counted.

## Free, Plus and Pro

`web/lib/plans.ts` holds the prices and everything each plan includes, and the pages, limits and emails read it from there.

| | Free | Plus | Pro |
|---|---|---|---|
| Price a month | RM0 | RM14.90 | RM29.90 |
| Second opinions a month | 3 | 100 | 300 |
| Second opinions a minute | 6 | 12 | 20 |
| Stops when this much of the day's scam.ai limit is used | 60% | 85% | 100% |
| Check history shown | 7 days | a year | a year |
| Detailed analysis under a result | no | yes | yes |
| Monthly report, PDF and spreadsheet | no | no | yes |

Until payments are on, nobody can buy a plan, so everyone with an account may try the history, the detailed analysis and the reports. The level, the warning signs and what to do are free for everyone, always. The report is worked out from the saved checks when it is opened (`lib/report.ts`), and no copy is kept. If `SCAMAI_DAILY_LIMIT` on the Neon server is not 500, set the same number in Vercel, because the website uses it for the priority.

## Was this right?

The buttons under a result write to `scamshield_web.feedback`: kind, score, level, scam type, answer, model and date. Never the text or who answered. The site can add rows but not read them, so look at them in the Neon console. From version 3.0.0 the Android app sends the same answers to `/api/feedback`, with an `X-ScamShield-App` header.

## The Android download

`/download` links to the file in a second Vercel project, `scamshield-download`, because it is too large for this repository. For a new version, deploy the new file there and change `web/lib/app.ts`: version, size, address and SHA-256, all from the GitHub release. Use `ScamShield-phones.apk`: it is the same app without the parts for emulators, and half the size.

## The artwork

The shield, robot, skyline and other pictures are drawn by the code in `design/`. The Design workflow on GitHub draws them again and keeps them as the `art` file of its run. Copy them from there into `web/public/art` and the app's resources.

## Payments

The card form on `/checkout` is Stripe's own frame, and Stripe hosts the page for changing a plan, so card numbers never reach this site. `STRIPE_INTEGRATION_TODO.md` explains the form. `lib/stripe.ts` reads the plan from Stripe each time something happens and copies it to Neon, instead of trusting what an event says.

The products, prices and customer portal exist in the Stripe sandbox, made in December 2026:

| | Product | Price | Lookup key |
|---|---|---|---|
| Plus | `scamshield_plus` | RM14.90 a month | `scamshield_plus_monthly` |
| Pro | `scamshield_pro` | RM29.90 a month | `scamshield_pro_monthly` |

The portal lets members see receipts, change their card, cancel at the end of the time they paid for, and switch between the four prices. Moving up is charged for the difference at once. Moving down happens at the end of the paid time.

A plan can be paid by the year, with `/checkout?plan=plus&every=year` or in the app: RM149 for Plus and RM299 for Pro. The lookup keys are `scamshield_plus_yearly` and `scamshield_pro_yearly`, and `neon/migrations/010_yearly.sql` adds the column. From monthly to yearly starts at once, and what is left of the month is taken off. From yearly to monthly, or to a smaller plan, waits until the paid time is over. Stripe's portal has the same rules (`schedule_at_period_end`: `decreasing_item_amount` and `shortening_interval`). The webhook also needs the event `invoice.upcoming`, so that people are told before a year renews.

A single month can be bought too, with `/checkout?plan=plus&once=1`. That is an ordinary payment, so GrabPay is offered next to cards, Google Pay and Apple Pay. GrabPay cannot pay for a plan that renews. The prices have the lookup keys `scamshield_plus_once` and `scamshield_pro_once`. The month is a row in `scamshield_web.months` (`neon/migrations/009_months.sql`) and ends by its own date. GrabPay leaves the site and comes back to `/checkout/back`, which asks Stripe whether it was paid. Apply the migration before deploying the site.

What ends a plan early: a full refund of the newest payment, a dispute, or a fraud warning from the bank. The last two also email `CONTACT_EMAIL`. A partial refund, or one for an old month, leaves the plan on. Nothing is ever refunded by the site itself.

### Testing with the sandbox

1. Apply `neon/migrations/006_payments.sql` and `008_app_account.sql`.
2. In the sandbox, add a webhook to `https://<the site>/api/stripe/webhook` for these eleven events: `customer.subscription.created`, `customer.subscription.updated`, `customer.subscription.deleted`, `checkout.session.completed`, `checkout.session.async_payment_succeeded`, `invoice.paid`, `invoice.payment_failed`, `charge.refunded`, `charge.dispute.created`, `radar.early_fraud_warning.created`, `invoice.upcoming`.
3. Create a key that can only do what the site needs. Write: Customers, Checkout Sessions, Subscriptions, Customer portal, Setup Intents. Read: Prices, Invoices, Charges, Payment Methods. The two that end each list are for the app: they let it save a new card and show its last four digits. `/api/health` says `"cards": true` when the key has both.
4. In Vercel set `STRIPE_SECRET_KEY` and `STRIPE_WEBHOOK_SECRET`, both as sensitive, `STRIPE_PUBLISHABLE_KEY` from the same account, and `STRIPE_TESTERS` to the Clerk user IDs that may buy. Redeploy.

With test keys, only the testers can buy, from the plans page or their account page. Everyone else still sees that the plans are not on sale, because a test card costs nothing.

### In the Android app

The app has the same page as native screens (`ui/screens/Manage.kt`), so nothing opens a browser: username, password, phones, plan, card, receipts and deleting the account.

- `GET /api/app/account` is what the page shows, and `POST` changes the username or password, signs out the other phones or deletes the account. A new password needs the current one, five tries an hour, and signs out everything else. Clerk checks and keeps passwords; this site only passes them on.
- `POST /api/app/plan` buys, moves up, moves down, cancels, takes that back, changes the card and lists receipts (`lib/my-plan.ts`). It uses Stripe's subscriptions directly, and follows the same rules as the portal: up is charged for the difference at once, down waits for the end of the paid month.
- The card is typed into Stripe's own form (`PaymentSheet` in `ui/screens/Pay.kt`). A try that is left is cancelled, because an unpaid one could otherwise still be paid later and start a second plan.
- Google Pay in the app only shows in test mode. For real payments Google first has to approve the app in its Google Pay & Wallet Console. After that, change the one line in `Pay.kt`.
- An app in the Google Play Store has to use Google's own billing for digital plans in most countries. This app is downloaded from the website, so that rule does not apply yet.

### Going live

Do the same in the live account: both products and prices with the same lookup keys, the portal, the webhook, Google Pay and Apple Pay with the site's address, and new keys. Put the live keys and live webhook secret in Vercel and redeploy. While `STRIPE_TESTERS` names someone, only they can buy, with real money, so the owner can try it first. Remove `STRIPE_TESTERS` and redeploy to open the plans to everyone. That ends the trial described above. Plans bought in the sandbox end by themselves the next time that member buys, but cancel them first to be tidy.

Change a price in both Stripe and `web/lib/plans.ts`.

## Before real customers

- Clerk's production mode. The app "ScamShield AI website" has a production instance on the vercel.app address, made in Clerk's dashboard (its API refuses that address). It works through `/__clerk` on this site, see `proxy.ts`. Going live takes its `CLERK_SECRET_KEY` and `NEXT_PUBLIC_CLERK_PUBLISHABLE_KEY`, and `NEXT_PUBLIC_CLERK_PROXY_URL` set to the site's address plus `/__clerk`, then a new deployment.
- A domain of your own. Until Resend has one, it delivers only to the owner of the Resend account.
- Google sign-in is on, with the owner's own Google OAuth client in Clerk's production settings.
- Vercel's free Hobby plan is for non-commercial use, so taking real payments needs a paid plan.
- The privacy policy and terms are drafts that no lawyer has read.

## Working on it

```
cd web && npm install && cp .env.example .env.local && npm run dev
npm run check && npm run build && npm test
```

## The super admin page

`/admin` shows totals, finds members, gives Plus or Pro for free, blocks accounts and puts a notice on every page. To everyone else it answers "not found". It never shows what anyone checked.

Who is an admin is a row in `scamshield_web.admins`, written by hand in Neon's console. The website has no right to add one, and every function behind the page checks it again (`neon/migrations/007_admin.sql`):

```
insert into scamshield_web.admins (user_id) values ('user_…');   -- the Clerk user ID, after that person has opened their account once
```

An admin has everything in Pro and no monthly limit. The shared daily limit for scam.ai still holds, because each second opinion costs credit. Blocking someone cancels their plan first, and refunding the days they paid for is done in Stripe. Every change is written to `admin_log`.
