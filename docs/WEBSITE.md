# The website

A Next.js site in `web/`, hosted on Vercel. Code is versioned here, the database is on Neon.

| Part | Where | What it does |
|---|---|---|
| Checker | visitor's browser | `web/engine` packs the shared engine into `public/engine.js` at build time. Nothing pasted leaves the browser |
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

`/scams` describes ten common scams. `/practice` is a quiz built from `shared/practice.json`, the same messages as in the app; answers stay in the page. `public/sw.js` keeps the checker, the guide and the practice for use without internet. It always prefers the live version and never touches accounts, payments or anything sent. The site can be added to a phone's Home Screen (`app/manifest.ts`). The number of warning signs and the model version on the home page are read from `shared/` at build time.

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

## Turning payments on

1. In Stripe, create two products with a monthly price each: **ScamShield Plus**, RM14.90, lookup key `scamshield_plus_monthly`, and **ScamShield Pro**, RM29.90, lookup key `scamshield_pro_monthly`.
2. Add a webhook to `https://<the site>/api/stripe/webhook` for `customer.subscription.created`, `.updated`, `.deleted` and `invoice.payment_failed`.
3. Turn on the customer portal, with cancelling at the end of the period and switching between those two prices. Members change plans there, so that nobody ends up with two subscriptions.
4. Set `STRIPE_SECRET_KEY` and `STRIPE_WEBHOOK_SECRET` in Vercel, then redeploy. The plans page says so while the keys are test keys.

Change the price in both Stripe and `web/lib/plans.ts`. Turning payments on also ends the trial described below.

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
