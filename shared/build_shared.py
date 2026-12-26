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
  T("Rushing you is how scammers stop you from checking with someone you trust.", "Mendesak anda ialah cara penipu menghalang anda daripada menyemak dengan orang yang dipercayai."))
rule("account_threat", 0.9, {"bank_impersonation": 1.0, "phishing": .4},
  [r"\b(?:account|card|online banking|profile|access|wallet|sim|line|number)\b.{0,40}\b(?:suspend(?:ed)?|block(?:ed)?|frozen|locked|restricted|deactivat(?:ed|ion)|terminated|limited|disabled|closed)\b",
   r"\b(?:akaun|kad|perbankan|akses|talian|sim|dompet|nombor)\b.{0,40}\b(?:disekat|dibekukan|digantung|ditamatkan|dikunci|dinyahaktif(?:kan)?|ditutup|dihadkan)\b",
   r"\b(?:unusual|suspicious|unauthori[sz]ed)\b.{0,20}\b(?:activity|login|transaction|transfer)\b", r"\b(?:transaksi|aktiviti|log masuk)\b.{0,20}\b(?:mencurigakan|luar biasa|tidak sah)\b"],
  T("Threatens to lock an account", "Mengugut untuk menyekat akaun"),
  T("A blocked-account scare is the most common opening for a fake bank page. Check in your bank's own app instead.", "Ugutan akaun disekat ialah pembukaan paling biasa bagi laman bank palsu. Semak melalui aplikasi rasmi bank anda."))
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
  T("You cannot win a draw you never entered. Real contests do not ask winners for money or codes.", "Anda tidak boleh menang cabutan yang tidak pernah disertai. Pertandingan sebenar tidak meminta wang atau kod."))
rule("investment", 1.4, {"investment": 1.0},
  [r"\b(?:guaranteed|fixed|assured|risk[- ]free|zero risk|no risk)\b.{0,30}\b(?:profits?|returns?|income|roi|gains?|dividends?)\b", r"\b(?:profits?|returns?|roi|dividends?)\b.{0,25}\b\d+\s?(?:%|x|percent)", r"\b\d+\s?%\s*(?:daily|per day|a day|weekly|monthly|profit|return)", r"\b(?:double|triple|multiply) your (?:money|capital|investment|savings)\b", r"\binvest\b.{0,20}\brm ?\d.{0,40}\b(?:get|earn|receive|become)\b",
   r"\b(?:pulangan|keuntungan|untung|dividen)\b.{0,30}(?:\b\d+\s?(?:%|x|kali|peratus)|\bdijamin\b|\btetap\b|\bharian\b)", r"\b(?:dijamin|jaminan)\s*(?:untung|pulangan|keuntungan)\b", r"\bmodal\b.{0,25}\brm ?\d.{0,40}\b(?:dapat|untung|jadi|pulangan)\b", r"\blabur\b.{0,20}\brm ?\d.{0,30}\b(?:dapat|jadi|terima)\b", r"\bgandakan (?:wang|duit|modal|simpanan)\b", r"\b(?:tanpa|sifar|zero) risiko\b"],
  T("Promises guaranteed or very high returns", "Menjanjikan pulangan terjamin atau sangat tinggi"),
  T("No licensed investment in Malaysia can guarantee profit. Check the company on the Securities Commission and BNM alert lists.", "Tiada pelaburan berlesen di Malaysia boleh menjamin keuntungan. Semak syarikat di senarai amaran Suruhanjaya Sekuriti dan BNM."))
rule("job_offer", 1.0, {"job": 1.0},
  [r"\b(?:part[- ]time (?:job|work)|online job|work from home|home[- ]based job|easy (?:job|money|income)|simple tasks?|no experience (?:needed|required))\b", r"\b(?:earn|income|salary|paid)\b.{0,20}\brm ?\d[\d,.]*\s*(?:-\s*(?:rm ?)?\d[\d,.]*\s*)?(?:daily|per day|a day|/day|weekly)", r"\b(?:like|follow|rate|review)\b.{0,20}\b(?:youtube|tiktok|instagram|shopee|lazada|hotels?|videos?|products?)\b.{0,30}\b(?:earn|paid|commission|get|rm)\b",
   r"\b(?:kerja (?:sambilan|separuh masa|part ?time|dari rumah|online|dalam talian)|kerja mudah|tugasan (?:mudah|ringkas|online)|tiada pengalaman|tanpa pengalaman)\b", r"\b(?:top[- ]?up|tambah nilai|prepay|prabayar|recharge)\b.{0,40}\b(?:unlock|withdraw|get back|buka|keluarkan|dapat)\b", r"\b(?:no interview|tanpa temuduga)\b", r"\b(?:pendapatan|gaji|komisen|upah)\b.{0,25}\brm ?\d[\d,.]*.{0,20}\b(?:sehari|harian|seminggu|setiap hari)\b"],
  T("Offers easy money for simple tasks", "Menawarkan wang mudah untuk tugasan ringkas"),
  T("Task scams pay small amounts first, then ask you to top up to unlock your earnings.", "Penipuan tugasan membayar sedikit dahulu, kemudian meminta anda menambah wang untuk membuka pendapatan."))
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
  T("Poses as family or a friend in trouble", "Menyamar sebagai keluarga atau rakan yang susah"),
  T("Call the person on the number you already have before sending anything.", "Hubungi orang itu melalui nombor sedia ada sebelum menghantar apa-apa."))
rule("secrecy", 1.1, {"authority_impersonation": .6, "general": .2},
  [r"\b(?:do not|don't|dont|never) (?:tell|inform|discuss|mention)\b.{0,30}\b(?:anyone|anybody|family|bank|police|husband|wife|parents|others)\b", r"\b(?:keep (?:this|it) (?:secret|confidential|private)|strictly confidential|stay on the (?:line|phone|call)|do not hang up|don't hang up)\b",
   r"\bjangan (?:beritahu|bagitahu|maklumkan|cerita|bincang)\b.{0,30}\b(?:sesiapa|orang lain|keluarga|bank|polis|suami|isteri|siapa)\b", r"\b(?:rahsiakan|sulit dan persendirian|jangan letak (?:telefon|panggilan))\b"],
  T("Tells you to keep it secret", "Menyuruh anda merahsiakannya"),
  T("Secrecy keeps you away from the people who would spot the scam.", "Kerahsiaan menjauhkan anda daripada orang yang boleh mengesan penipuan itu."))
rule("app_install", 1.5, {"malware": 1.0},
  [r"\S+\.apk\b|\bapk\b", r"\b(?:download|install)\b.{0,30}\b(?:this|the|our|attached)\b.{0,20}\b(?:app|application|file)\b", r"\b(?:muat turun|pasang|install|download)\b.{0,30}\b(?:aplikasi|app|fail) (?:ini|kami|di bawah|berikut|yang dilampirkan)\b"],
  T("Wants you to install an app outside Google Play", "Mahu anda memasang aplikasi di luar Google Play"),
  T("APK files sent by chat are a common way to read your SMS and steal OTPs.", "Fail APK yang dihantar melalui chat ialah cara biasa untuk membaca SMS dan mencuri OTP."))
rule("remote_access", 1.7, {"remote_access": 1.0},
  [r"\b(?:anydesk|teamviewer|quicksupport|rustdesk|airdroid|screen[- ]?shar(?:e|ing)|share your screen|kongsi skrin|kongsikan skrin)\b"],
  T("Asks for control of your screen", "Meminta kawalan skrin anda"),
  T("Screen-sharing lets a stranger watch you log in to your bank.", "Perkongsian skrin membolehkan orang asing melihat anda log masuk ke bank."))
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
  T("Stranger steering friendship towards money", "Orang asing mengaitkan persahabatan dengan wang"),
  T("Love and friendship scams start with a harmless chat and take weeks. Never send money to someone you have not met.", "Penipuan cinta bermula dengan chat biasa dan mengambil masa berminggu. Jangan hantar wang kepada orang yang belum pernah ditemui."))
rule("move_channel", 0.4, {"job": .3, "investment": .3},
  [r"\b(?:add|contact|message|pm|dm|reach)\b.{0,25}\b(?:whatsapp|telegram|wechat|line id)\b", r"\b(?:wa\.me|t\.me)/\S+", r"\b(?:hubungi|tambah|mesej|pm|sertai|join)\b.{0,25}\b(?:whatsapp|telegram|wechat)\b"],
  T("Moves the talk to another chat app", "Mengalihkan perbualan ke aplikasi chat lain"),
  T("Moving to a private chat takes you away from platforms that filter scams.", "Berpindah ke chat peribadi menjauhkan anda daripada platform yang menapis penipuan."))

CATEGORIES = {
 "bank_impersonation": T("Bank impersonation", "Penyamaran bank"), "authority_impersonation": T("Fake officer or Macau scam", "Pegawai palsu atau Macau scam"),
 "account_takeover": T("OTP or account theft", "Kecurian OTP atau akaun"), "phishing": T("Phishing link", "Pautan pancingan data"),
 "prize": T("Prize scam", "Penipuan hadiah"), "investment": T("Investment scam", "Penipuan pelaburan"), "job": T("Job or task scam", "Penipuan kerja atau tugasan"),
 "delivery": T("Fake delivery", "Penghantaran palsu"), "loan": T("Loan scam", "Penipuan pinjaman"), "family": T("Fake family emergency", "Kecemasan keluarga palsu"),
 "aid_refund": T("Fake aid or refund", "Bantuan atau bayaran balik palsu"), "purchase": T("Fake sale or rental", "Jualan atau sewaan palsu"), "romance": T("Love or friendship scam", "Penipuan cinta atau persahabatan"),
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
 "userinfo": (1.4, T("Hides the real address after an @", "Menyembunyikan alamat sebenar selepas @"), T("Everything before the @ is a decoy. The page opens at {host}.", "Semua sebelum @ ialah umpan. Laman dibuka di {host}.")),
 "shortener": (0.6, T("Shortened link", "Pautan dipendekkan"), T("The real destination is hidden until you open it.", "Destinasi sebenar tersembunyi sehingga anda membukanya.")),
 "risky_tld": (0.55, T("Ending often used in throwaway sites", "Akhiran yang kerap digunakan laman sementara"), T(".{tld} names are cheap and appear often in scam campaigns. Many honest sites use them too.", "Nama .{tld} murah dan kerap muncul dalam kempen penipuan. Banyak laman jujur turut menggunakannya.")),
 "many_subdomains": (0.35, T("Unusually long chain of names", "Rantaian nama yang luar biasa panjang"), T("The part that counts is {domain}, near the end.", "Bahagian yang penting ialah {domain}, berhampiran hujung.")),
 "many_hyphens": (0.35, T("Several hyphens in the name", "Beberapa sempang dalam nama"), T("Scam sites often join trusted words with hyphens.", "Laman penipuan sering menggabungkan perkataan dipercayai dengan sempang.")),
 "no_https": (0.4, T("Not encrypted", "Tidak disulitkan"), T("Anything typed on this page can be read by others on the network.", "Apa yang ditaip di laman ini boleh dibaca oleh orang lain dalam rangkaian.")),
 "https_note": (0, T("Encrypted connection", "Sambungan disulitkan"), T("HTTPS only protects data in transit. Scam sites use it too, so it is not a sign of trust.", "HTTPS hanya melindungi data semasa dihantar. Laman penipuan juga menggunakannya, jadi ia bukan tanda dipercayai.")),
 "sensitive_words": (0.4, T("Address talks about logins or claims", "Alamat menyebut log masuk atau tuntutan"), T("Words like {words} are placed in addresses to look official.", "Perkataan seperti {words} diletakkan dalam alamat supaya kelihatan rasmi.")),
 "redirect_param": (0.5, T("Can forward you elsewhere", "Boleh mengalihkan anda"), T("The address carries a second address inside it.", "Alamat ini membawa alamat kedua di dalamnya.")),
 "personal_param": (0.3, T("Carries personal data", "Membawa data peribadi"), T("The link seems to contain an email, phone number or token.", "Pautan ini kelihatan mengandungi e-mel, nombor telefon atau token.")),
 "odd_port": (0.5, T("Unusual port", "Port luar biasa"), T("Public websites rarely use port {port}.", "Laman web awam jarang menggunakan port {port}.")),
 "apk_download": (1.6, T("Downloads an Android app", "Memuat turun aplikasi Android"), T("Installing apps from links bypasses Google Play checks.", "Memasang aplikasi daripada pautan memintas semakan Google Play.")),
 "very_long": (0.2, T("Very long address", "Alamat sangat panjang"), T("Length is used to push the real domain out of view.", "Kepanjangan digunakan untuk menyembunyikan domain sebenar.")),
 "new_domain": (1.3, T("Registered very recently", "Baru didaftarkan"), T("This domain is {days} days old. Scam sites are usually new.", "Domain ini berusia {days} hari. Laman penipuan biasanya baharu.")),
 "young_domain": (0.5, T("Registered in the last six months", "Didaftarkan dalam enam bulan lalu"), T("This domain is {days} days old.", "Domain ini berusia {days} hari.")),
 "older_domain": (0, T("Established domain", "Domain yang mantap"), T("Registered {days} days ago. Old domains can still be hacked or misused.", "Didaftarkan {days} hari lalu. Domain lama masih boleh digodam atau disalah guna.")),
 "malformed": (0.5, T("Not a valid web address", "Bukan alamat web yang sah"), T("We could not read this as a normal address.", "Kami tidak dapat membaca ini sebagai alamat biasa.")),
}
PHONE_IND = {
 "official_line": (0, T("Published official line", "Talian rasmi yang diterbitkan"), T("This is the published number for {name}. Caller ID can be faked, so hang up and dial it yourself.", "Ini nombor yang diterbitkan untuk {name}. ID pemanggil boleh dipalsukan, jadi letak telefon dan dail sendiri.")),
 "invalid_number": (0.5, T("Not a valid number", "Nombor tidak sah"), T("The length or prefix does not fit any known numbering plan.", "Panjang atau awalan tidak sepadan dengan mana-mana pelan penomboran.")),
 "foreign_number": (0.2, T("Number from outside Malaysia", "Nombor dari luar Malaysia"), T("Registered in {country}. Unexpected if the caller says they are from a Malaysian bank or agency.", "Didaftarkan di {country}. Luar jangkaan jika pemanggil mendakwa dari bank atau agensi Malaysia.")),
 "premium_rate": (0.6, T("Premium-rate number", "Nombor kadar premium"), T("Calling back may cost far more than a normal call.", "Menghubungi semula mungkin jauh lebih mahal daripada panggilan biasa.")),
 "repeated_digits": (0.2, T("Unusual repeating pattern", "Corak berulang luar biasa"), T("Spoofed numbers sometimes use repeated digits. This is weak evidence.", "Nombor palsu kadangkala menggunakan digit berulang. Ini bukti yang lemah.")),
 "unknown_number": (0, T("No record found", "Tiada rekod ditemui"), T("Not finding a number does not make it safe or unsafe. Check it on Semak Mule.", "Tidak menemui nombor tidak menjadikannya selamat atau tidak. Semak di Semak Mule.")),
}
QR_IND = {
 "qr_payment": (0, T("Payment QR code", "Kod QR pembayaran"), T("Paying here sends money to {name}. Make sure this is who you mean to pay.", "Membayar di sini menghantar wang kepada {name}. Pastikan ini penerima yang anda maksudkan.")),
 "qr_crc_bad": (1.2, T("Payment code is damaged or altered", "Kod pembayaran rosak atau diubah"), T("The built-in checksum does not match its contents.", "Semakan terbina dalam tidak sepadan dengan kandungannya.")),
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
 "block_report": T("Block the sender, then report it.", "Sekat penghantar, kemudian laporkan."),
 "ask_someone": T("Show it to someone you trust before you decide.", "Tunjukkan kepada orang yang dipercayai sebelum membuat keputusan."),
 "stay_alert": T("Nothing here stood out, but a low score is not proof of safety. If it asks for money or codes later, scan again.", "Tiada yang menonjol, tetapi skor rendah bukan bukti selamat. Jika ia meminta wang atau kod nanti, imbas semula."),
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
  dict(id="cyber999", name="Cyber999 (CyberSecurity Malaysia)", url="https://www.mycert.org.my", what=T("Report phishing sites and cyber incidents", "Laporkan laman pancingan data dan insiden siber"))])

OFFICIAL_LINES = [dict(number="997", name="National Scam Response Centre"), dict(number="999", name="Malaysia Emergency Response Services"), dict(number="+601300885465", name="BNMLINK (Bank Negara Malaysia)", alt="1300885465")]

DATA = dict(
 version="1.0.0",
 thresholds=dict(caution=25, high=50, critical=75),
 levels=dict(low=T("Low apparent risk", "Risiko ketara rendah"), caution=T("Caution", "Berhati-hati"), high=T("High risk", "Risiko tinggi"), critical=T("Critical risk", "Risiko kritikal")),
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
