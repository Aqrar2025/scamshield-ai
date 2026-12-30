"""Sixth batch (CC BY 4.0, ScamShield AI project), written on 30 December 2026.

Earlier batches held ten times as many scams with a link as honest messages with one, so the models learned that a link is a scam. Here
the same plain sentences come with ordinary addresses and with false ones: the words alone must not decide, the address must. The rest
are short requests for a code, and the honest notices that look most like scams: card use, shop offers, money between family.
CALIB is never used to teach a language model. It only helps to weigh the parts of the engine against each other. The locked challenge
files were not opened to write any of this.
"""
SLOTS = {
 "good": ["https://www.youtube.com/watch?v=a8Kx2mQ", "https://youtu.be/Zk3pLq9", "https://www.bernama.com/en/news.php?id=2388", "https://www.astroawani.com/berita-malaysia/banjir", "https://www.malaysiakini.com/news/7412", "https://www.hmetro.com.my/mutakhir/2026/12", "https://www.nst.com.my/news/nation", "https://drive.google.com/file/d/1Qw8", "https://forms.gle/Tk29", "https://us02web.zoom.us/j/8842", "https://teams.microsoft.com/l/meetup-join/19", "https://maps.google.com/?q=3.14,101.69", "https://waze.com/ul/hw283", "https://open.spotify.com/playlist/37i9", "https://www.instagram.com/p/Cx82/", "https://www.tiktok.com/@resipi/video/72", "https://en.wikipedia.org/wiki/Penang", "https://ms.wikipedia.org/wiki/Melaka", "https://www.um.edu.my/admission", "https://www.moe.gov.my/pengumuman", "https://www.met.gov.my/forecast", "https://github.com/python/cpython", "https://www.canva.com/design/DAF9", "https://www.airasia.com/en/gb", "https://www.myrapid.com.my/journey", "https://www.ikea.com/my/en/p/billy", "https://www.mydin.com.my/promosi", "https://kahoot.it", "https://www.booking.com/hotel/my/langkawi.html", "https://shopee.com.my/product/12/88", "facebook.com/events/3391", "ktmb.com.my/jadual", "https://www.moh.gov.my/klinik", "https://x.com/i/status/18", "https://padlet.com/kelas5", "https://www.golfkl.com.my/tempahan", "https://kedaibungarose.com.my/katalog", "https://notion.so/minutes-88", "https://www.tealive.com.my/menu", "https://maybank2u.com.my"],
 "merchant": ["Lotus's", "Mr DIY", "Shell", "KFC", "Guardian", "TGV", "Family Mart", "Kedai Runcit Ali", "GSC", "99 Speedmart", "Popular", "Giant"],
 "small": ["8.90", "12", "23.50", "35", "64.20", "5", "18", "110.00", "249.90", "76.35"],
}
_NEUTRAL = {
  "en": (["Have a look at this.", "This is the page I told you about.", "Read this when you are free.", "Look what I found!", "For tonight:", "Here you go", "The one from yesterday", "Is this the right page?", "FYI", "Everyone please see this.", "Haha this is so funny", "The details are here."],
         ["{A}", "Link: {A}", "{A} what do you think?", "It is here {A}"], ["", "", "Tell me later.", "See you."]),
  "ms": (["Cuba tengok ni.", "Ini laman yang saya cerita tadi.", "Baca ni bila senang.", "Tengok apa saya jumpa!", "Untuk malam ni:", "Nah", "Yang semalam tu", "Betul ke laman ni?", "Untuk makluman", "Semua sila lihat ini.", "Haha kelakar betul", "Butiran ada di sini."],
         ["{A}", "Pautan: {A}", "{A} apa pendapat awak?", "Ada di sini {A}"], ["", "", "Nanti bagitahu saya.", "Jumpa nanti."])}
def _with(slot): return {l: (a, [x.replace("{A}", slot) for x in b], c) for l, (a, b, c) in _NEUTRAL.items()}

SCAM = {
 "plain_words_false_address": ("phishing", _with("{link}")),
 "code_please": ("account_takeover", {
  "en": (["", "Hey,", "Sorry,", "Quick favour,", "Dear customer,", "Hi dear,"],
         ["what is the code on your phone now?", "a code went to your number by accident, can I have it?", "tell me the 6 numbers from the SMS.", "pass me the OTP you just got.", "read the verification number to me.", "I need the login code that came to you.", "screenshot the code and send it here.", "our officer needs your TAC to stop the payment.", "reply with the one-time password to confirm."],
         ["", "", "It is only for me to log in.", "Fast please."]),
  "ms": (["", "Hai,", "Maaf,", "Tolong sekejap,", "Pelanggan dihormati,", "Awak,"],
         ["apa kod yang masuk telefon awak sekarang?", "ada kod tersalah hantar ke nombor awak, boleh beri pada saya?", "beritahu 6 nombor dalam SMS itu.", "hantar OTP yang baru awak dapat.", "bacakan nombor pengesahan pada saya.", "saya perlukan kod log masuk yang sampai pada awak.", "screenshot kod tu hantar sini.", "pegawai kami perlukan TAC anda untuk hentikan bayaran.", "balas dengan kata laluan sekali guna untuk sahkan."],
         ["", "", "Untuk saya log masuk je.", "Cepat sikit ya."])}),
 "met_before": ("romance", {
  "en": (["Hi {name}? It's {name}.", "Hello! {name} gave me your contact.", "Hi, we sat together on the flight to Langkawi.", "Good afternoon, is this the {name} I met at the wedding?", "Oops, I think I texted the wrong person.", "Are you still teaching yoga? I am {name}."],
         ["You left such a good impression on me.", "I lost my old phone and only have this number.", "Anyway, may I know your name?", "You have a kind face in your profile picture.", "I just moved back from Hong Kong, how have you been?", "Since we are already talking, let us be friends."], ["", "", "How is your day?"]),
  "ms": (["Hai {name}? Ini {name}.", "Helo! {name} bagi nombor awak pada saya.", "Hai, kita duduk sebelah dalam kapal terbang ke Langkawi.", "Selamat petang, ini {name} yang saya jumpa di majlis kahwin tu ke?", "Alamak, rasanya saya tersalah hantar mesej.", "Awak masih mengajar yoga? Saya {name}."],
         ["Awak buat saya sangat tertarik.", "Telefon lama saya hilang, tinggal nombor ni saja.", "Apa-apa pun, boleh saya tahu nama awak?", "Muka awak nampak baik dalam gambar profil.", "Saya baru balik dari Hong Kong, apa khabar?", "Alang-alang dah berbual, jom kita berkawan."], ["", "", "Macam mana hari awak?"])}),
}
HAM = {
 "plain_words_true_address": _with("{good}"),
 "shared_page": {
  "en": (["Meeting at 3pm, join here", "The class notes are on", "Location for dinner", "Our school announcement:", "Recipe for the curry", "Song of the day", "Today's news:", "Tickets are on sale at", "Fill in your T-shirt size", "Photos from the camp"], ["{good}", ": {good}", "{good} thanks"], ["", "Please be on time.", "Bring water."]),
  "ms": (["Mesyuarat pukul 3, masuk di sini", "Nota kelas ada di", "Lokasi makan malam", "Pengumuman sekolah kita:", "Resipi kari tu", "Lagu hari ini", "Berita hari ini:", "Tiket sudah dijual di", "Isi saiz baju awak", "Gambar masa kem"], ["{good}", ": {good}", "{good} terima kasih"], ["", "Datang awal ya.", "Bawa air."])},
 "only_address": {"en": (["{good}"], [""], [""]), "ms": (["{good}"], ["", "ni", "jom"], ["", "nanti"])},
 "card_used": {
  "en": (["{bank}: RM{small} at {merchant} on your card ending 8821.", "{bank}: You spent RM{small} at {merchant}.", "{bank}: Cash withdrawal RM{small}00 at ATM on {day}.", "{bank}: RM{small} received from {name}.", "{bank}: DuitNow transfer of RM{small} to {name} was successful."],
         ["", "If this was not you, call the number behind your card.", "Not you? Call {bank} on 1300-88-6688.", "Check your app for details."], ["", "Ref 20391."]),
  "ms": (["{bank}: RM{small} di {merchant} dengan kad berakhir 8821.", "{bank}: Anda berbelanja RM{small} di {merchant}.", "{bank}: Pengeluaran tunai RM{small}00 di ATM pada {day}.", "{bank}: RM{small} diterima daripada {name}.", "{bank}: Pindahan DuitNow RM{small} kepada {name} berjaya."],
         ["", "Jika bukan anda, hubungi nombor di belakang kad.", "Bukan anda? Hubungi {bank} di 1300-88-6688.", "Semak aplikasi untuk butiran."], ["", "Ruj 20391."])},
 "shop_offer": {
  "en": (["{merchant}: buy 2 free 1 on all drinks", "Weekend sale at {merchant}, up to 40% off", "{merchant} members get double points", "New menu at {merchant} from RM{small}", "Free gift with every purchase above RM{small} at {merchant}", "Second pair half price at {merchant}"],
         ["today only.", "until {day}.", "at all branches.", "while stocks last.", "in store and in our app."], ["", "Terms apply.", "Reply STOP to stop messages."]),
  "ms": (["{merchant}: beli 2 percuma 1 semua minuman", "Jualan hujung minggu di {merchant}, diskaun hingga 40%", "Ahli {merchant} dapat mata berganda", "Menu baharu di {merchant} dari RM{small}", "Hadiah percuma setiap pembelian melebihi RM{small} di {merchant}", "Pasang kedua separuh harga di {merchant}"],
         ["hari ini sahaja.", "sehingga {day}.", "di semua cawangan.", "sementara stok masih ada.", "di kedai dan dalam aplikasi kami."], ["", "Tertakluk pada syarat.", "Balas STOP untuk berhenti."])},
 "money_between_people": {
  "en": (["Lunch was RM{small} each.", "I paid for the movie, your share is RM{small}.", "Can you help me pay the water bill RM{small}?", "I sent you RM{small} for the groceries.", "Mum, tuition fee is RM{small} this month.", "Rent is due on {day}."], ["Same account as last time.", "Pay me when we meet.", "No hurry.", "You can DuitNow me later.", "Thank you ya."], ["", "See you at home."]),
  "ms": (["Makan tadi RM{small} seorang.", "Saya dah bayar wayang, bahagian awak RM{small}.", "Boleh tolong bayar bil air RM{small}?", "Saya dah hantar RM{small} untuk barang dapur.", "Mak, yuran tuisyen bulan ni RM{small}.", "Sewa kena bayar sebelum {day}."], ["Akaun sama macam selalu.", "Bayar masa jumpa nanti pun boleh.", "Tak payah tergesa-gesa.", "Nanti DuitNow je pada saya.", "Terima kasih ya."], ["", "Jumpa di rumah."])},
 "code_notice": {
  "en": (["Your code is 604418.", "{bank}: OTP 771203 for RM{small} at {merchant}.", "118204 is your login code.", "Use 339021 to sign in to your email."], ["Do not give it to anyone.", "We will never ask for this code.", "It expires in 5 minutes.", "If you did not ask for this, ignore it."], [""]),
  "ms": (["Kod anda ialah 604418.", "{bank}: OTP 771203 untuk RM{small} di {merchant}.", "118204 ialah kod log masuk anda.", "Guna 339021 untuk masuk ke e-mel anda."], ["Jangan beri kepada sesiapa.", "Kami tidak akan meminta kod ini.", "Tamat dalam 5 minit.", "Jika anda tidak memintanya, abaikan."], [""])},
}
# For the weights only: other sentences, other addresses.
_T = ["Hey, check this", "Please see {}", "Can you open {} for me?", "{}", "I saw this today: {}", "Boleh buka {} tak?", "Ini dia {}", "Sila rujuk {}", "Kawan saya hantar {}", "Update: {}"]
_GOOD = ["https://www.freemalaysiatoday.com/category/nation", "https://www.sinarharian.com.my/edisi", "https://vimeo.com/883", "https://meet.google.com/xqd-kjwe-ops", "https://docs.google.com/document/d/9z", "https://www.usm.my/kemasukan", "https://www.kkmart.com.my/cawangan", "https://soundcloud.com/lagu", "https://www.dbkl.gov.my/taman", "https://medium.com/@guru/petua", "https://www.agoda.com/kota-bharu", "https://www.mrdiy.com/produk"]
_BAD = ["http://maybank2u-sahkan.xyz", "https://cimb-clicks-update.top/login", "http://pos-laju-bayar.icu", "http://bit.ly/3kXz9", "https://lhdn-bayaran-balik.online", "http://shopee-hadiah88.click/menang", "https://tng-ewallet-verify.site", "http://gambar-kita.vip/foto.apk", "www.netflix-billing-my.shop", "http://192.168.10.4/bank", "https://whatsapp-undi.club", "https://bsn-sspn-semak.cc"]
_MORE = [(1, "What code did they send you?"), (1, "Give me that OTP"), (1, "Kod tu apa? Bagi sini"), (1, "TAC dah sampai? Baca pada saya"), (1, "The bank needs your PIN to cancel it"), (1, "Pay RM10 customs fee now or the parcel goes back"), (1, "Transfer dulu RM200, esok saya bayar balik. Ini nombor baru saya"), (1, "You won RM5,000. Pay RM100 tax first"), (1, "Work from home RM400 a day, message me on Telegram"), (1, "Double your money in 2 hours, limited seats"),
         (0, "Code 220194. Never share it."), (0, "Kod 220194. Jangan kongsi."), (0, "RM15.60 paid at Zus with your debit card"), (0, "Bayaran RM80 kepada Syarikat Air berjaya"), (0, "Beg sekolah diskaun 30% minggu ini"), (0, "I owe you RM12 for the drinks"), (0, "Dah bank in duit sewa ya"), (0, "Is this Mrs Lee? Your cake is ready"), (0, "Encik Kumar, kereta dah siap servis"), (0, "Parcel at the guard house, unit 12-3")]
CALIB = [(0, t.format(u) if "{}" in t else f"{t} {u}") for t in _T for u in _GOOD] + [(1, t.format(u) if "{}" in t else f"{t} {u}") for t in _T for u in _BAD] + _MORE * 3
