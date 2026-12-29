# Demo script, about five minutes

**Before you start.** Install the release APK, accept the terms and open Threats once while you have Wi-Fi so both official lists are on the phone. Turn on live protection. Then turn on airplane mode: everything below works offline, and showing that is part of the story. Demo messages use invented senders and web addresses.

| Time | Do | Say |
|---|---|---|
| 0:00 | Show airplane mode, open the app | "Everything you will see runs on this phone, with no internet." |
| 0:20 | Paste message 1 on the home screen, tap Check it | "It says Critical. More useful, it shows why." |
| 0:50 | Point at the coloured bar | "The score comes apart: this much from the wording, this much from warning signs, this much from the link." |
| 1:15 | Scroll to the marked phrases and What to do | "It marks the exact words, then gives steps for this kind of scam." |
| 1:40 | Check message 2 | "A real bank TAC message. It mentions a bank, money and a code, and it stays low, because it tells you *not* to share the code." |
| 2:05 | Links, paste the three addresses with commas | "Three at once, riskiest first. One of them only pretends to be Maybank." |
| 2:35 | Numbers, `+65 6123 4567, +44 20 7946 0958` | "Any country. A foreign number is not a scam by itself, and we say so." |
| 3:00 | Protection | "It watches for apps from outside a store, open Wi-Fi and risky settings. If you allow it, it checks new messages too. None of it leaves the phone." |
| 3:30 | Threats | "Only Bank Negara and the Securities Commission. No user gossip, no AI guesses." |
| 3:50 | Home, Already sent money? | "If it is too late, 997 is one tap away." |
| 4:10 | Settings, switch to Bahasa Melayu | "The whole app, including the reasons." |
| 4:30 | Show the version table in the report | "On messages it never saw in training, it went from about 4 in 10 scams to 7 in 10. It still misses the rest, and we publish that too." |

To show the server, add one step: under Settings, Where checks run, tap the ScamShield server and agree. There is no address to type. With a scam.ai key on the server, check a link and point at the line that says what scam.ai found.

**Message 1**

> Tahniah! Anda memenangi RM8,888 dalam cabutan bertuah Shopee. Bayar RM250 duit proses dalam masa 24 jam di http://shopee-hadiah.top/tuntut

**Message 2**

> Maybank: TAC 482913 for transfer RM200. Never share your TAC with anyone.

**Addresses 3**

> http://maybank2u.com.my.secure-login.top/verify, https://www.maybank2u.com.my, example.com

## Likely questions

**Is this just ChatGPT?** No. A small trained model, written rules and a link inspector run on the phone. The server can add scam.ai, which is always shown under its own name. A language model is optional, only rephrases findings, and cannot change the score.

**How accurate is it?** Give both numbers from the report. Explain that the Malaysian test messages were written by the team, so a field study comes next.

**Why not use a bigger AI model?** We tested one. Against version 1 it caught 79% of new scam themes where ours caught 37.5%, but its false alarms on the known set were 5.2% against 0.2%, and it is far too large for the phone. Our small model now reaches 70.8%.

**Are you connected to PDRM or NSRC?** No, and the app says so. Semak Mule and NSRC have no public API that we found. We do use the alert lists Bank Negara and the Securities Commission publish, through a daily copy from OpenSanctions. INTERPOL publishes no list we could use.

**What if scammers copy "never share your TAC"?** That sentence cancels only the OTP sign inside the same sentence. Links, payment requests and threats still count.
