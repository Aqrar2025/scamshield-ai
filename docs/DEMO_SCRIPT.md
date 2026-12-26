# Demo script, about five minutes

**Before you start.** Install the release APK. Open Threats and download the Bank Negara list while you have Wi-Fi. Then turn on airplane mode: everything below works offline, and showing that is part of the story. Demo messages use invented senders and web addresses.

**No account is needed.** Guest mode covers the whole demo. If you want to show accounts and the dashboard, run a server, sign up with your own email, and load labelled sample rows with `python -m app.cli demo`.

| Time | Do | Say |
|---|---|---|
| 0:00 | Show airplane mode, open the app | "Everything you will see runs on this phone, with no internet." |
| 0:20 | Scan now, paste message 1, tap Check it | "It says Critical. More useful, it shows why." |
| 0:50 | Point at the coloured bar | "The score comes apart: this much from the wording, this much from warning signs, this much from the link." |
| 1:20 | Scroll to the marked phrases and What to do | "It marks the exact words, then gives steps for this kind of scam." |
| 1:50 | Scan message 2 | "A real bank TAC message. It mentions a bank, money and a code, and it stays low, because it tells you *not* to share the code." |
| 2:20 | Link scanner, address 3 | "It reads maybank2u.com.my, but the site you would reach is secure-login.top." |
| 2:50 | Phone checker, 012-345 6789 | "No record. We say unknown. We do not call every stranger a scammer." |
| 3:15 | QR scanner, scan a QR you prepared | "You see what is inside before anything opens." |
| 3:45 | Home, Already sent money? | "If it is too late, 997 is one tap away." |
| 4:10 | Settings, switch to Bahasa Melayu | "The whole app, including the reasons." |
| 4:30 | Show the results table in the report | "On scam types it knows, it finds about 8 in 10. On themes it has never seen, about 4 in 10 as high risk, or 2 in 3 if you count Caution. We publish both." |

**Message 1**

> Tahniah! Anda memenangi RM8,888 dalam cabutan bertuah Shopee. Bayar RM250 duit proses dalam masa 24 jam di http://shopee-hadiah.top/tuntut

**Message 2**

> Maybank: TAC 482913 for transfer RM200. Never share your TAC with anyone.

**Address 3**

> http://maybank2u.com.my.secure-login.top/verify

## Likely questions

**Is this just ChatGPT?** No. A small trained model, written rules and a link inspector run on the phone. A language model is optional, only rephrases findings, and cannot change the score.

**How accurate is it?** Give both numbers from the report. Explain that the Malaysian test messages were written by the team, so a field study comes next.

**Why not use a bigger AI model?** We tested one. It caught 79% of new scam themes, against 37.5% for ours, but false alarms on the known set rose from 0.2% to 5.2%, and it is far too large for the phone. Combining the two is our next experiment.

**Are you connected to PDRM or NSRC?** No, and the app says so. Semak Mule and NSRC have no public API that we found. We do use Bank Negara's published alert list, through a daily copy from OpenSanctions.

**What if scammers copy "never share your TAC"?** That sentence cancels only the OTP sign inside the same sentence. Links, payment requests and threats still count.
