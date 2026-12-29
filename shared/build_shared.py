"""Single source of truth for rules, brands, actions and thresholds.

Run `python shared/build_shared.py`. It writes shared/detection.json, which is read by BOTH the
Python backend and the on-device Kotlin engine, so the two cannot drift apart.

Regex rules: keep to the subset supported identically by Python `re`, java.util.regex and Android ICU
(no possessive quantifiers, no named groups, no variable-width lookbehind). Text is lower-cased first.
"""
import json
from pathlib import Path

from brands import BRANDS
from code_words import BERI, SECRET, VERB_GIVE

def T(en, ms): return {"en": en, "ms": ms}

R = []
def rule(id, weight, cats, patterns, title, why, suppress=None, context=False):
    # context=True: only counts when a non-context rule also matched (a bank name alone means nothing)
    R.append(dict(id=id, contextOnly=context, weight=weight, categories=cats, patterns=patterns, suppress=suppress or [], title=title, why=why))

rule("otp_request", 1.6, {"account_takeover": 1.0, "bank_impersonation": .3},
  [rf"\b{VERB_GIVE}\b.{{0,40}}\b{SECRET}\b", rf"\b{BERI}\b.{{0,40}}\b{SECRET}\b", rf"\b(?:need|require|perlu|perlukan|minta|mahu|nak)\b.{{0,25}}\b(?:otp|tac|pin|cvv)\b",
   r"\b(?:tell|give|send|forward|pass|read)\b.{0,12}\b(?:me|us|it to me)\b.{0,15}\b(?:code|kod)\b|\b(?:code|kod)\b.{0,40}\b(?:send it to me|forward it|hantar (?:kat|pada|kepada) (?:saya|aku|kami)|bagi (?:kat|pada|balik|saya))\b", r"\b(?:bagi|bagitahu|beritahu|hantar)\b.{0,15}\bkod\b"],
  T("Asks for an OTP, PIN or password", "Meminta OTP, PIN atau kata laluan"),
  T("No bank, courier or government officer needs your one-time code. Whoever holds it can approve a transfer as you.",
    "Tiada bank, kurier atau pegawai kerajaan memerlukan kod sekali guna anda. Sesiapa yang memegangnya boleh meluluskan pemindahan atas nama anda."),
  [r"\b(?:never|do not|don't|dont|not to|jangan|tidak akan|tak akan|usah)\b"])
rule("personal_data_request", 0.9, {"account_takeover": .5, "bank_impersonation": .3},
  [r"\b(?:send|give|share|provide|reply with|confirm|update|submit)\b.{0,40}\b(?:ic number|ic no|nric|mykad|card number|card details|account number|bank details|online banking|username|full name and ic)\b",
   r"\b(?:beri|berikan|bagi|hantar|kongsi|nyatakan|sahkan|kemas\s*kini|masukkan)\b.{0,40}\b(?:no(?:mbor)?\.?\s*(?:ic|kad pengenalan|akaun|kad)|butiran (?:bank|kad|akaun|perbankan)|maklumat (?:bank|kad|akaun|perbankan)|gambar ic|salinan ic)\b"],
  T("Asks for identity or bank details", "Meminta butiran pengenalan atau bank"),
  T("Your IC and account details are enough to open accounts or loans in your name.", "Nombor IC dan butiran akaun anda cukup untuk membuka akaun atau pinjaman atas nama anda."),
  [r"\b(?:never|do not|don't|dont|jangan|tidak akan)\b"])
rule("urgency", 0.55, {"general": .2},
  [r"\b(?:immediately|urgent(?:ly)?|act now|right now|asap|final (?:notice|reminder|warning)|last (?:chance|warning)|expires? (?:today|tonight|soon)|before midnight|within (?:the next )?\d+\s*(?:hours?|hrs?|minutes?|mins?)|today only)\b",
   r"\b(?:segera|serta[- ]?merta|sekarang juga|cepat|notis terakhir|amaran terakhir|peluang terakhir|hari ini juga|sebelum (?:tengah malam|pukul)|dalam (?:masa |tempoh )\d+\s*(?:jam|minit)|tamat (?:hari ini|malam ini)|tempoh terhad)\b"],
  T("Pushes you to act fast", "Mendesak anda bertindak cepat"),
  T("Rushing you is how scammers stop you from checking with someone you trust.", "Desakan ialah cara penipu menghalang anda daripada menyemak dengan orang yang anda percayai."), context=True)
rule("account_threat", 0.9, {"bank_impersonation": 1.0, "phishing": .4},
  [r"\b(?:account|card|online banking|profile|access|wallet|sim|line|number)\b.{0,40}\b(?:suspend(?:ed)?|block(?:ed)?|frozen|locked|restricted|deactivat(?:ed|ion)|terminated|limited|disabled|closed)\b",
   r"\b(?:akaun|kad|perbankan|akses|talian|sim|dompet|nombor)\b.{0,40}\b(?:disekat|dibekukan|digantung|ditamatkan|dikunci|dinyahaktif(?:kan)?|ditutup|dihadkan)\b",
   r"\b(?:unusual|suspicious|unauthori[sz]ed)\b.{0,20}\b(?:activity|login|transaction|transfer)\b", r"\b(?:transaksi|aktiviti|log masuk)\b.{0,20}\b(?:mencurigakan|luar biasa|tidak sah)\b"],
  T("Threatens to lock an account", "Mengugut untuk menyekat akaun"),
  T("A blocked-account scare is the most common opening for a fake bank page. Check in your bank's own app instead.", "Ugutan bahawa akaun disekat ialah helah paling biasa untuk membawa anda ke laman bank palsu. Semak melalui aplikasi rasmi bank anda."))
rule("legal_threat", 1.3, {"authority_impersonation": 1.0},
  [r"\b(?:arrest(?: warrant)?|warrant|money laundering|court (?:order|case|action|summons)|summons|legal action|prosecut(?:ed|ion)|criminal (?:case|record)|drug trafficking|blacklisted by)\b",
   r"\b(?:waran(?: tangkap)?|tangkap(?:an)?|ditangkap|pengubahan wang haram|(?:kes|perintah|saman) mahkamah|mahkamah|tindakan undang[- ]undang|didakwa|kes jenayah|saman tertunggak|pengedaran dadah)\b"],
  T("Threatens arrest or court action", "Mengugut tangkapan atau tindakan mahkamah"),
  T("Police and courts do not settle cases by phone call, chat or bank transfer. This is the pattern known locally as a Macau scam.", "Polis dan mahkamah tidak menyelesaikan kes melalui panggilan, chat atau pindahan bank. Corak ini dikenali sebagai Macau scam."))
rule("authority_name", 0.35, {"authority_impersonation": .7},
  [r"\b(?:bank negara|bnm|pdrm|bukit aman|royal malaysia police|police (?:officer|station|department|headquarters)|inspector|sergeant|lhdn|hasil|inland revenue|sprm|macc|mcmc|skmm|kwsp|epf|perkeso|socso|jpj|customs|kastam|kpdn|jpn|imigresen|immigration|polis|inspektor|sarjan|pegawai (?:bank|polis|kastam))\b"],
  T("Uses the name of an authority", "Menggunakan nama pihak berkuasa"),
  T("Naming an agency proves nothing. Call the agency on the number printed on its official website.", "Menyebut nama agensi tidak membuktikan apa-apa. Hubungi agensi itu melalui nombor di laman web rasminya."), context=True)
rule("bank_name", 0.2, {"bank_impersonation": .6},
  [r"\b(?:maybank(?:2u)?|m2u|cimb(?: ?clicks)?|public bank|pbe|rhb|hong leong|ambank|bank islam|bsn|bank rakyat|affin|alliance bank|uob|ocbc|hsbc|standard chartered|agrobank|touch ?'?n ?go|tng ewallet|grabpay|boost|shopeepay|duitnow)\b"],
  T("Mentions a bank or e-wallet", "Menyebut nama bank atau e-dompet"),
  T("On its own this is normal. It matters here only together with the other signs.", "Perkara ini biasa jika bersendirian. Ia penting di sini hanya bersama tanda lain."), context=True)
rule("payment_request", 0.55, {"general": .4},
  [r"(?<!for )(?<!your )(?<!a )(?<!the )(?<!untuk )\b(?:transfer|pay|bank[- ]?in|deposit|remit|send)\b.{0,40}(?:\brm ?\d|\bmyr\b|\bfee\b|\bfees\b|\bcharges?\b|\btax\b|\bdeposit\b|\bmoney\b|\bfunds?\b|\bfull amount\b|\bsavings\b)",
   r"(?<!untuk )(?<!for )(?<!your )(?<!a )(?<!the )\b(?:bayar|jelaskan|pindahkan|pindah|transfer|bank[- ]?in|masukkan|deposit|hantar)\b.{0,40}(?:\brm ?\d|\byuran\b|\bcaj\b|\bfi\b|\bcukai\b|\bdeposit\b|\bduit\b|\bwang\b|\bsimpanan\b)"],
  T("Asks you to send money", "Meminta anda menghantar wang"),
  T("Before any transfer, check the account number on PDRM's Semak Mule and call the person on a number you already had.", "Sebelum sebarang pindahan, semak nombor akaun di Semak Mule PDRM dan hubungi orang itu melalui nombor sedia ada."),
  [r"\b(?:never|do not|don't|dont|jangan|usah|elakkan)\b"])
rule("safe_account", 2.0, {"authority_impersonation": 1.0, "bank_impersonation": .4},
  [r"\b(?:safe|secure|holding|temporary|government|bank negara|bnm|investigation|official)\s+(?:bank\s+)?account\b.{0,40}|\bthird[- ]party account\b", r"\bakaun (?:selamat|sementara|siasatan|pihak ketiga|bank negara|bnm|kerajaan|khas)\b"],
  T("Tells you to move money to a “safe” account", "Menyuruh memindahkan wang ke akaun “selamat”"),
  T("There is no such thing as a safe account run by the police or Bank Negara. Money sent there is gone.", "Tiada akaun selamat yang dikendalikan polis atau Bank Negara. Wang yang dihantar ke situ akan hilang."))
rule("advance_fee", 1.2, {"prize": .5, "loan": .6, "general": .3},
  [r"\b(?:processing|release|admin(?:istration)?|activation|clearance|insurance|registration|unlock|stamp(?:ing)?|legal|redelivery|handling|verification)\s*(?:fee|fees|charge|charges|payment|deposit)\b",
   r"\b(?:yuran|caj|fi|duit|bayaran|deposit)\s*(?:proses|pemprosesan|pelepasan|pendaftaran|pengaktifan|aktivasi|insurans|guaman|pengurusan|pentadbiran|penghantaran semula|setem)\b"],
  T("Wants a fee before you receive something", "Mahu yuran sebelum anda menerima sesuatu"),
  T("Paying first to unlock a prize, loan or parcel usually leads to another fee, not to the thing promised.", "Membayar dahulu untuk hadiah, pinjaman atau bungkusan biasanya membawa kepada yuran lain, bukan apa yang dijanjikan."))
rule("prize", 1.2, {"prize": 1.0},
  [r"\b(?:you(?:'ve| have)?\s*(?:been\s*)?(?:won|win|selected|chosen)|winner|lucky (?:draw|winner|customer|number)|claim (?:your|ur|the) (?:prize|reward|gift|cash|voucher)|free (?:iphone|gift|cash|voucher|rm ?\d[\d,]*)|grand prize|unclaimed prize)\b",
   r"\b(?:anda (?:telah )?(?:menang|terpilih|memenangi)|pemenang|cabutan bertuah|pelanggan bertuah|nombor bertuah|(?:tebus|tuntut|ambil) (?:hadiah|ganjaran|baucar|wang)|hadiah (?:utama|wang tunai|percuma)|menang(?:i)? (?:hadiah|rm|wang|sebuah)|baucar percuma)\b"],
  T("Says you won something", "Mengatakan anda memenangi sesuatu"),
  T("You cannot win a draw you never entered. Real contests do not ask winners for money or codes.", "Anda tidak boleh memenangi cabutan yang tidak pernah anda sertai. Pertandingan sebenar tidak meminta wang atau kod daripada pemenang."))
rule("investment", 1.4, {"investment": 1.0},
  [r"\b(?:guaranteed|fixed|assured|risk[- ]free|zero risk|no risk)\b.{0,30}\b(?:profits?|returns?|income|roi|gains?|dividends?)\b", r"\b(?:profits?|returns?|roi|dividends?)\b.{0,25}\b\d+\s?(?:%|x|percent)", r"\b\d+\s?%\s*(?:daily|per day|a day|weekly|monthly|profit|return)", r"\b(?:double|triple|multiply) your (?:money|capital|investment|savings)\b", r"\binvest\b.{0,20}\brm ?\d.{0,40}\b(?:get|earn|receive|become)\b",
   r"\b(?:pulangan|keuntungan|untung|dividen)\b.{0,30}(?:\b\d+\s?(?:%|x|kali|peratus)|\bdijamin\b|\btetap\b|\bharian\b)", r"\b(?:dijamin|jaminan)\s*(?:untung|pulangan|keuntungan)\b", r"\bmodal\b.{0,25}\brm ?\d.{0,40}\b(?:dapat|untung|jadi|pulangan)\b", r"\blabur\b.{0,20}\brm ?\d.{0,30}\b(?:dapat|jadi|terima)\b", r"\bgandakan (?:wang|duit|modal|simpanan)\b", r"\b(?:tanpa|sifar|zero) risiko\b"],
  T("Promises guaranteed or very high returns", "Menjanjikan pulangan terjamin atau sangat tinggi"),
  T("No licensed investment in Malaysia can guarantee profit. Check the company on the Securities Commission and BNM alert lists.", "Tiada pelaburan berlesen di Malaysia boleh menjamin keuntungan. Semak syarikat di senarai amaran Suruhanjaya Sekuriti dan BNM."))
rule("job_offer", 1.0, {"job": 1.0},
  [r"\b(?:part[- ]time (?:job|work)|online job|work from home|home[- ]based job|easy (?:job|money|income)|simple tasks?|no experience (?:needed|required))\b", r"\b(?:earn|income|salary|paid)\b.{0,20}\brm ?\d[\d,.]*\s*(?:-\s*(?:rm ?)?\d[\d,.]*\s*)?(?:daily|per day|a day|/day|weekly)", r"\b(?:like|follow|rate|review)\b.{0,20}\b(?:youtube|tiktok|instagram|shopee|lazada|hotels?|videos?|products?)\b.{0,30}\b(?:earn|paid|commission|get|rm)\b",
   r"\b(?:kerja (?:sambilan|separuh masa|part ?time|dari rumah|online|dalam talian)|kerja mudah|tugasan (?:mudah|ringkas|online)|tiada pengalaman|tanpa pengalaman)\b", r"\b(?:top[- ]?up|tambah nilai|prepay|prabayar|recharge)\b.{0,40}\b(?:unlock|withdraw|get back|buka|keluarkan|dapat)\b", r"\b(?:no interview|tanpa temuduga)\b", r"\b(?:pendapatan|gaji|komisen|upah)\b.{0,25}\brm ?\d[\d,.]*.{0,20}\b(?:sehari|harian|seminggu|setiap hari)\b"],
  T("Offers easy money for simple tasks", "Menawarkan wang mudah untuk tugasan ringkas"),
  T("Task scams pay small amounts first, then ask you to top up to unlock your earnings.", "Penipuan tugasan membayar sedikit dahulu, kemudian meminta anda menambah wang untuk mengeluarkan pendapatan anda."))
rule("delivery", 0.95, {"delivery": 1.0},
  [r"\b(?:parcel|package|shipment|delivery|item)\b.{0,50}\b(?:held|on hold|failed|unable|could not|unsuccessful|pending|detained|customs|returned|incomplete address|update your address|redelivery)\b",
   r"\b(?:bungkusan|parcel|penghantaran|barang|kiriman)\b.{0,50}\b(?:ditahan|gagal|tertangguh|tidak (?:dapat|berjaya)|dipulangkan|kastam|alamat (?:tidak lengkap|salah)|kemas\s*kini alamat|penghantaran semula)\b"],
  T("Claims there is a problem with a parcel", "Mendakwa ada masalah dengan bungkusan"),
  T("Look up the tracking number in the courier's own app. Couriers do not collect fees through a link in an SMS.", "Semak nombor penjejakan dalam aplikasi rasmi kurier. Kurier tidak mengutip bayaran melalui pautan SMS."))
rule("loan", 1.1, {"loan": 1.0},
  [r"\b(?:instant|fast|easy|quick|guaranteed|pre-?approved)\s*(?:approval\s*)?(?:personal\s*)?loans?\b", r"\bloans?\b.{0,40}\b(?:approved|no (?:ccris|ctos|documents?|guarantor|credit check)|blacklist(?:ed)?|low interest)\b",
   r"\bpinjaman\b.{0,40}\b(?:segera|lulus|mudah|cepat|tanpa|blacklist|senarai hitam|kadar rendah|faedah rendah|diluluskan)\b", r"\b(?:tanpa|tiada|tak semak|masalah) (?:ccris|ctos|penjamin|dokumen)\b"],
  T("Offers a loan with no checks", "Menawarkan pinjaman tanpa semakan"),
  T("Licensed lenders check your records and never collect a fee before paying out.", "Pemberi pinjaman berlesen menyemak rekod anda dan tidak mengutip bayaran sebelum pengeluaran."))
rule("family_emergency", 1.3, {"family": 1.0},
  [r"\b(?:mum|mom|mummy|dad|daddy|papa|auntie|uncle|boss)\b.{0,60}\b(?:new number|lost my phone|phone (?:broke|broken|spoilt|died)|need money|lend me|borrow|help me (?:transfer|pay))\b", r"\b(?:this is my new number|changed my number|using a friend'?s phone)\b", r"\b(?:accident|hospital|surgery|stranded|detained)\b.{0,60}\b(?:money|transfer|deposit|pay|rm ?\d)",
   r"\b(?:mak|ibu|ayah|abah|bapa|kakak|abang|makcik|pakcik|bos)\b.{0,60}\b(?:nombor baru|no baru|telefon (?:rosak|hilang)|fon (?:rosak|hilang)|perlu(?:kan)? duit|pinjam (?:duit|wang)|tolong (?:transfer|bank[- ]?in|bayar(?:kan)?))\b", r"\b(?:ini nombor baru|tukar nombor|guna (?:telefon|fon) kawan)\b", r"\b(?:kemalangan|hospital|pembedahan|masuk wad)\b.{0,60}\b(?:duit|wang|transfer|deposit|bayar|rm ?\d)"],
  T("Poses as family or a friend in trouble", "Menyamar sebagai keluarga atau rakan yang dalam kesusahan"),
  T("Call the person on the number you already have before sending anything.", "Hubungi orang itu melalui nombor sedia ada sebelum menghantar apa-apa."))
rule("secrecy", 1.1, {"authority_impersonation": .6, "general": .2},
  [r"\b(?:do not|don't|dont|never) (?:tell|inform|discuss|mention)\b.{0,30}\b(?:anyone|anybody|family|bank|police|husband|wife|parents|others)\b", r"\b(?:keep (?:this|it) (?:secret|confidential|private)|strictly confidential|stay on the (?:line|phone|call)|do not hang up|don't hang up)\b",
   r"\bjangan (?:beritahu|bagitahu|maklumkan|cerita|bincang)\b.{0,30}\b(?:sesiapa|orang lain|keluarga|bank|polis|suami|isteri|siapa)\b", r"\b(?:rahsiakan|sulit dan persendirian|jangan letak (?:telefon|panggilan))\b"],
  T("Tells you to keep it secret", "Menyuruh anda merahsiakannya"),
  T("Secrecy keeps you away from the people who would spot the scam.", "Kerahsiaan menjauhkan anda daripada orang yang boleh mengesan penipuan itu."))
rule("app_install", 1.5, {"malware": 1.0},
  [r"\S+\.apk\b|\bapk\b", r"\b(?:download|install)\b.{0,30}\b(?:this|the|our|attached)\b.{0,20}\b(?:app|application|file)\b", r"\b(?:muat turun|pasang|install|download)\b.{0,30}\b(?:aplikasi|app|fail) (?:ini|kami|di bawah|berikut|yang dilampirkan)\b"],
  T("Wants you to install an app from an untrusted source", "Mahu anda memasang aplikasi daripada sumber tidak dipercayai"),
  T("APK files sent by chat are a common way to read your SMS and steal OTPs.", "Fail APK yang dihantar melalui chat ialah cara biasa untuk membaca SMS dan mencuri OTP."))
rule("remote_access", 1.7, {"remote_access": 1.0},
  [r"\b(?:anydesk|teamviewer|quicksupport|rustdesk|airdroid|screen[- ]?shar(?:e|ing)|share your screen|kongsi skrin|kongsikan skrin)\b"],
  T("Asks for control of your screen", "Meminta kawalan skrin anda"),
  T("Screen-sharing lets a stranger watch you log in to your bank.", "Perkongsian skrin membolehkan orang yang tidak dikenali melihat anda log masuk ke akaun bank."))
rule("untraceable_payment", 1.2, {"investment": .4, "general": .3},
  [r"\b(?:usdt|bitcoin|btc|ethereum|crypto wallet|gift cards?|itunes card|google play card|steam card|(?:tng|touch ?'?n ?go) (?:reload )?pin|reload pin|pin tambah nilai|kad hadiah|dompet kripto)\b"],
  T("Wants payment that cannot be reversed", "Mahu bayaran yang tidak boleh ditarik balik"),
  T("Crypto and gift cards are favoured because banks cannot freeze or recall them.", "Kripto dan kad hadiah digemari kerana bank tidak boleh membekukan atau menariknya balik."))
rule("click_link", 0.7, {"phishing": 0.6},
  [r"\b(?:click|tap|visit|log ?in|sign ?in|verify|update|confirm|follow|open)\b.{0,50}(?:\blink\b|\bhttps?://|\bwww\.|\burl\b|\bbelow\b|\bhere\b)", r"\b(?:klik|tekan|layari|lawati|log masuk|sahkan|kemas\s*kini|buka|semak)\b.{0,50}(?:\bpautan\b|\blink\b|\bhttps?://|\bwww\.|\bdi sini\b|\bdi bawah\b)"],
  T("Pushes you to open a link", "Mendesak anda membuka pautan"),
  T("Open the company's app or type its address yourself instead of tapping a link.", "Buka aplikasi syarikat atau taip alamatnya sendiri dan bukannya menekan pautan."))
rule("aid_refund", 1.0, {"aid_refund": 1.0},
  [r"\b(?:refund|rebate|subsidy|cash aid|cash assistance|tax return|government aid|relief fund|compensation)\b.{0,50}\b(?:claim|eligible|approved|apply|entitled|pending|register|unclaimed|verify)\b", r"\b(?:claim|eligible for|entitled to)\b.{0,30}\b(?:refund|rebate|subsidy|cash aid|compensation|government aid)\b",
   r"\b(?:bantuan(?: tunai| kerajaan| khas)?|subsidi|rebat|bayaran balik|pulangan cukai|lebihan cukai|pampasan|str|sara)\b.{0,50}\b(?:tuntut|layak|diluluskan|mohon|daftar|tebus|belum dituntut|sahkan|menerima)\b", r"\b(?:rebat|subsidi)\b.{0,40}\b(?:tuntut|sahkan)\b", r"\b(?:tuntut|mohon|daftar|layak menerima)\b.{0,30}\b(?:bantuan|subsidi|rebat|bayaran balik|pampasan)\b"],
  T("Offers aid, a refund or a rebate", "Menawarkan bantuan, bayaran balik atau rebat"),
  T("Apply for aid only by typing the official .gov.my address yourself. Payouts never need your card or OTP.", "Mohon bantuan hanya dengan menaip sendiri alamat rasmi .gov.my. Pembayaran tidak memerlukan kad atau OTP anda."))
rule("deposit_first", 1.1, {"purchase": 1.0},
  [r"\b(?:deposit|full payment|pay(?:ment)?|transfer)\b.{0,20}\b(?:first|upfront|in advance|before viewing)\b", r"\bno (?:cod|meet ?up|viewing)\b", r"\b(?:owner|landlord) (?:is )?(?:overseas|abroad|outstation)\b",
   r"\b(?:deposit|bayar(?:an)?(?: penuh)?|transfer)\b.{0,20}\b(?:dulu|dahulu|pendahuluan)\b", r"\b(?:tak boleh|tiada|tanpa|no) (?:cod|tengok rumah|jumpa)\b", r"\btuan rumah (?:outstation|luar negara|di luar)\b"],
  T("Wants payment before you see the item", "Mahu bayaran sebelum anda melihat barang"),
  T("Fake sellers and landlords vanish after the deposit. Meet, view or use a platform that holds the money.", "Penjual dan tuan rumah palsu hilang selepas deposit. Jumpa, lihat sendiri atau guna platform yang memegang wang."))
rule("romance_bait", 0.8, {"romance": 1.0},
  [r"\b(?:wrong number|nice to meet you|you seem (?:nice|kind))\b.{0,120}\b(?:invest|trading|gold|crypto|forex|business)\b", r"\b(?:widow|inheritance|next of kin|donate)\b.{0,80}\b(?:million|usd|fund|account|bank)\b", r"\b(?:send|sent|post)\b.{0,20}\b(?:you|my dear|sayang)\b.{0,20}\b(?:gift|parcel|jewel|cash)\b",
   r"\b(?:salah nombor|selamat berkenalan)\b.{0,120}\b(?:labur|pelaburan|trading|emas|kripto|forex)\b", r"\b(?:balu|harta pusaka|waris|menderma|derma)\b.{0,80}\b(?:juta|usd|akaun|bank)\b"],
  T("Stranger steering friendship towards money", "Orang tidak dikenali mengubah persahabatan menjadi soal wang"),
  T("Love and friendship scams start with a harmless chat and take weeks. Never send money to someone you have not met.", "Penipuan cinta bermula dengan chat biasa dan mengambil masa berminggu-minggu. Jangan hantar wang kepada orang yang belum pernah ditemui."))
rule("move_channel", 0.4, {"job": .3, "investment": .3},
  [r"\b(?:add|contact|message|pm|dm|reach)\b.{0,25}\b(?:whatsapp|telegram|wechat|line id)\b", r"\b(?:wa\.me|t\.me)/\S+", r"\b(?:hubungi|tambah|mesej|pm|sertai|join)\b.{0,25}\b(?:whatsapp|telegram|wechat)\b"],
  T("Moves the talk to another chat app", "Mengalihkan perbualan ke aplikasi chat lain"),
  T("Moving to a private chat takes you away from platforms that filter scams.", "Berpindah ke chat peribadi menjauhkan anda daripada platform yang menapis penipuan."))

rule("extortion", 1.9, {"extortion": 1.0},
  [r"\b(?:video|clip|photos?|pictures?|images?|recording|nudes?)\b.{0,80}\b(?:contacts?|friends?(?: list)?|family|everyone|office|public|post(?:ed)?|leak(?:ed)?|viral)\b.{0,80}\b(?:pay|send|transfer|bank[- ]?in|rm ?\d|usdt)\b", r"\b(?:pay|send|transfer|bank[- ]?in)\b.{0,60}\b(?:or|otherwise)\b.{0,50}\b(?:video|clip|photos?|pictures?|everyone|contacts?|family|public|office)\b", r"\bhacked your (?:phone|computer|device|camera|email)\b",
   r"\b(?:video|klip|gambar|rakaman|bogel)\b.{0,80}\b(?:kenalan|kawan|keluarga|semua orang|pejabat|sebarkan|disebarkan|viral|tular)\b.{0,80}\b(?:bayar|hantar|transfer|bank[- ]?in|rm ?\d|usdt)\b", r"\b(?:bayar|transfer|bank[- ]?in|hantar)\b.{0,60}\b(?:atau|kalau tidak|jika tidak)\b.{0,50}\b(?:video|klip|gambar|keluarga|kenalan|sebar)\w*", r"\bgodam (?:telefon|komputer|peranti|kamera|emel) (?:anda|awak)\b"],
  T("Threatens to expose you unless you pay", "Mengugut mendedahkan anda jika tidak membayar"),
  T("Paying does not stop blackmail, it brings more demands. Stop replying, keep the messages and go to the police.", "Membayar tidak menghentikan peras ugut, malah membawa lebih banyak tuntutan. Berhenti membalas, simpan mesej dan buat laporan polis."))
rule("mule_offer", 1.8, {"mule": 1.0},
  [r"\b(?:rent|lend|sell|use|borrow)\b.{0,30}\b(?:your |bank |savings |unused )+accounts?\b", r"\baccounts?\b.{0,20}\b(?:to rent|for rent|rental)\b", r"\b(?:hand over|give|send)\b.{0,25}\b(?:atm|debit|bank) card\b.{0,40}\b(?:login|password|pin|cash|rm ?\d)", r"\breceive (?:payments?|money|transfers?)\b.{0,60}\b(?:pass|forward|transfer) (?:it|them) on\b",
   r"\b(?:sewa(?:kan)?|pinjam(?:kan)?|jual|guna)\b.{0,30}\bakaun (?:bank|simpanan|anda|awak)\b", r"\bakaun\b.{0,25}\b(?:untuk disewa|disewa)\b", r"\b(?:serah(?:kan)?|beri|bagi)\b.{0,20}\bkad (?:atm|debit|bank)\b.{0,40}"],
  T("Wants to use your bank account", "Mahu menggunakan akaun bank anda"),
  T("Lending your account makes you a money mule. The account owner can be charged, even if they never saw the money.", "Meminjamkan akaun menjadikan anda keldai akaun. Pemilik akaun boleh didakwa walaupun tidak pernah melihat wang itu."), [r"\b(?:never|do not|don't|dont|jangan)\b"])
rule("recovery_offer", 1.4, {"recovery": 1.0},
  [r"\b(?:recover|get back|return|release|claim back)\b.{0,40}\b(?:lost|stolen|scammed|your) (?:money|funds?|crypto|losses)\b", r"\b(?:scam victims?|scammed before|were you scammed|lost money in)\b.{0,120}\b(?:recover\w*|get (?:your |their )?money back|refund|fee|cost|payment)\b", r"\b(?:lost|stolen) funds\b.{0,80}\b(?:found|traced|located|release)\b",
   r"\b(?:dapatkan balik|pulihkan|tuntut semula|pulangkan)\b.{0,40}\b(?:duit|wang|dana|kerugian)\b", r"\b(?:mangsa scam|kena scam|kena tipu|rugi dalam)\b.{0,120}\b(?:dapat(?:kan)? balik|pulihkan|kos|bayar|upah)\b"],
  T("Promises to recover lost money", "Menjanjikan pemulihan wang yang hilang"),
  T("People who were scammed are often targeted again. Real recovery goes through your bank, NSRC and the police, with no fee up front.", "Mangsa penipuan sering disasarkan semula. Pemulihan sebenar melalui bank, NSRC dan polis, tanpa bayaran pendahuluan."), [r"\b(?:never|jangan|tidak pernah)\b"])
rule("payment_details_changed", 1.2, {"business_email": 1.0},
  [r"\b(?:changed|new|updated?|different)\b.{0,25}\b(?:bank account|banks|account (?:number|details)|banking details)\b.{0,120}\b(?:invoice|payment|remit|settle|salary|pay)\b", r"\b(?:invoice|payment|salary|remit)\b.{0,80}\bnew (?:bank )?account\b", r"\b(?:our|the) (?:old|previous) (?:account|bank details)\b.{0,60}\b(?:audit|closed|ignore|not use)\b",
   r"\b(?:tukar|bertukar|menukar|akaun baha?ru)\b.{0,30}\bakaun(?: bank)?\b.{0,120}\b(?:invois|bayaran|jelaskan|gaji)\b", r"\b(?:invois|bayaran|gaji)\b.{0,80}\bakaun (?:bank )?baha?ru\b"],
  T("Says the payment account has changed", "Mengatakan akaun bayaran telah bertukar"),
  T("Fake invoices redirect real payments this way. Confirm by calling the company on a number you already had.", "Invois palsu mengalihkan bayaran sebenar dengan cara ini. Sahkan dengan menelefon syarikat melalui nombor sedia ada."))
rule("billing_problem", 1.0, {"phishing": .8},
  [r"\b(?:payment|card|billing)\b.{0,40}\b(?:failed|declined|could not be processed|unsuccessful|problem|expired)\b.{0,80}\b(?:update|confirm|re-?enter|verify|renew)\b", r"\b(?:could not|cannot|can't|unable to) (?:process|renew)\b.{0,80}\b(?:payment|plan|subscription|card)\b.{0,80}\b(?:update|confirm|re-?enter|verify|details)\b", r"\b(?:insurance|protection plan|premium|trial)\b.{0,80}\b(?:charged|deducted|billed)\b.{0,60}\b(?:cancel|stop|call|press)\b",
   r"\bbayaran\b.{0,40}\b(?:gagal|ditolak|tidak dapat diproses)\b.{0,80}\b(?:kemas\s*kini|sahkan|masukkan)\b", r"\btidak dapat memproses\b.{0,60}\bbayaran\b", r"\b(?:insurans|pelan perlindungan|premium|percubaan)\b.{0,80}\b(?:dicaj|ditolak|dibilkan)\b.{0,60}\b(?:batal\w*|hentikan|berhenti|hubungi|tekan)\b"],
  T("Claims a billing problem or surprise charge", "Mendakwa masalah bil atau caj mengejut"),
  T("Open the company's own app to check your plan. Fake bills are made to push you into typing card details or calling a fake agent.", "Buka aplikasi rasmi syarikat untuk menyemak pelan anda. Bil palsu dibuat supaya anda menaip butiran kad atau menghubungi ejen palsu."))
rule("points_expiry", 0.9, {"prize": .6, "phishing": .5},
  [r"\b(?:points?|coins|rewards?|miles)\b.{0,50}\b(?:expir\w+|about to be lost|will be removed|last day)\b.{0,60}\b(?:redeem|claim|swap)\b", r"\b(?:redeem|claim|swap)\b.{0,60}\b(?:points?|coins)\b.{0,60}\b(?:free|only pay|just pay|delivery|postage)\b", r"\blast day to redeem\b",
   r"\b(?:mata(?: ganjaran)?|syiling|ganjaran)\b.{0,50}\b(?:luput|hampir hilang|dibuang|tamat)\b.{0,60}\b(?:tebus|tuntut|tukar)\b", r"\bhari terakhir tebus\b"],
  T("Rushes you to redeem points", "Mendesak anda menebus mata ganjaran"),
  T("Check your points inside the bank's or shop's own app. Fake redemption pages ask for a small postage fee to get your card.", "Semak mata dalam aplikasi rasmi bank atau kedai. Laman tebusan palsu meminta bayaran pos kecil untuk mendapatkan kad anda."))
rule("receive_money_trick", 1.3, {"purchase": .8, "phishing": .5},
  [r"\b(?:card|bank account|link|here|details)\b.{0,50}\bto (?:receive|get|release|collect)\b.{0,25}\b(?:the |your )?(?:money|payment|funds?|rm ?\d)", r"\b(?:kad|akaun bank|pautan|di sini|butiran)\b.{0,50}\buntuk (?:terima|dapat(?:kan)?|melepaskan|keluarkan)\b.{0,25}\b(?:duit|wang|bayaran|rm ?\d)"],
  T("Asks for your card so you can receive money", "Meminta kad supaya anda boleh menerima wang"),
  T("You never need a card number, PIN or OTP to receive a payment. Those are only used to take money out.", "Anda tidak memerlukan nombor kad, PIN atau OTP untuk menerima bayaran. Ia hanya digunakan untuk mengeluarkan wang."))
rule("personal_donation", 1.0, {"charity": 1.0},
  [r"\b(?:donat\w+|flood victims?|orphanage|relief fund|surgery)\b.{0,120}\b(?:personal(?:ly)?|'s account|usdt|wallet|transfer to)\b", r"\b(?:derma\w*|sumbangan|mangsa banjir|anak yatim|tahfiz|tabung bantuan)\b.{0,120}\b(?:akaun peribadi|secara peribadi|terus ke akaun|usdt|wallet|transfer ke)\b"],
  T("Collects donations into a private account", "Mengutip derma ke akaun peribadi"),
  T("Give through a registered charity's official page. A private account cannot show where the money goes.", "Derma melalui laman rasmi badan amal berdaftar. Akaun peribadi tidak dapat menunjukkan ke mana wang itu pergi."))

rule("utility_cutoff", 1.1, {"phishing": .7, "authority_impersonation": .3},
  [r"\b(?:electricity|power|water|internet|unifi|line|supply|service)\b.{0,45}\b(?:disconnect(?:ed|ion)?|cut off|terminat(?:ed|ion)|suspend(?:ed)?|interrupt(?:ed|ion))\b.{0,60}\b(?:pay|settle|clear|bill|outstanding|overdue|within|today)\b",
   r"\b(?:tnb|tenaga nasional|air selangor|syabas|unifi|telekom)\b.{0,50}\b(?:tunggakan|bil|terputus|dipotong|digantung)\b",
   r"\b(?:bil|bekalan|elektrik|air|internet|talian)\b.{0,45}\b(?:terputus|dipotong|ditamatkan|digantung|tertunggak)\b.{0,60}\b(?:bayar|jelaskan|selesaikan|langsai|hari ini|dalam)\b"],
  T("Threatens to cut off a utility unless you pay", "Mengugut memotong bekalan jika anda tidak membayar"),
  T("Utilities send bills through their own app or counter, not a chat link with a deadline. Check your account in the official app.",
    "Utiliti menghantar bil melalui aplikasi atau kaunter rasmi, bukan pautan chat bertarikh akhir. Semak akaun anda dalam aplikasi rasmi."))
rule("callback_number", 0.7, {"authority_impersonation": .4, "phishing": .4},
  [r"\b(?:call|dial|phone|contact|press|tekan)\b.{0,20}\b(?:this number|the number below|\d|1 to|2 to)\b.{0,40}\b(?:officer|agent|support|customer service|department|to (?:speak|dispute|cancel|verify))\b",
   r"\b(?:to (?:cancel|dispute|stop) (?:this|the) (?:charge|order|payment|transaction))\b.{0,30}\b(?:call|dial|press|contact)\b",
   r"\b(?:hubungi|dail|telefon|tekan)\b.{0,20}\b(?:nombor ini|nombor di bawah|\d|1 untuk|2 untuk)\b.{0,40}\b(?:pegawai|ejen|khidmat pelanggan|jabatan|untuk (?:batal|bantah|sahkan))\b"],
  T("Tells you to call a number it gives you", "Menyuruh anda menghubungi nombor yang diberi"),
  T("A number inside the message reaches the scammer, not the real company. Use the number on your card or the official website.",
    "Nombor dalam mesej itu menghubungi penipu, bukan syarikat sebenar. Guna nombor pada kad anda atau laman web rasmi."), context=True)
rule("overpayment_refund", 1.3, {"purchase": .7, "phishing": .5},
  [r"\b(?:transfer(?:red)?|sent|paid|bank(?:ed)?[- ]?in)\b.{0,40}\b(?:too much|extra|by mistake|wrong(?:ly)?|double|more than)\b.{0,60}\b(?:refund|return|send back|transfer back|pay back|balance|difference)\b",
   r"\b(?:refund|return|send back|pay back)\b.{0,30}\b(?:the )?(?:extra|difference|balance|overpaid)\b",
   r"\b(?:terlebih|tersalah|tersilap|dua kali)\b.{0,40}\b(?:transfer|bayar|bank[- ]?in|hantar)\b.{0,60}\b(?:pulang(?:kan)?|refund|bayar balik|kembalikan|baki|lebihan)\b"],
  T("Claims they overpaid and wants money back", "Mendakwa terlebih bayar dan mahu wang dikembalikan"),
  T("A faked transfer slip makes you refund real money for a payment that never arrived. Confirm the money is truly in your account first.",
    "Slip pindahan palsu memperdaya anda supaya memulangkan wang sebenar bagi bayaran yang tidak pernah masuk. Pastikan wang benar-benar ada dalam akaun dahulu."))
rule("gift_card_errand", 1.5, {"business_email": .6, "general": .4},
  [r"\b(?:buy|get|purchase|grab)\b.{0,30}\b(?:google play|itunes|apple|steam|amazon|razer|spotify)\b.{0,15}\b(?:gift ?cards?|cards?|vouchers?|codes?)\b",
   r"\bgift ?cards?\b.{0,40}\b(?:send|share|scratch|photo|picture|code|pin|at the back)\b",
   r"\b(?:beli(?:kan)?|dapatkan)\b.{0,30}\b(?:google play|itunes|apple|steam)\b.{0,15}\b(?:gift ?card|kad hadiah|baucar|kod)\b"],
  T("Asks you to buy gift cards and send the codes", "Meminta anda membeli kad hadiah dan menghantar kodnya"),
  T("A boss or agency that asks for gift-card codes is a scammer. The codes are spent the moment you send the photo.",
    "Bos atau agensi yang meminta kod kad hadiah ialah penipu. Kod itu dibelanjakan sebaik sahaja anda menghantar gambarnya."))
rule("qr_receive_trick", 1.4, {"purchase": .7, "phishing": .5},
  [r"\b(?:scan|imbas)\b.{0,30}\b(?:qr|duitnow|kod qr)\b.{0,40}\b(?:to (?:receive|get|claim|collect)|untuk (?:terima|dapat|tuntut|menerima))\b.{0,25}\b(?:payment|money|refund|deposit|duit|wang|bayaran)\b",
   r"\b(?:qr|duitnow)\b.{0,20}\b(?:to receive|untuk terima|untuk menerima)\b"],
  T("Says to scan a QR code to receive money", "Menyuruh anda mengimbas kod QR untuk menerima wang"),
  T("Scanning a DuitNow QR authorises a payment out of your account. You never scan a code to receive money, only to pay.",
    "Mengimbas QR DuitNow membenarkan bayaran keluar dari akaun anda. Anda tidak pernah mengimbas kod untuk menerima wang, hanya untuk membayar."))
rule("case_reference", 0.5, {"authority_impersonation": .6},
  [r"\b(?:case|report|reference|file|warrant|summons|complaint)\b\.?\s*(?:no|number|id|ref)?\.?\s*[:#]?\s*[A-Z0-9]{2,}[-/][A-Z0-9]{2,}",
   r"\b(?:no|nombor)\.?\s*(?:kes|laporan|rujukan|fail|waran|saman)\s*[:#]?\s*[A-Z0-9]{2,}[-/][A-Z0-9]{2,}"],
  T("Quotes an official-looking case or report number", "Memetik nombor kes atau laporan yang kelihatan rasmi"),
  T("A case number is easy to invent and proves nothing. Verify any case by calling the agency on its official number.",
    "Nombor kes mudah dicipta dan tidak membuktikan apa-apa. Sahkan sebarang kes dengan menghubungi agensi melalui nombor rasminya."), context=True)

# Added in 3.2.0: what the scam makes you do, rather than its topic.
rule("code_favour", 1.5, {"account_takeover": 1.0},
  [r"\b(?:send|give|tell|pass|read|share|screenshot|forward)\b.{0,40}\b(?:(?:the )?(?:\d|six|four|eight)[ -]?(?:numbers|digits|letters)|digits that|numbers? (?:that|you|they|it) .{0,20}(?:arrive|send|sent|receive|get|text)|code (?:that|which|they|you) .{0,20}(?:arrive|send|sent|receive|get))",
   r"\b(?:vote|voting)\b.{0,140}\b(?:code|sms|digits|\d numbers|log ?in)\b",
   r"\b(?:bagi|beri|hantar|beritahu|bagitau|bacakan|kongsi|screenshot)\b.{0,40}\b(?:\d nombor|\d digit|digit yang|nombor (?:yang|tu yang) .{0,20}(?:sampai|dapat|diterima|keluar|masuk)|kod yang .{0,20}(?:sampai|dapat|diterima)|sms tu)\b",
   r"\b(?:undi|undian)\b.{0,140}\b(?:kod|sms|digit|\d nombor|log masuk)\b"],
  T("Asks you to pass on a code sent to you", "Meminta anda memberi kod yang dihantar kepada anda"),
  T("The numbers in that SMS open your own account. A friend, a contest or a vote never needs them, and a friend's account may already be stolen.",
    "Nombor dalam SMS itu membuka akaun anda sendiri. Kawan, pertandingan atau undian tidak pernah memerlukannya, dan akaun kawan itu mungkin sudah dicuri."),
  suppress=[r"\b(?:never|do not|don't|jangan)\b.{0,30}\b(?:share|give|send|tell|kongsi|beri|hantar)\b"])
rule("stay_on_line", 1.3, {"authority_impersonation": 1.0},
  [r"\b(?:do not|don't|dont) (?:hang up|end (?:the|this) call|cut the call)\b|\bstay on (?:the )?(?:line|call|phone)\b|\bpress \d (?:to|for) (?:talk|speak|the (?:officer|investigat))",
   r"\b(?:connect|transfer|pass) you to (?:the |an? )?(?:investigat\w+|officer|inspector|police)\b|\bgo (?:somewhere|to a) (?:quiet|private)\b",
   r"\bjangan (?:letak|matikan|putuskan) (?:telefon|panggilan|talian)\b|\btekan \d untuk (?:bercakap|disambung)",
   r"\bsambungkan\b.{0,25}\b(?:pegawai|penyiasat|polis|inspektor)\b|\btempat (?:sunyi|yang sunyi|tertutup)\b"],
  T("Tells you to stay on the call", "Menyuruh anda jangan meletakkan telefon"),
  T("Keeping you on the phone stops you from thinking or asking someone. Hang up. A real officer never minds that you call back on the official number.",
    "Mereka mengekalkan panggilan supaya anda tidak sempat berfikir atau bertanya orang lain. Letak telefon. Pegawai sebenar tidak kisah jika anda menghubungi semula nombor rasmi."),
  suppress=[r"\b(?:hang up and call|letak telefon dan)\b"])
rule("officer_account", 1.6, {"authority_impersonation": .5, "loan": .4, "phishing": .3},
  [r"\b(?:our|the|my|his) (?:\w+ )?(?:officer|agent|supervisor|staff|nurse|manager|inspector|technician)(?:'s)?(?: own| personal)? account\b|\b(?:bank in|transfer|pay|give|pass|hand)\b.{0,40}\bto (?:our|the|my) (?:officer|agent|supervisor|nurse|technician|courier|runner|driver)\b",
   r"\bakaun (?:pegawai|penyelia|ejen|wakil|jururawat|juruteknik|pengurus|staf)\b|\b(?:bank ?in|transfer|bayar|serah|serahkan|beri)\b.{0,40}\b(?:kepada|ke|pada) (?:pegawai|penyelia|ejen|wakil|jururawat|juruteknik|runner|pemandu)\b"],
  T("Wants money sent to a staff member", "Mahu wang dihantar kepada seorang kakitangan"),
  T("Banks, hospitals and government offices are paid at a counter or through their own official account, never through an officer or agent.",
    "Bank, hospital dan pejabat kerajaan dibayar di kaunter atau melalui akaun rasmi mereka, bukan melalui pegawai atau ejen."))
rule("pay_to_withdraw", 1.8, {"job": .7, "investment": .6},
  [r"\b(?:pay|add|top[ -]?up|deposit|put in|clear)\b.{0,70}\b(?:to|before (?:you can)?|so (?:that )?you can|and (?:then )?everything can be) ?(?:be )?(?:withdraw\w*|cash(?:ed)? out|unlock\w*|unfreeze|open your (?:earnings|account)|take (?:the |your )?(?:profit|money)|taken out|release)\b",
   r"\b(?:wallet|earnings?|commission|profit|balance|account)\b.{0,50}\b(?:frozen|locked|negative)\b.{0,90}\b(?:top[ -]?up|add|pay|deposit)\b",
   r"\b(?:bayar|tambah|masukkan|top ?up|deposit)\b.{0,70}\b(?:untuk|baru boleh|lepas tu boleh|supaya boleh|sebelum boleh) ?(?:keluarkan|pengeluaran|withdraw|buka (?:kunci|pendapatan|akaun)|cairkan)\b",
   r"\b(?:komisen|untung|baki|pendapatan|dompet|akaun)\b.{0,50}\b(?:kunci|dikunci|beku|dibekukan|negatif)\b.{0,90}\b(?:tambah|bayar|top ?up|masukkan)\b"],
  T("Asks you to pay before you can take money out", "Meminta bayaran sebelum anda boleh mengeluarkan wang"),
  T("The balance on the screen is not real. Each payment is followed by another reason to pay, and nothing is ever paid out.",
    "Baki di skrin itu tidak wujud. Setiap bayaran diikuti alasan lain untuk membayar lagi, dan tiada apa-apa akan dikeluarkan."))
rule("social_tasks", 1.2, {"job": 1.0},
  [r"\b(?:follow|like|rate|review|subscribe to)\b.{0,45}\b(?:accounts?|pages?|videos?|channels?|shops?|restaurants?|hotels?|tiktok|instagram|youtube|google)\b.{0,90}\b(?:rm ?\d|paid|earn|get|salary|commission)\b",
   r"\b(?:prepaid|combination|combo|advance) orders?\b|\btrial task\b|\btask (?:wallet|group|level)\b",
   r"\b(?:follow|like|beri rating|ulas|subscribe)\b.{0,45}\b(?:akaun|page|video|channel|kedai|restoran|hotel|tiktok|instagram|google)\b.{0,90}\b(?:rm ?\d|dibayar|dapat|upah|komisen|bayaran)\b",
   r"\b(?:pesanan|tugasan|order) (?:prabayar|kombinasi|combo|percubaan)\b"],
  T("Pays you to like, follow or review", "Membayar anda untuk like, follow atau ulasan"),
  T("The first small payments are bait. Soon you are asked to put in your own money for bigger tasks, and it does not come back.",
    "Bayaran kecil pada mulanya hanyalah umpan. Kemudian anda diminta memasukkan wang sendiri untuk tugasan lebih besar, dan ia tidak akan kembali."))
rule("multiplied_money", 1.6, {"investment": 1.0},
  [r"\brm ?\d[\d,.]*k?\b.{0,40}\b(?:into|become|becomes|turns? into|to)\b.{0,15}\brm ?\d[\d,.]*k?\b.{0,40}\b(?:days?|hours?|week|weeks|month|months)\b",
   r"\b(?:double|triple|ten times|\d+ ?x|\d+ times)\b.{0,30}\b(?:your money|capital|more|back|in \d+)\b",
   r"\b(?:modal|rm ?\d[\d,.]*)\b.{0,60}\b(?:jadi|menjadi|dapat balik|pulangan)\b.{0,25}\b(?:rm ?\d|\d+ ?ribu|\w+ ribu|berganda)\b.{0,40}\b(?:hari|jam|minggu|bulan)\b|\b(?:hari|jam|minggu)\b.{0,20}\b(?:kemudian|dapat|jadi)\b.{0,20}\b(?:rm ?\d|\w+ ribu)\b",
   r"\b(?:gandakan|sepuluh kali ganda|berkali ganda|dua kali ganda)\b"],
  T("Promises to multiply your money quickly", "Berjanji menggandakan wang anda dengan cepat"),
  T("No real investment turns a little money into a lot within days. Check the name on the Securities Commission's Investor Alert List.",
    "Tiada pelaburan sebenar yang menjadikan wang sedikit berlipat kali ganda dalam beberapa hari. Semak namanya dalam Senarai Amaran Pelabur Suruhanjaya Sekuriti."))
rule("id_photo", 1.2, {"account_takeover": .4, "prize": .4, "aid_refund": .3},
  [r"\b(?:photo|picture|image|selfie|copy|snap)s?\b.{0,20}\b(?:of )?(?:your |the )?(?:ic|mykad|identity card|passport|bank card|atm card|debit card)\b.{0,60}\b(?:claim|win|prize|receive|apply|verify|loan|front and back|both sides)\b|\bic\b.{0,20}\bfront and back\b",
   r"\bgambar (?:ic|mykad|kad pengenalan|pasport|kad bank|kad atm)\b.{0,60}\b(?:tuntut|menang|hadiah|terima|mohon|sahkan|depan (?:dan |& ?)?belakang)\b|\bic depan (?:dan |& ?)?belakang\b"],
  T("Wants a photo of your IC or card", "Mahu gambar IC atau kad anda"),
  T("With a picture of your IC someone can open accounts or loans in your name. Give it only at an official counter or in an app you opened yourself.",
    "Dengan gambar IC anda, orang lain boleh membuka akaun atau membuat pinjaman atas nama anda. Berikan hanya di kaunter rasmi atau dalam aplikasi yang anda buka sendiri."))
rule("bypass_warning", 1.8, {"malware": 1.0},
  [r"\b(?:turn off|disable|switch off|ignore)\b.{0,25}\b(?:play protect|antivirus|security warning|the warning)\b|\binstall anyway\b|\ballow (?:all (?:the )?permissions?|unknown (?:sources|apps)|accessibility|sms access)\b|\bgive (?:it|the app) access to (?:sms|messages|accessibility)\b",
   r"\b(?:matikan|tutup|abaikan)\b.{0,25}\b(?:play protect|antivirus|amaran (?:keselamatan|telefon))\b|\bpasang juga\b|\bbenarkan (?:semua kebenaran|sumber tidak diketahui|akses sms|kebolehcapaian)\b|\bberi akses (?:sms|mesej|kebolehcapaian)\b"],
  T("Tells you to ignore your phone's warnings", "Menyuruh anda mengabaikan amaran telefon"),
  T("Those warnings and permissions protect your messages and bank app. Only someone who wants to get in asks you to switch them off.",
    "Amaran dan kebenaran itu melindungi mesej dan aplikasi bank anda. Hanya orang yang mahu menceroboh akan menyuruh anda mematikannya."),
  suppress=[r"\b(?:never|do not|don't|jangan)\b.{0,20}\b(?:turn off|disable|ignore|matikan|abaikan|benarkan)\b"])
rule("guided_banking", 1.8, {"bank_impersonation": .7, "remote_access": .5},
  [r"\b(?:open|log ?in to|use)\b.{0,20}\b(?:your )?(?:bank(?:ing)? app|online banking)\b.{0,60}\b(?:while|and (?:follow|read|tell)|guide|on (?:a|the) call|with our)\b|\b(?:follow|do) (?:my|our|the officer's) (?:steps|instructions)\b.{0,60}\bbank\w*\b|\b(?:approve|accept)\b.{0,40}\b(?:request|notification|secure ?\w*)\b.{0,40}\b(?:pops? up|bank app|now)\b",
   r"\bbuka (?:aplikasi|app) bank\b.{0,60}\b(?:sambil|semasa|bimbing|ikut|sementara)\b|\bikut (?:arahan|langkah) (?:saya|kami|pegawai)\b.{0,60}\bbank\w*\b|\bluluskan\b.{0,40}\b(?:permintaan|notifikasi|secure ?\w*)\b.{0,40}\b(?:keluar|aplikasi bank|sekarang)\b"],
  T("Guides you through your own bank app", "Membimbing anda menggunakan aplikasi bank anda sendiri"),
  T("Someone who tells you what to press in your bank app is making you approve a transfer. Bank staff never do this.",
    "Orang yang memberitahu anda apa yang perlu ditekan dalam aplikasi bank sedang membuat anda meluluskan pindahan wang. Kakitangan bank tidak pernah berbuat begitu."))
rule("hold_fee", 1.0, {"purchase": 1.0},
  [r"\b(?:booking|reservation|holding|lock) (?:fee|money|payment)?\s*(?:of )?(?:rm ?\d|fee|money|today|tonight|by tonight|now)|\b(?:pay|bank in|transfer|half)\b.{0,35}\bto (?:hold|lock|reserve|secure|book) (?:it|the|your|this)?\b|\b(?:cannot|can't|no) (?:do )?(?:cod|meet ?up)\b",
   r"\b(?:must|need to|have to) pay (?:in )?full\b.{0,20}\b(?:first|today|now)\b|\bkena bayar penuh\b.{0,20}\b(?:dulu|dahulu|hari ni|hari ini|sekarang)\b",
   r"\b(?:duit|wang|yuran|bayar(?:an)?) (?:tempahan|booking|kunci)\b.{0,30}\b(?:rm ?\d|dulu|dahulu|sekarang|hari ini|malam ini)\b|\b(?:tak boleh|tiada|tak buat) (?:cod|jumpa)\b|\bcod tak boleh\b|\b(?:transfer|bayar|bank ?in) (?:penuh )?(?:dulu|dahulu)\b.{0,40}\b(?:pos|hantar|lori|gerak|kunci)\b"],
  T("Wants payment before you can see the item", "Mahu bayaran sebelum anda melihat barang"),
  T("Rushing a booking fee and refusing to meet are the usual marks of an item that does not exist. See it first, or pay through the shop's own checkout.",
    "Mendesak bayaran tempahan dan enggan berjumpa ialah tanda biasa barang yang tidak wujud. Lihat dahulu, atau bayar melalui pembayaran rasmi platform itu."),
  suppress=[r"\b(?:no payment until|test (?:it )?(?:first|dulu)|after (?:the )?name transfer|lepas tukar nama)\b"])
rule("gift_abroad", 1.4, {"romance": 1.0, "delivery": .3},
  [r"\b(?:sent|sending|posted|shipped)\b.{0,50}\b(?:gift|box|package|parcel|watch|jewel\w+|pounds|dollars|cash)\b.{0,90}\b(?:customs|tax|clearance|courier will call|pay)\b",
   r"\b(?:hantar|pos|kirim)\b.{0,50}\b(?:hadiah|kotak|jam|duit pound|barang kemas|bungkusan)\b.{0,90}\b(?:kastam|cukai|pelepasan|jelaskan bayaran|bayar)\b"],
  T("A gift from abroad that needs a payment", "Hadiah dari luar negara yang memerlukan bayaran"),
  T("There is no parcel. The customs officer who calls is part of the same group, and real customs never ask you to pay into a person's account.",
    "Bungkusan itu tidak wujud. Pegawai kastam yang menghubungi anda ialah sebahagian daripada kumpulan yang sama, dan kastam sebenar tidak pernah meminta bayaran ke akaun individu."))
rule("fine_grows", 1.0, {"phishing": .5, "authority_impersonation": .4},
  [r"\b(?:it |fine |penalty |which )?(?:becomes|doubles|rises to|increases to|goes up to|or a)\b.{0,15}(?:\brm ?\d|\b(?:after|within|compound|fine)\b)|\b(?:compound|fine|penalty)\b.{0,40}\b(?:applies|will be (?:imposed|charged|doubled))\b",
   r"\b(?:menjadi|naik kepada|berganda)\b.{0,15}(?:\brm ?\d|\bselepas\b)|\b(?:kompaun|denda|penalti)\b.{0,40}\b(?:dikenakan|berganda|dinaikkan)\b"],
  T("Threatens a fine that grows", "Mengugut denda yang akan meningkat"),
  T("The rising amount is there to rush you. Look the fine up yourself on the council's or agency's own site or app.",
    "Jumlah yang meningkat itu bertujuan mendesak anda. Semak sendiri denda itu di laman atau aplikasi rasmi majlis atau agensi berkenaan."), context=True)
rule("inside_quota", 1.2, {"loan": .6, "aid_refund": .4},
  [r"\b(?:insider|inside|special|internal) (?:quota|channel|officer|contact)\b|\bno need to (?:wait|queue|ballot)\b|\bskip the (?:queue|ballot|waiting list)\b",
   r"\b(?:kuota|pegawai|orang|saluran) dalaman\b|\btak perlu (?:tunggu )?(?:undian|giliran|beratur)\b|\bkuota khas\b.{0,60}\b(?:bayar|rm ?\d|letak nama)\b"],
  T("Claims to have inside help", "Mendakwa ada bantuan orang dalam"),
  T("Homes, aid and visas are given through public applications. Paying someone for a shortcut is a scam, and can also be a crime.",
    "Rumah, bantuan dan visa diberikan melalui permohonan terbuka. Membayar seseorang untuk jalan pintas ialah penipuan, dan boleh juga menjadi kesalahan."))
rule("quiet_settlement", 1.6, {"authority_impersonation": 1.0},
  [r"\bsettle\b.{0,30}\b(?:quietly|privately|outside|here and now|between us)\b|\b(?:quietly|privately)\b.{0,30}\b(?:settle|pay)\b",
   r"\b(?:selesai|settle)\b.{0,20}\b(?:cara baik|cara elok|luar mahkamah|diam-diam|senyap-senyap)\b.{0,60}|\bduit kopi\b"],
  T("Offers to settle a case quietly for money", "Menawarkan penyelesaian kes secara senyap dengan wang"),
  T("No real officer closes a case for cash. Hang up, then call the station or the school yourself to ask.",
    "Tiada pegawai sebenar menutup kes dengan wang tunai. Letak telefon, kemudian hubungi sendiri balai atau sekolah itu untuk bertanya."))
rule("card_as_pledge", 1.9, {"mule": .6, "loan": .5},
  [r"\b(?:atm|debit|bank) card\b.{0,30}\b(?:and|with|together with) (?:the |your )?(?:pin|login|password)\b|\b(?:pass|give|hand|courier|send)\b.{0,25}\b(?:us|me|our|him|to)\b.{0,25}\b(?:the |your )?(?:atm |bank |debit )?card and (?:pin|login)\b",
   r"\bkad (?:atm|bank|debit)\b.{0,30}\b(?:dan|serta|bersama) (?:pin|login|kata laluan|no pin)\b|\b(?:serah|serahkan|beri|pos|hantar)\b.{0,30}\bkad\b.{0,15}\b(?:dan|serta) (?:pin|login)\b"],
  T("Wants your bank card with its PIN", "Mahu kad bank anda berserta PIN"),
  T("Whoever holds your card and PIN controls your account, and you are responsible for what passes through it. Police treat it as a crime.",
    "Sesiapa yang memegang kad dan PIN menguasai akaun anda, dan anda bertanggungjawab atas wang yang melaluinya. Polis menganggapnya satu kesalahan."),
  suppress=[r"\b(?:never|do not|don't|jangan)\b"])

CATEGORIES = {
 "bank_impersonation": T("Bank impersonation", "Penyamaran bank"), "authority_impersonation": T("Fake officer or Macau scam", "Pegawai palsu atau Macau scam"),
 "account_takeover": T("OTP or account theft", "Kecurian OTP atau akaun"), "phishing": T("Phishing link", "Pautan pancingan data"),
 "prize": T("Prize scam", "Penipuan hadiah"), "investment": T("Investment scam", "Penipuan pelaburan"), "job": T("Job or task scam", "Penipuan kerja atau tugasan"),
 "delivery": T("Fake delivery", "Penghantaran palsu"), "loan": T("Loan scam", "Penipuan pinjaman"), "family": T("Fake family emergency", "Kecemasan keluarga palsu"),
 "aid_refund": T("Fake aid or refund", "Bantuan atau bayaran balik palsu"), "purchase": T("Fake sale or rental", "Jualan atau sewaan palsu"), "romance": T("Love or friendship scam", "Penipuan cinta atau persahabatan"),
 "extortion": T("Blackmail", "Peras ugut"), "mule": T("Money mule offer", "Tawaran keldai akaun"), "recovery": T("Fake money recovery", "Penipuan pemulihan wang"), "business_email": T("Changed payment account", "Akaun bayaran bertukar"), "charity": T("Fake donation", "Derma palsu"),
 "malware": T("Harmful app", "Aplikasi berbahaya"), "remote_access": T("Remote access scam", "Penipuan akses jauh"),
 "payment_qr": T("Payment QR code", "Kod QR pembayaran"), "phone": T("Phone number", "Nombor telefon"),
 "general": T("Suspicious request", "Permintaan mencurigakan"), "none": T("No clear scam pattern", "Tiada corak penipuan yang jelas"),
}

URL_IND = {
 "official_domain": (0, T("Matches an official address we know", "Sepadan dengan alamat rasmi yang kami ketahui"), T("The address belongs to {brand}. Still check that you reached it on purpose.", "Alamat ini milik {brand}. Tetap pastikan anda membukanya dengan sengaja.")),
 "brand_lookalike": (1.6, T("Imitates a known brand", "Meniru jenama terkenal"), T("This looks like {brand}, but the real address is {official}.", "Ini kelihatan seperti {brand}, tetapi alamat sebenar ialah {official}.")),
 "homograph": (1.5, T("Uses look-alike letters", "Menggunakan huruf serupa"), T("Some characters come from another alphabet and only look like normal letters.", "Sesetengah aksara berasal daripada abjad lain dan hanya kelihatan seperti huruf biasa.")),
 "punycode": (0.8, T("Encoded international address", "Alamat antarabangsa berkod"), T("An xn-- address can hide foreign characters.", "Alamat xn-- boleh menyembunyikan aksara asing.")),
 "ip_host": (1.3, T("Uses a bare number instead of a name", "Menggunakan nombor dan bukannya nama"), T("Real businesses use a domain name, not an IP address.", "Perniagaan sebenar menggunakan nama domain, bukan alamat IP.")),
 "userinfo": (1.4, T("Hides the real address after an @", "Menyembunyikan alamat sebenar selepas @"), T("Everything before the @ is a decoy. The page opens at {host}.", "Semua yang tertulis sebelum @ hanyalah umpan. Laman dibuka di {host}.")),
 "shortener": (0.6, T("Shortened link", "Pautan dipendekkan"), T("The real destination is hidden until you open it.", "Destinasi sebenar tersembunyi sehingga anda membukanya.")),
 "risky_tld": (0.55, T("Ending often used in throwaway sites", "Akhiran yang kerap digunakan laman sementara"), T(".{tld} names are cheap and appear often in scam campaigns. Many honest sites use them too.", "Nama .{tld} murah dan kerap muncul dalam kempen penipuan. Banyak laman yang sah turut menggunakannya.")),
 "many_subdomains": (0.35, T("Unusually long chain of names", "Rantaian nama yang luar biasa panjang"), T("The part that counts is {domain}, near the end.", "Bahagian yang penting ialah {domain}, berhampiran hujung.")),
 "many_hyphens": (0.35, T("Several hyphens in the name", "Beberapa sempang dalam nama"), T("Scam sites often join trusted words with hyphens.", "Laman penipuan sering menggabungkan perkataan dipercayai dengan sempang.")),
 "no_https": (0.4, T("Not encrypted", "Tidak disulitkan"), T("Anything typed on this page can be read by others on the network.", "Apa yang ditaip di laman ini boleh dibaca oleh orang lain dalam rangkaian.")),
 "https_note": (0, T("Encrypted connection", "Sambungan disulitkan"), T("HTTPS only protects data in transit. Scam sites use it too, so it is not a sign of trust.", "HTTPS hanya melindungi data semasa dihantar. Laman penipuan juga menggunakannya, jadi ia bukan tanda dipercayai.")),
 "sensitive_words": (0.4, T("Address talks about logins or claims", "Alamat menyebut log masuk atau tuntutan"), T("Words like {words} are placed in addresses to look official.", "Perkataan seperti {words} diletakkan dalam alamat supaya kelihatan rasmi.")),
 "redirect_param": (0.5, T("Can forward you elsewhere", "Boleh mengalihkan anda"), T("The address carries a second address inside it.", "Alamat ini membawa alamat kedua di dalamnya.")),
 "personal_param": (0.3, T("Carries personal data", "Membawa data peribadi"), T("The link seems to contain an email, phone number or token.", "Pautan ini kelihatan mengandungi e-mel, nombor telefon atau token.")),
 "odd_port": (0.5, T("Unusual port", "Port luar biasa"), T("Public websites rarely use port {port}.", "Laman web awam jarang menggunakan port {port}.")),
 "apk_download": (1.6, T("Downloads an Android app", "Memuat turun aplikasi Android"), T("Install only from trusted sources. An app from a link skips the safety checks of an official app store.", "Pasang hanya daripada sumber dipercayai. Aplikasi daripada pautan melangkau semakan keselamatan gedung aplikasi rasmi.")),
 "very_long": (0.2, T("Very long address", "Alamat sangat panjang"), T("Length is used to push the real domain out of view.", "Kepanjangan digunakan untuk menyembunyikan domain sebenar.")),
 "new_domain": (1.3, T("Registered very recently", "Baru didaftarkan"), T("This domain is {days} days old. Scam sites are usually new.", "Domain ini berusia {days} hari. Laman penipuan biasanya baharu.")),
 "young_domain": (0.5, T("Registered in the last six months", "Didaftarkan dalam enam bulan lalu"), T("This domain is {days} days old.", "Domain ini berusia {days} hari.")),
 "older_domain": (0, T("Established domain", "Domain yang sudah lama wujud"), T("Registered {days} days ago. Old domains can still be hacked or misused.", "Didaftarkan {days} hari lalu. Domain lama masih boleh digodam atau disalah guna.")),
 "malformed": (0.5, T("Not a valid web address", "Bukan alamat web yang sah"), T("We could not read this as a normal address.", "Kami tidak dapat membaca ini sebagai alamat biasa.")),
}
PHONE_IND = {
 "official_line": (0, T("Published official line", "Talian rasmi yang diterbitkan"), T("This is the published number for {name}. Caller ID can be faked, so hang up and dial it yourself.", "Ini nombor yang diterbitkan untuk {name}. ID pemanggil boleh dipalsukan, jadi letak telefon dan dail sendiri.")),
 "invalid_number": (0.5, T("Not a valid number", "Nombor tidak sah"), T("The length or prefix does not fit any known numbering plan.", "Panjang atau awalan tidak sepadan dengan mana-mana pelan penomboran.")),
 "foreign_number": (0, T("Number from another country", "Nombor dari negara lain"), T("The country code belongs to {country}. That is not a warning on its own, but it is odd if the caller claims to be a local bank or agency.", "Kod negara ini milik {country}. Ia bukan amaran jika bersendirian, tetapi pelik jika pemanggil mendakwa dari bank atau agensi tempatan.")),
 "premium_rate": (0.6, T("Premium-rate number", "Nombor kadar premium"), T("Calling back may cost far more than a normal call.", "Menghubungi semula mungkin jauh lebih mahal daripada panggilan biasa.")),
 "repeated_digits": (0.2, T("Unusual repeating pattern", "Corak berulang luar biasa"), T("Spoofed numbers sometimes use repeated digits. This is weak evidence.", "Nombor palsu kadangkala menggunakan digit berulang. Ini bukti yang lemah.")),
 "unknown_number": (0, T("No record found", "Tiada rekod ditemui"), T("Not finding a number does not make it safe or unsafe. Malaysian numbers can be checked on Semak Mule.", "Ketiadaan rekod tidak bermakna nombor itu selamat atau tidak selamat. Nombor Malaysia boleh disemak di Semak Mule.")),
}
QR_IND = {
 "qr_payment": (0, T("Payment QR code", "Kod QR pembayaran"), T("Paying here sends money to {name}. Make sure this is who you mean to pay.", "Membayar di sini menghantar wang kepada {name}. Pastikan ini penerima yang anda maksudkan.")),
 "qr_crc_bad": (1.2, T("Payment code is damaged or altered", "Kod pembayaran rosak atau diubah"), T("The built-in checksum does not match its contents.", "Nombor semakan dalam kod ini tidak sepadan dengan kandungannya.")),
 "qr_no_name": (0.7, T("No recipient name in the code", "Tiada nama penerima dalam kod"), T("A shop's payment QR normally carries the business name.", "QR pembayaran kedai biasanya membawa nama perniagaan.")),
 "qr_foreign": (0.4, T("Recipient outside Malaysia", "Penerima di luar Malaysia"), T("The code is registered in {country}.", "Kod ini didaftarkan di {country}.")),
 "qr_wifi": (0.4, T("Joins a Wi-Fi network", "Menyertai rangkaian Wi-Fi"), T("Joining {name} lets its owner see where you connect.", "Menyertai {name} membolehkan pemiliknya melihat sambungan anda.")),
 "qr_phone": (0.1, T("Starts a call or SMS", "Memulakan panggilan atau SMS"), T("Scanning would contact {name}.", "Mengimbas akan menghubungi {name}.")),
 "qr_text": (0, T("Plain text", "Teks biasa"), T("The code holds text, not a link.", "Kod ini mengandungi teks, bukan pautan.")),
}
INTEL_IND = {
 "confirmed_match": T("On a verified alert list", "Dalam senarai amaran yang disahkan"),
 "community_report": T("Reported by other users", "Dilaporkan oleh pengguna lain"),
 "model_language": T("Wording resembles known scams", "Ayat menyerupai penipuan yang diketahui"),
 "model_language_why": T("The language model weighed these words most: {words}.", "Model bahasa memberi pemberat paling tinggi kepada: {words}."),
 "confirmed_match_why": T("Listed by {source} as “{name}”.", "Disenaraikan oleh {source} sebagai “{name}”."),
 "community_report_why": T("{count} unverified reports from users. Nobody has confirmed them.", "{count} laporan pengguna yang belum disahkan. Tiada sesiapa mengesahkannya."),
}

ACTIONS = {
 "stop_contact": T("Do not reply or call back.", "Jangan balas atau hubungi semula."),
 "no_code": T("Do not share any OTP, PIN or password.", "Jangan kongsi sebarang OTP, PIN atau kata laluan."),
 "no_link": T("Do not open the link.", "Jangan buka pautan itu."),
 "no_pay": T("Do not send money until you have checked by another route.", "Jangan hantar wang sehingga anda menyemak melalui cara lain."),
 "call_official": T("Call the company on the number from its official website or the back of your card.", "Hubungi syarikat melalui nombor di laman web rasmi atau di belakang kad anda."),
 "semak_mule": T("Check the phone or account number on PDRM's Semak Mule.", "Semak nombor telefon atau akaun di Semak Mule PDRM."),
 "call_family": T("Call your relative on the number you already have.", "Hubungi ahli keluarga melalui nombor sedia ada."),
 "check_licence": T("Look up the company on Bank Negara's Financial Consumer Alert list and the Securities Commission's alert list.", "Semak syarikat di senarai Amaran Pengguna Kewangan Bank Negara dan senarai amaran Suruhanjaya Sekuriti."),
 "no_install": T("Do not install the file. If you did, turn off mobile data and Wi-Fi now, then call your bank.", "Jangan pasang fail itu. Jika sudah, matikan data mudah alih dan Wi-Fi sekarang, kemudian hubungi bank."),
 "check_app": T("Check the status inside the courier's own app.", "Semak status dalam aplikasi rasmi kurier."),
 "police": T("Keep the messages and make a police report.", "Simpan mesej dan buat laporan polis."),
 "official_charity": T("Give through the charity's own official page.", "Derma melalui laman rasmi badan amal itu."),
 "keep_card": T("Never lend your bank account, ATM card or login.", "Jangan sesekali pinjamkan akaun bank, kad ATM atau butiran log masuk anda."),
 "block_report": T("Block the sender, then report it.", "Sekat penghantar, kemudian laporkan."),
 "ask_someone": T("Show it to someone you trust before you decide.", "Tunjukkan kepada orang yang anda percayai sebelum membuat keputusan."),
 "stay_alert": T("Nothing here stood out, but a low score is not proof of safety. If it asks for money or codes later, scan again.", "Tiada apa-apa yang mencurigakan dikesan, tetapi skor rendah bukan bukti bahawa ia selamat. Jika ia meminta wang atau kod nanti, imbas semula."),
 "confirm_payee": T("Read the recipient name on the payment screen before you approve.", "Baca nama penerima di skrin pembayaran sebelum meluluskan."),
 "already_paid": T("Already sent money or shared bank details? Call your bank and NSRC at 997 now.", "Sudah menghantar wang atau berkongsi butiran bank? Hubungi bank anda dan NSRC di 997 sekarang."),
}
CATEGORY_ACTIONS = {
 "bank_impersonation": ["no_code", "no_link", "call_official"], "authority_impersonation": ["stop_contact", "no_pay", "call_official", "semak_mule"],
 "account_takeover": ["no_code", "call_official", "block_report"], "phishing": ["no_link", "no_code", "call_official"], "prize": ["no_pay", "stop_contact", "block_report"],
 "investment": ["no_pay", "check_licence", "semak_mule"], "job": ["no_pay", "stop_contact", "semak_mule"], "delivery": ["no_link", "check_app", "block_report"],
 "loan": ["no_pay", "check_licence", "block_report"], "family": ["call_family", "no_pay"], "aid_refund": ["no_link", "no_code", "call_official"],
 "purchase": ["no_pay", "semak_mule", "ask_someone"], "romance": ["no_pay", "ask_someone", "block_report"],
 "malware": ["no_install", "block_report"], "remote_access": ["stop_contact", "no_code", "call_official"], "payment_qr": ["confirm_payee", "semak_mule"],
 "extortion": ["no_pay", "stop_contact", "police"], "mule": ["keep_card", "stop_contact", "police"], "recovery": ["no_pay", "stop_contact", "police"], "business_email": ["no_pay", "call_official"], "charity": ["no_pay", "official_charity"],
 "phone": ["semak_mule", "stop_contact"], "general": ["ask_someone", "no_pay", "block_report"], "none": ["stay_alert"],
}

EMERGENCY = dict(verified_on="2026-12-27", hotline=dict(name="National Scam Response Centre (NSRC)", number="997", hours=T("24 hours, every day", "24 jam, setiap hari")),
 police=dict(number="999"), sources=["https://www.malaysia.gov.my/en/categories/safety-community-and-law--order/cybersecurity/nsrc-997-hotline", "https://www.thestar.com.my/news/nation/2026/03/03/national-scam-response-centre-now-running-247"],
 steps=[dict(title=T("Call your bank's fraud line", "Hubungi talian penipuan bank anda"), body=T("Use the number on the back of your card. Ask them to freeze the account and stop the transfer.", "Gunakan nombor di belakang kad anda. Minta mereka membekukan akaun dan menghentikan pindahan.")),
  dict(title=T("Call NSRC at 997", "Hubungi NSRC di 997"), body=T("Open 24 hours. Call as soon as you can, ideally within 24 hours of the transfer.", "Dibuka 24 jam. Hubungi secepat mungkin, sebaiknya dalam tempoh 24 jam selepas pindahan.")),
  dict(title=T("Make a police report", "Buat laporan polis"), body=T("Go to the nearest station and bring the evidence. You may need the report to claim.", "Pergi ke balai terdekat dan bawa bukti. Anda mungkin memerlukan laporan untuk tuntutan.")),
  dict(title=T("Keep the evidence", "Simpan bukti"), body=T("Screenshot the chat, the number, the account and the receipt. Do not delete anything.", "Tangkap skrin chat, nombor, akaun dan resit. Jangan padam apa-apa.")),
  dict(title=T("Change your passwords", "Tukar kata laluan"), body=T("Start with online banking and email, from a different phone if you installed anything.", "Mulakan dengan perbankan dalam talian dan e-mel, dari telefon lain jika anda memasang apa-apa."))],
 links=[dict(id="semakmule", name="Semak Mule (PDRM)", url="https://semakmule.rmp.gov.my", what=T("Check a phone number, bank account or company", "Semak nombor telefon, akaun bank atau syarikat")),
  dict(id="bnm_fca", name="Bank Negara Malaysia", url="https://www.bnm.gov.my/fca", what=T("Financial Consumer Alert list", "Senarai Amaran Pengguna Kewangan")),
  dict(id="sc_ial", name="Securities Commission Malaysia", url="https://www.sc.com.my/regulation/enforcement/investor-alerts/sc-investor-alerts/investor-alert-list", what=T("Investor Alert List", "Senarai Amaran Pelabur")),
  dict(id="interpol", name="INTERPOL", url="https://www.interpol.int/en/Crimes/Financial-crime/Social-engineering-scams", what=T("How international scams work", "Cara penipuan antarabangsa berfungsi")),
  dict(id="cyber999", name="Cyber999 (CyberSecurity Malaysia)", url="https://www.mycert.org.my", what=T("Report phishing sites and cyber incidents", "Laporkan laman pancingan data dan insiden siber"))])

OFFICIAL_LINES = [dict(number="997", name="National Scam Response Centre"), dict(number="999", name="Malaysia Emergency Response Services"), dict(number="+601300885465", name="BNMLINK (Bank Negara Malaysia)", alt="1300885465")]

def countries():
    """Names for every region code, in both languages, from Unicode CLDR."""
    from babel import Locale
    import phonenumbers
    en, ms = Locale("en").territories, Locale("ms").territories
    fix = {"MM": "Myanmar", "HK": "Hong Kong", "MO": "Macau", "CD": "DR Congo", "CG": "Congo"}
    return {r: T(fix.get(r, en.get(r, r)), fix.get(r, ms.get(r, en.get(r, r)))) for r in sorted(phonenumbers.SUPPORTED_REGIONS)}


DATA = dict(
 version="2.0.0", countries=countries(),
 thresholds=dict(caution=25, high=50, critical=75),
 levels=dict(low=T("Low apparent risk", "Risiko kelihatan rendah"), caution=T("Caution", "Berhati-hati"), high=T("High risk", "Risiko tinggi"), critical=T("Critical risk", "Risiko kritikal")),
 confidence=dict(low=T("Low confidence", "Keyakinan rendah"), medium=T("Medium confidence", "Keyakinan sederhana"), high=T("High confidence", "Keyakinan tinggi")),
 rules=R, categories=CATEGORIES,
 urlIndicators={k: dict(weight=v[0], title=v[1], why=v[2]) for k, v in URL_IND.items()},
 phoneIndicators={k: dict(weight=v[0], title=v[1], why=v[2]) for k, v in PHONE_IND.items()},
 qrIndicators={k: dict(weight=v[0], title=v[1], why=v[2]) for k, v in QR_IND.items()},
 intelText=INTEL_IND, brands=BRANDS,
 suffixes=["com.my","gov.my","org.my","net.my","edu.my","mil.my","name.my","co.uk","org.uk","ac.uk","com.sg","gov.sg","co.id","go.id","or.id","com.au","com.cn","com.hk","co.jp","co.kr","com.br","com.tr","com.ph","com.vn","co.th","in.th","co.in","com.tw","com.ng","co.za"],
 riskyTlds=["xyz","top","click","icu","vip","shop","live","cc","buzz","cfd","sbs","online","site","info","club","work","link","rest","cyou","monster","quest","pw","tk","ml","ga","cf","gq","bond","lol","cam","fun","win","bid","loan","men","store","website","space"],
 shorteners=["bit.ly","tinyurl.com","goo.gl","t.co","is.gd","cutt.ly","rb.gy","ow.ly","shorturl.at","s.id","rebrand.ly","tiny.cc","v.gd","t.ly","shorturl.asia","linktr.ee","buff.ly","bitly.ws","qrco.de","me-qr.com"],
 sensitiveWords=["login","log-in","signin","verify","verification","secure","account","update","otp","tac","claim","reward","bonus","refund","unlock","suspend","confirm","wallet","bantuan","tuntut","sahkan","hadiah","tebus","percuma","subsidi","akaun"],
 redirectParams=["url","redirect","redirect_uri","redirect_url","next","return","returnurl","goto","dest","destination","continue","target","u","link"],
 personalParams=["email","phone","mobile","ic","nric","token","acc","account","card","msisdn","user"],
 actions=ACTIONS, categoryActions=CATEGORY_ACTIONS, emergency=EMERGENCY, officialLines=OFFICIAL_LINES,
)
if __name__ == "__main__":
    out = Path(__file__).with_name("detection.json")
    out.write_text(json.dumps(DATA, ensure_ascii=False, indent=1))
    import re
    for r in R:
        for p in r["patterns"] + r["suppress"]: re.compile(p)
    print(f"{out}: {len(R)} rules, {len(BRANDS)} brands, {out.stat().st_size//1024} KB")
