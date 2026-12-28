# The website

A Next.js site in `web/`, hosted on Vercel. Code is versioned here, the database is on Neon.

| Part | Where | What it does |
|---|---|---|
| Checker | visitor's browser | `web/engine` packs the shared engine into `public/engine.js` at build time. Nothing pasted leaves the browser |
| Second opinion | `/api/opinion` | Signed-in only. Sends the text through our Neon server to scam.ai. 3 a month free, 100 on Plus. Not counted when scam.ai does not answer |
| Accounts | Clerk | Pages and routes that need an account check it themselves with `auth()` |
| Payments | Stripe | Checkout and customer portal on Stripe's pages. `/api/stripe/webhook` believes only signed messages and then reads the current state from Stripe |
| Email | Resend | Welcome, plan started, ending, ended, payment failed, account deleted, and the contact form |
| Statistics | PostHog EU | Only after a visitor says yes. Page views and the `data-track` name of a pressed button. Automatic capture and recordings are off |
| Database | Neon, schema `scamshield_web` | `neon/migrations/002_website.sql`. Own narrow login, row-level security per member, no checked text |

## Settings

Listed in `web/.env.example`, set in Vercel under Project, Settings, Environment Variables. Never in the repository or a chat.

`WEB_DATA_KEY` keys the hashes used to count requests. It also encrypted the addresses in `scamshield_web.interest`, left by people who asked to hear when the app was out (removed from the site once the download was added), so do not change it until they have been written to.

## Languages

`components/lang.tsx` holds one choice, English or Malay, for the whole site and remembers it in the browser. Texts sit side by side as `<T en ms />`, and routes answer with `message` and `ms`. The privacy policy and terms are in both, and the English version applies if they differ. Sign-in forms come from Clerk, in English.

## Was this right?

The buttons under a result write to `scamshield_web.feedback`: kind, score, level, scam type, answer, model and date. Never the text or who answered. The site can add rows but not read them, so look at them in the Neon console. From version 3.0.0 the Android app sends the same answers to `/api/feedback`, with an `X-ScamShield-App` header.

## The Android download

`/download` links to the file in a second Vercel project, `scamshield-download`, because it is too large for this repository. For a new version, deploy the new file there and change `web/lib/app.ts`: version, size, address and SHA-256, all from the GitHub release.

## The artwork

The shield, robot, skyline and other pictures are drawn by the code in `design/`. The Design workflow on GitHub draws them again and keeps them as the `art` file of its run. Copy them from there into `web/public/art` and the app's resources.

## Turning payments on

1. In Stripe, create the product **ScamShield Plus** with a monthly price of RM14.90 and the lookup key `scamshield_plus_monthly`.
2. Add a webhook to `https://<the site>/api/stripe/webhook` for `customer.subscription.created`, `.updated`, `.deleted` and `invoice.payment_failed`.
3. Turn on the customer portal, with cancelling at the end of the period.
4. Set `STRIPE_SECRET_KEY` and `STRIPE_WEBHOOK_SECRET` in Vercel, then redeploy. The plans page says so while the keys are test keys.

Change the price in both Stripe and `web/lib/plans.ts`.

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
