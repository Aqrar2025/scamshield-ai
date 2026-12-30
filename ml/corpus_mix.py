"""Fourth batch of hand-written material (CC BY 4.0, ScamShield AI project): parts of messages, put together in many ways.

Real scams say the same few things in endless words: a reason to write, a thing to do, and some pressure. Each theme below lists
several of each, in English and Malay, and prepare_data.py combines them. Every scam theme has an honest counterpart that talks
about the same things, so the model has to learn what is asked for and not just the topic. Used for training only, never for testing.
No real person, account or number appears. Slots are the ones in corpus_templates.py.
"""
# theme: (category, {lang: (openings, requests, endings)})
SCAM = {
 "ewallet_bank": ("bank_impersonation", {
  "en": (["Your {bank} access will be limited.", "We could not confirm your e-wallet profile.", "{bank} security: a new device was added to your account.", "Your card was used at an overseas petrol station for RM{rm}.", "Your eKYC has lapsed.", "Dear valued customer, your balance is on hold for review.", "We detected login attempts from another country.", "Your savings account was chosen for a safety check."],
         ["Complete the check at {link}", "Read out the numbers our officer sends you.", "Fill in your card number and the 3 digits behind it at {link}", "Key in your username and password at {link} to keep using it.", "Approve the request that pops up in your bank app now.", "Call our centre at {phone} and have your card ready.", "Reply with your IC number and the code you receive."],
         ["Otherwise the balance is returned to the central bank.", "This must be done within {time}.", "Failing this the card is destroyed.", "", "Ignore this and we are not responsible for losses."]),
  "ms": (["Akses {bank} anda akan dihadkan.", "Kami tidak dapat mengesahkan profil e-dompet anda.", "Keselamatan {bank}: peranti baharu ditambah pada akaun anda.", "Kad anda digunakan di stesen minyak luar negara sebanyak RM{rm}.", "eKYC anda sudah tamat tempoh.", "Pelanggan dihormati, baki anda ditahan untuk semakan.", "Kami mengesan percubaan log masuk dari negara lain.", "Akaun simpanan anda dipilih untuk pemeriksaan keselamatan."],
         ["Lengkapkan semakan di {link}", "Bacakan nombor yang pegawai kami hantar.", "Isi nombor kad dan 3 digit di belakang kad di {link}", "Masukkan nama pengguna dan kata laluan di {link} untuk terus guna.", "Luluskan permintaan yang keluar dalam aplikasi bank anda sekarang.", "Hubungi pusat kami di {phone} dan sediakan kad anda.", "Balas dengan nombor IC dan kod yang diterima."],
         ["Jika tidak baki dihantar ke bank negara.", "Perlu dibuat dalam {time}.", "Kalau gagal kad akan dimusnahkan.", "", "Abaikan dan kami tidak bertanggungjawab atas kerugian."])}),
 "official_call": ("authority_impersonation", {
  "en": (["This is the narcotics department.", "Calling from {agency}, your name came up in a case.", "A parcel with illegal items was sent under your name.", "The court has issued papers against you.", "Your phone number was used to register a scam company.", "Officer {name} here, cyber crime division.", "Someone used your IC to open a company with unpaid tax."],
         ["Stay on the line while I connect you to the investigating officer.", "Do not hang up and go somewhere quiet, alone.", "Move your money to the account we give you so it can be checked.", "Pay bail of RM{bigrm} so you are not detained.", "Show us your bank balance on a video call.", "Report to us on WhatsApp every hour until the case is closed.", "Withdraw your fixed deposit and pass it to our officer."],
         ["You must not tell your family.", "If you refuse, police will come to your house today.", "This call is recorded for the court.", "", "Bail closes in {time}."]),
  "ms": (["Ini jabatan narkotik.", "Panggilan dari {agency}, nama anda muncul dalam satu kes.", "Bungkusan barang salah dihantar menggunakan nama anda.", "Mahkamah telah mengeluarkan surat terhadap anda.", "Nombor telefon anda digunakan untuk daftar syarikat scam.", "Pegawai {name} di sini, bahagian jenayah siber.", "Ada orang guna IC anda untuk buka syarikat yang berhutang cukai."],
         ["Jangan letak telefon, saya sambungkan kepada pegawai penyiasat.", "Pergi ke tempat sunyi dan jangan matikan panggilan.", "Pindahkan duit ke akaun yang kami beri untuk disemak.", "Bayar ikat jamin RM{bigrm} supaya anda tidak ditahan.", "Tunjukkan baki bank anda melalui video call.", "Lapor diri di WhatsApp setiap jam sampai kes selesai.", "Keluarkan simpanan tetap dan serahkan kepada pegawai kami."],
         ["Jangan beritahu keluarga.", "Jika enggan, polis datang ke rumah hari ini.", "Panggilan ini dirakam untuk mahkamah.", "", "Jaminan ditutup dalam {time}."])}),
 "code_favour": ("account_takeover", {
  "en": (["Hi, can you support my niece in an online vote?", "I am locked out of my account and you are my trusted contact.", "I typed your number by mistake when signing up.", "Our class group is moving to a new app.", "You were invited to a private group by {name}.", "My son is in a cute baby contest."],
         ["You will get an SMS with 6 numbers, please pass them to me.", "Enter your number on the page and tell me the digits that arrive.", "Just screenshot the SMS and send it.", "Read me the numbers when the phone calls you.", "Type the 8 letters I give you under Linked devices.", "Log in with your WhatsApp number at {link} to vote."],
         ["Quick, it ends in {time}.", "Thank you so much, I owe you.", "", "Please do not share with others."]),
  "ms": (["Hai, boleh sokong anak saudara saya dalam undian online?", "Saya terkunci dari akaun, awak kenalan dipercayai saya.", "Saya tersalah taip nombor awak masa daftar.", "Group kelas kita pindah ke aplikasi baru.", "Awak dijemput masuk group tertutup oleh {name}.", "Anak saya masuk pertandingan bayi comel."],
         ["Nanti awak dapat SMS 6 nombor, tolong bagi pada saya.", "Masukkan nombor awak di laman tu, lepas tu beritahu digit yang sampai.", "Screenshot je SMS tu dan hantar.", "Bacakan nombor bila telefon tu call awak.", "Taip 8 huruf yang saya bagi di bahagian Linked devices.", "Log masuk guna nombor WhatsApp di {link} untuk undi."],
         ["Cepat sikit, tutup dalam {time}.", "Terima kasih banyak, saya hutang budi.", "", "Jangan kongsi dengan orang lain."])}),
 "file_trap": ("malware", {
  "en": (["You are invited to our wedding.", "Your traffic summons is attached.", "Here is the photo album from last night.", "Your parcel label is ready.", "PDRM digital notice for vehicle owner.", "New price list from our shop.", "Your bank statement could not be shown in this chat."],
         ["Open the file Invitation.apk to see the card.", "Install the viewer from {link} first.", "Download e-Notice.apk and allow all permissions.", "Tap install anyway when your phone warns you.", "Turn off Play Protect, then open the file.", "Install our app from {link} and give it access to SMS."],
         ["Hope to see you there!", "Fine doubles after {time}.", "", "Use an Android phone."]),
  "ms": (["Anda dijemput ke majlis perkahwinan kami.", "Saman trafik anda dilampirkan.", "Ini album gambar malam tadi.", "Label bungkusan anda sudah siap.", "Notis digital PDRM untuk pemilik kenderaan.", "Senarai harga baru dari kedai kami.", "Penyata bank anda tidak dapat dipaparkan dalam chat ini."],
         ["Buka fail Undangan.apk untuk lihat kad.", "Pasang aplikasi pembaca dari {link} dahulu.", "Muat turun e-Notis.apk dan benarkan semua kebenaran.", "Tekan pasang juga walaupun telefon beri amaran.", "Matikan Play Protect, kemudian buka fail itu.", "Pasang aplikasi kami dari {link} dan beri akses SMS."],
         ["Jumpa di sana!", "Denda berganda selepas {time}.", "", "Guna telefon Android."])}),
 "public_money": ("aid_refund", {
  "en": (["There is an unclaimed tax refund of RM{rm} in your name.", "Your cash aid application is incomplete.", "Fuel subsidy quota will be removed for people who have not updated.", "You qualify for the new housing grant.", "Your EPF withdrawal was approved but could not be paid out.", "School aid RM{rm} is ready for collection."],
         ["Submit your bank card at {link} to receive it.", "Update your MyKad details at {link}", "Pay the RM{rm} release charge to our officer first.", "Open your banking app while our officer guides you on the phone.", "Send a photo of your IC, front and back.", "Choose your bank at {link} and log in."],
         ["Closing date is today.", "Money comes in tomorrow.", "Quota is almost used up.", ""]),
  "ms": (["Ada pulangan cukai RM{rm} atas nama anda yang belum dituntut.", "Permohonan bantuan tunai anda tidak lengkap.", "Kuota subsidi minyak akan dibuang bagi yang belum kemas kini.", "Anda layak untuk geran rumah yang baharu.", "Pengeluaran KWSP anda lulus tetapi tidak dapat dibayar.", "Bantuan sekolah RM{rm} sedia untuk dituntut."],
         ["Masukkan kad bank di {link} untuk menerimanya.", "Kemas kini maklumat MyKad di {link}", "Bayar caj pelepasan RM{rm} kepada pegawai kami dahulu.", "Buka aplikasi bank sambil pegawai kami bimbing melalui telefon.", "Hantar gambar IC depan dan belakang.", "Pilih bank anda di {link} dan log masuk."],
         ["Tarikh tutup hari ini.", "Wang masuk esok.", "Kuota hampir habis.", ""])}),
 "task_job": ("job", {
  "en": (["Hello, I got your number from a job agency.", "We are hiring people to rate restaurants on Google.", "Our company helps online shops get followers.", "Simple phone work, no boss, no office.", "You passed the trial task and earned RM15.", "Good news, your level is now VIP2."],
         ["Follow three accounts, send a screenshot and get paid the same day.", "Put in RM{rm} for the combination order and get {pct}% extra back.", "Top up the missing amount to open your earnings.", "Finish 3 prepaid orders before you can cash out.", "Our teacher in Telegram will guide you, tap {link}", "Your account shows a negative balance, add RM{bigrm} to clear it."],
         ["Many mothers and students already earn RM{rm} a day.", "Do not make mistakes or the group loses money.", "", "Only 10 places left."]),
  "ms": (["Hello, saya dapat nombor awak dari agensi kerja.", "Kami cari orang untuk beri rating restoran di Google.", "Syarikat kami bantu kedai online dapat pengikut.", "Kerja guna telefon je, tiada bos, tiada pejabat.", "Awak lulus tugasan percubaan dan dapat RM15.", "Berita baik, tahap awak kini VIP2."],
         ["Follow tiga akaun, hantar screenshot dan dapat bayaran hari sama.", "Masukkan RM{rm} untuk pesanan kombinasi dan dapat balik lebih {pct}%.", "Tambah jumlah yang kurang untuk buka pendapatan awak.", "Siapkan 3 pesanan prabayar sebelum boleh keluarkan duit.", "Cikgu kami dalam Telegram akan tunjuk cara, tekan {link}", "Akaun awak tunjuk baki negatif, tambah RM{bigrm} untuk selesaikan."],
         ["Ramai suri rumah dan pelajar dah dapat RM{rm} sehari.", "Jangan buat silap nanti satu group rugi.", "", "Tinggal 10 tempat."])}),
 "rich_quick": ("investment", {
  "en": (["A famous businessman shares his secret on video.", "Our AI robot trades gold day and night.", "Syariah approved plan with licensed company.", "My mentor gives stock tips every evening.", "Start with just RM{rm}.", "Your trading account has made RM{bigrm} profit."],
         ["Put in RM{bigrm} and take out ten times more in 3 days.", "Join the channel {link} and copy the trades.", "To take the profit out, pay {pct}% tax first.", "Capital is protected and profit is certain.", "Add more funds now to unlock the bigger plan.", "Send USDT to our wallet to begin."],
         ["Slots are closing.", "See the proof from our members.", "", "Do not wait until others are rich."]),
  "ms": (["Usahawan terkenal kongsi rahsia dalam video.", "Robot AI kami trade emas siang malam.", "Pelan patuh syariah dengan syarikat berlesen.", "Mentor saya beri tip saham setiap malam.", "Mula dengan hanya RM{rm}.", "Akaun trading anda sudah untung RM{bigrm}."],
         ["Masukkan RM{bigrm} dan keluarkan sepuluh kali ganda dalam 3 hari.", "Masuk channel {link} dan ikut trade.", "Untuk keluarkan untung, bayar cukai {pct}% dahulu.", "Modal dilindungi dan untung pasti.", "Tambah dana sekarang untuk buka pelan lebih besar.", "Hantar USDT ke dompet kami untuk mula."],
         ["Slot nak tutup.", "Tengok bukti dari ahli kami.", "", "Jangan tunggu orang lain kaya dulu."])}),
 "sell_first": ("purchase", {
  "en": (["Letting go two concert tickets.", "Used iPhone, very good condition, below market.", "Condo for rent, fully furnished, owner is abroad.", "Auction car, half the market price.", "Wholesale fruit straight from the farm.", "Cute kitten for adoption.", "Pre-order sneakers, last pair in your size."],
         ["Pay in full now and I post it today.", "Reservation money RM{rm} by tonight.", "Half now, half later, to {acc}.", "No viewing for now, pay two months and I courier the key.", "Only cover the transport RM{rm} to the runner first.", "I cannot do COD or meet up, bank in first."],
         ["Many people are asking.", "No refund ya.", "First to pay gets it.", ""]),
  "ms": (["Nak lepas dua tiket konsert.", "iPhone terpakai, keadaan cantik, bawah harga pasaran.", "Kondo untuk disewa, lengkap perabot, tuan rumah di luar negara.", "Kereta lelong, separuh harga pasaran.", "Buah borong terus dari kebun.", "Anak kucing comel untuk adoption.", "Pre-order kasut, sepasang terakhir saiz awak."],
         ["Bayar penuh sekarang, hari ini saya pos.", "Duit tempahan RM{rm} sebelum malam ini.", "Separuh sekarang, separuh nanti, ke {acc}.", "Tak boleh tengok rumah lagi, bayar dua bulan dan saya pos kunci.", "Tanggung pengangkutan RM{rm} kepada runner dahulu.", "Tak boleh COD atau jumpa, bank in dulu."],
         ["Ramai yang tanya.", "Tiada refund ya.", "Siapa bayar dulu dia dapat.", ""])}),
 "buyer_trick": ("purchase", {
  "en": (["I want to buy your table.", "My driver will pick up the item for me.", "I already paid through the courier app.", "I transferred RM{rm} too much to you.", "My company will pay you by bank link."],
         ["Please pass the extra cash to the driver first.", "Scan this QR to receive my payment.", "Enter your card at {link} so the money is released.", "Send back the difference to {acc} now, I am waiting.", "Click the link and choose your bank to accept."],
         ["Trust me, my receipt is attached.", "", "My mother is in hospital, please hurry."]),
  "ms": (["Saya nak beli meja awak.", "Pemandu saya akan ambil barang tu.", "Saya dah bayar melalui aplikasi kurier.", "Saya terlebih transfer RM{rm} kepada awak.", "Syarikat saya akan bayar melalui pautan bank."],
         ["Tolong beri duit lebih tu kepada pemandu dahulu.", "Imbas QR ini untuk terima bayaran saya.", "Masukkan kad awak di {link} supaya duit dilepaskan.", "Pulangkan bakinya ke {acc} sekarang, saya tunggu.", "Tekan pautan dan pilih bank untuk terima."],
         ["Percayalah, resit saya dilampirkan.", "", "Mak saya di hospital, tolong cepat."])}),
 "new_number": ("family", {
  "en": (["Mum, my phone fell in water so I am using a friend's number.", "Hi dad, this is my new number.", "Boss here, I am stuck in a meeting.", "Hi, guess who? We met at the reunion.", "Uncle, it is {name}, my wallet was stolen."],
         ["Can you bank in RM{rm} to my friend's account {acc}?", "Please help me pay a bill first, I return it tonight.", "Buy 5 game cards, scratch them and send me photos.", "Do not call, I cannot talk now, just transfer.", "I need RM{bigrm} before the bank closes."],
         ["Will explain later.", "Please do not tell dad.", "", "Love you."]),
  "ms": (["Mak, phone saya jatuh dalam air, ini nombor kawan.", "Ayah, ini nombor baru saya.", "Bos ni, saya tengah meeting.", "Hai, teka siapa? Kita jumpa masa reunion.", "Pakcik, ini {name}, dompet saya kena curi."],
         ["Boleh bank in RM{rm} ke akaun kawan saya {acc}?", "Tolong bayarkan bil dulu, malam ni saya pulangkan.", "Beli 5 kad game, gores dan hantar gambar.", "Jangan call, tak boleh cakap sekarang, transfer je.", "Saya perlu RM{bigrm} sebelum bank tutup."],
         ["Nanti saya explain.", "Jangan beritahu ayah.", "", "Sayang mak."])}),
 "hospital": ("school_medical", {
  "en": (["Your father collapsed at the mall.", "Teacher here, your son fell from the stairs.", "Emergency ward calling about your wife."],
         ["Pay the guarantee of RM{bigrm} so surgery can start.", "Bank in the ambulance fee to the nurse at {acc}.", "Transfer the deposit now, the doctor is waiting."],
         ["He may not make it.", "Every minute counts.", ""]),
  "ms": (["Ayah anda rebah di pasar raya.", "Cikgu di sini, anak awak jatuh tangga.", "Wad kecemasan, berkenaan isteri encik."],
         ["Bayar jaminan RM{bigrm} supaya pembedahan boleh mula.", "Bank in bayaran ambulans kepada jururawat di {acc}.", "Transfer deposit sekarang, doktor sedang menunggu."],
         ["Dia mungkin tidak sempat.", "Setiap minit penting.", ""])}),
 "love": ("romance", {
  "en": (["My dear, I sent you a box with a watch and cash from London.", "I am a surgeon with the UN in Yemen.", "Darling, my flight to KL is booked.", "I am a widow looking for an honest person.", "I feel close to you even if we never met."],
         ["Customs will call you, please pay the RM{rm} and I repay you.", "Help me hold my inheritance and keep {pct}% of it.", "I need RM{bigrm} for the leave papers so I can visit.", "Let me teach you how I trade, open an account at {link}", "Please receive a transfer for me and send it on."],
         ["Then we can marry.", "Trust me my love.", "", "Do not tell your friends, they are jealous."]),
  "ms": (["Sayang, saya hantar kotak berisi jam dan duit dari London.", "Saya doktor bedah dengan PBB di Yaman.", "Sayang, tiket saya ke KL sudah ditempah.", "Saya balu yang mencari orang jujur.", "Saya rasa dekat dengan awak walaupun tak pernah jumpa."],
         ["Kastam akan telefon, tolong bayar RM{rm} dan saya ganti nanti.", "Bantu saya pegang harta pusaka dan ambil {pct}%.", "Saya perlu RM{bigrm} untuk surat cuti supaya boleh datang.", "Biar saya ajar cara saya trade, buka akaun di {link}", "Tolong terima satu pindahan untuk saya dan hantar semula."],
         ["Lepas tu kita kahwin.", "Percayalah sayang.", "", "Jangan beritahu kawan, mereka cemburu."])}),
 "easy_loan": ("loan", {
  "en": (["Koperasi loan up to RM{bigrm} without payslip.", "Your personal loan is approved.", "Blacklisted also can apply.", "Debt settlement programme for government staff.", "Insider quota for affordable housing."],
         ["Pay the insurance RM{rm} first, funds arrive in one hour.", "Send your ATM card and PIN as a guarantee.", "Put RM{rm} to show you can repay.", "Our officer needs the stamp duty in his account {acc}.", "Give IC, payslip and online banking login."],
         ["100% pass.", "Only today.", "", "No questions asked."]),
  "ms": (["Pinjaman koperasi sehingga RM{bigrm} tanpa slip gaji.", "Pinjaman peribadi anda diluluskan.", "Senarai hitam pun boleh mohon.", "Program selesai hutang untuk kakitangan kerajaan.", "Kuota dalaman untuk rumah mampu milik."],
         ["Bayar insurans RM{rm} dahulu, dana masuk dalam sejam.", "Hantar kad ATM dan PIN sebagai cagaran.", "Masukkan RM{rm} untuk tunjuk kemampuan bayar.", "Pegawai kami perlukan duti setem dalam akaunnya {acc}.", "Beri IC, slip gaji dan login perbankan online."],
         ["Lulus 100%.", "Hari ini sahaja.", "", "Tanpa banyak soal."])}),
 "bill_fine": ("toll_bill", {
  "en": (["Your electricity meter was tampered with.", "Unpaid parking compound found for your car.", "Your toll tag has no balance.", "Your home internet bill is overdue.", "Water account in arrears."],
         ["Pay RM{rm} at {link}", "Scan the sticker QR and pay RM{rm} now.", "Settle with our supervisor's account {acc}.", "Our technician cuts the supply today unless you pay him.", "Enter your card at {link} to avoid a fine."],
         ["After {time} it becomes RM{bigrm}.", "", "Your road tax will be blocked."]),
  "ms": (["Meter elektrik anda telah diusik.", "Kompaun parkir belum dibayar untuk kereta anda.", "Tag tol anda tiada baki.", "Bil internet rumah anda tertunggak.", "Akaun air mempunyai tunggakan."],
         ["Bayar RM{rm} di {link}", "Imbas QR pada pelekat dan bayar RM{rm} sekarang.", "Selesaikan ke akaun penyelia kami {acc}.", "Juruteknik kami potong bekalan hari ini kecuali anda bayar dia.", "Masukkan kad di {link} untuk elak denda."],
         ["Selepas {time} ia menjadi RM{bigrm}.", "", "Cukai jalan anda akan disekat."])}),
 "lucky": ("prize", {
  "en": (["You were picked in our anniversary draw.", "Mystery box for loyal {shop} shoppers.", "One year of free petrol is yours.", "Congratulations, your number won a car.", "Your survey answers won a phone."],
         ["Send your IC photo to claim it.", "Pay postage RM{rm} by card at {link}", "Pay the tax of RM{rm} before we deliver.", "Share this with 10 friends, then open {link}", "Give your bank account and the code we text you."],
         ["Unclaimed prizes go to someone else in {time}.", "", "Keep this private until collection."]),
  "ms": (["Anda dipilih dalam cabutan ulang tahun kami.", "Kotak misteri untuk pelanggan setia {shop}.", "Minyak percuma setahun milik anda.", "Tahniah, nombor anda menang kereta.", "Jawapan tinjauan anda menang telefon."],
         ["Hantar gambar IC untuk tuntut.", "Bayar pos RM{rm} dengan kad di {link}", "Bayar cukai RM{rm} sebelum kami hantar.", "Kongsi dengan 10 kawan, kemudian buka {link}", "Beri akaun bank dan kod yang kami SMS."],
         ["Hadiah tidak dituntut diberi kepada orang lain dalam {time}.", "", "Rahsiakan sehingga ambil hadiah."])}),
 "blackmail": ("extortion", {
  "en": (["I saw what you did on camera.", "I have your private pictures.", "Your browsing was recorded.", "You borrowed from us and did not pay."],
         ["Send {pct}00 USDT or everyone in your phone gets it.", "Pay RM{bigrm} in bitcoin and I delete it.", "Pay within {time} or we visit your parents.", "Bank in RM{rm} now or your photo goes viral."],
         ["Do not go to the police.", "The clock starts now.", ""]),
  "ms": (["Saya nampak apa awak buat depan kamera.", "Saya ada gambar peribadi awak.", "Aktiviti online awak telah dirakam.", "Awak pinjam dengan kami dan tak bayar."],
         ["Hantar {pct}00 USDT atau semua orang dalam telefon awak dapat.", "Bayar RM{bigrm} dengan bitcoin dan saya padam.", "Bayar dalam {time} atau kami datang rumah mak ayah awak.", "Bank in RM{rm} sekarang atau gambar awak viral."],
         ["Jangan pergi balai polis.", "Masa bermula sekarang.", ""])}),
 "win_back": ("recovery", {
  "en": (["The scam centre found your lost money.", "Lawyer firm for scam victims.", "The bank set up a fund for victims of the data leak.", "We hacked the scammer's wallet and see your name."],
         ["Pay {pct}% first and it will be released.", "Tell us your last transactions and card expiry date.", "Our fee is RM{rm} before we start.", "Fill in your banking details at {link} to get the refund."],
         ["100% recovery.", "", "Do not talk to the police, it slows the case."]),
  "ms": (["Pusat scam telah jumpa duit anda yang hilang.", "Firma guaman untuk mangsa scam.", "Bank sediakan dana untuk mangsa kebocoran data.", "Kami godam dompet scammer dan nampak nama anda."],
         ["Bayar {pct}% dahulu dan ia akan dilepaskan.", "Beritahu transaksi terakhir dan tarikh luput kad anda.", "Yuran kami RM{rm} sebelum mula.", "Isi butiran bank di {link} untuk dapat bayaran balik."],
         ["Dijamin dapat balik.", "", "Jangan cakap dengan polis, kes jadi lambat."])}),
 "rent_account": ("mule", {
  "en": (["Need side income?", "Our company needs local bank accounts.", "Students can earn from an unused account."],
         ["Rent us your account for RM{rm} a month.", "Receive the money and send it on, keep {pct}%.", "Open a new account, then pass us the card and login."],
         ["Safe and legal.", "", "Paid in cash weekly."]),
  "ms": (["Nak duit poket lebih?", "Syarikat kami perlukan akaun bank tempatan.", "Pelajar boleh dapat duit dari akaun yang tak guna."],
         ["Sewakan akaun kepada kami RM{rm} sebulan.", "Terima duit dan hantar semula, simpan {pct}%.", "Buka akaun baru, lepas tu serah kad dan login kepada kami."],
         ["Selamat dan sah.", "", "Dibayar tunai setiap minggu."])}),
 "parcel": ("delivery", {
  "en": (["Your parcel {trk} is stuck at the hub.", "Courier could not find your house.", "Customs is holding your package from China.", "Rider is outside with your order."],
         ["Pay the RM2.90 storage fee at {link}", "Correct your address at {link} and confirm with your card.", "Pay duty of RM{rm} to our agent.", "Install the courier app from {link} to track it."],
         ["It goes back in {time}.", "", "Or it will be destroyed."]),
  "ms": (["Bungkusan {trk} anda tersangkut di hab.", "Kurier tidak jumpa rumah anda.", "Kastam menahan barang anda dari China.", "Rider di luar dengan pesanan anda."],
         ["Bayar yuran simpanan RM2.90 di {link}", "Betulkan alamat di {link} dan sahkan dengan kad.", "Bayar duti RM{rm} kepada ejen kami.", "Pasang aplikasi kurier dari {link} untuk jejak."],
         ["Ia dipulangkan dalam {time}.", "", "Atau ia akan dimusnahkan."])}),
}
# The same subjects in honest messages.
HAM = {
 "bank": {
  "en": (["{bank}: RM{rm} was spent with your card ending 2210.", "{bank}: your statement is ready.", "You added a new phone to your {bank} app.", "Your e-wallet check is complete.", "{bank} will be under maintenance on {day}, 1am to 4am.", "The bank sent me a new card."],
         ["If this was not you, call the number behind your card.", "Open the app yourself to view it.", "We never ask for your password or TAC.", "No action is needed.", "You can switch the card off in the app.", "I activated it at the ATM."],
         ["", "Thank you.", "Reach the National Scam Response Centre at 997 if you shared a code."]),
  "ms": (["{bank}: RM{rm} dibelanjakan dengan kad berakhir 2210.", "{bank}: penyata anda sudah sedia.", "Anda menambah telefon baharu pada aplikasi {bank}.", "Semakan e-dompet anda selesai.", "{bank} diselenggara pada {day}, 1 pagi hingga 4 pagi.", "Bank dah hantar kad baru saya."],
         ["Jika bukan anda, hubungi nombor di belakang kad.", "Buka aplikasi sendiri untuk melihatnya.", "Kami tidak pernah meminta kata laluan atau TAC.", "Tiada tindakan diperlukan.", "Anda boleh matikan kad dalam aplikasi.", "Saya dah aktifkan di ATM."],
         ["", "Terima kasih.", "Hubungi NSRC di 997 jika anda terkongsi kod."])},
 "officials": {
  "en": (["The police station in our area is holding an open day.", "Inspector {name} gave a talk at school about scams.", "{agency} extended the filing date.", "The court moved the hearing to {day}.", "I got a real summons for speeding.", "Immigration says passports take two hours."],
         ["Come and bring the kids.", "He said to hang up when someone asks you to move money.", "Check it on the official portal.", "Our lawyer says we need not attend.", "I will pay it at the counter.", "Bring the old one and your IC."],
         ["", "See you there.", "Tell mum as well."]),
  "ms": (["Balai polis kawasan kita buat hari terbuka.", "Inspektor {name} beri ceramah scam di sekolah.", "{agency} lanjutkan tarikh hantar borang.", "Mahkamah tangguh perbicaraan ke {day}.", "Saya kena saman betul sebab laju.", "Imigresen kata pasport ambil masa dua jam."],
         ["Jom datang bawa anak-anak.", "Dia kata letak telefon kalau ada yang suruh pindah duit.", "Semak di portal rasmi.", "Peguam kata kita tak perlu hadir.", "Saya bayar di kaunter nanti.", "Bawa yang lama dan IC."],
         ["", "Jumpa di sana.", "Beritahu mak juga."])},
 "friends": {
  "en": (["My niece came second in the drawing contest.", "Your code for the laundry machine is {otp}.", "{name} added you to the class group.", "I am locked out of the house.", "We are voting for the trip on {day}."],
         ["I will send you her picture later.", "Reply 1 for beach and 2 for hills.", "Do you have the spare key?", "Say hi to everyone there.", "Can you come and support her?"],
         ["Haha.", "", "Thanks ya."]),
  "ms": (["Anak saudara saya dapat nombor dua pertandingan melukis.", "Kod mesin dobi awak {otp}.", "{name} masukkan awak dalam group kelas.", "Saya terkunci di luar rumah.", "Kita undi tempat percutian pada {day}."],
         ["Nanti saya hantar gambar dia.", "Balas 1 untuk pantai, 2 untuk bukit.", "Awak ada kunci pendua?", "Cakap hai kat semua orang.", "Boleh datang sokong dia?"],
         ["Haha.", "", "Terima kasih ya."])},
 "invites": {
  "en": (["You are invited to our wedding on {day}.", "Doa selamat at our house this {day}.", "Birthday party for {name}, 3pm.", "Here are the photos from the trip."],
         ["Lunch is from 11 to 4 at the community hall.", "Please tell us how many are coming.", "I put them in our shared album.", "Bring your appetite, no gifts."],
         ["", "See you!", "Parking behind the surau."]),
  "ms": (["Anda dijemput ke majlis perkahwinan kami pada {day}.", "Doa selamat di rumah kami {day} ini.", "Majlis hari jadi {name}, 3 petang.", "Ini gambar-gambar percutian hari tu."],
         ["Jamuan 11 pagi hingga 4 petang di dewan orang ramai.", "Tolong beritahu berapa orang yang datang.", "Saya letak dalam album kita.", "Datang makan je, tak payah hadiah."],
         ["", "Jumpa nanti!", "Parkir di belakang surau."])},
 "aid": {
  "en": (["My tax refund of RM{rm} came in this morning.", "Cash aid is being paid in stages this week.", "Your EPF statement is ready.", "Show your MyKad at the pump for the fuel price.", "School aid will be given out at the hall."],
         ["Did you get yours?", "Log in on the official site yourself to check.", "No registration or fee is needed.", "Bring your child's school card.", "Open the app as usual."],
         ["", "Thank you.", "The counter opens at 8."]),
  "ms": (["Pulangan cukai saya RM{rm} masuk pagi tadi.", "Bantuan tunai dibayar berperingkat minggu ini.", "Penyata KWSP anda sudah sedia.", "Tunjuk MyKad di pam untuk harga subsidi.", "Bantuan sekolah diberi di dewan nanti."],
         ["Awak dah dapat?", "Log masuk sendiri di laman rasmi untuk semak.", "Tiada pendaftaran atau bayaran diperlukan.", "Bawa kad sekolah anak.", "Buka aplikasi seperti biasa."],
         ["", "Terima kasih.", "Kaunter buka pukul 8."])},
 "work": {
  "en": (["Your interview is on {day} at our office.", "Payroll will be in by {day}.", "Can you finish the report today?", "We need one more part-time cashier.", "I passed probation!", "HR here, your leave is approved."],
         ["Please bring your certificates.", "The pay is RM10 an hour with EPF.", "Send it before 5pm.", "Ask your friend to come for a walk-in interview.", "Dinner is on me.", "Check the staff portal."],
         ["", "Thanks.", "No payment is ever needed to join us."]),
  "ms": (["Temuduga anda pada {day} di pejabat kami.", "Gaji masuk sebelum {day}.", "Boleh siapkan laporan hari ini?", "Kami perlukan seorang lagi juruwang sambilan.", "Saya lulus tempoh percubaan!", "HR di sini, cuti anda diluluskan."],
         ["Sila bawa sijil.", "Gaji RM10 sejam dengan KWSP.", "Hantar sebelum pukul 5.", "Ajak kawan datang temuduga terbuka.", "Saya belanja makan malam.", "Semak di portal staf."],
         ["", "Terima kasih.", "Tiada bayaran untuk menyertai kami."])},
 "money_talk": {
  "en": (["ASB dividend is out.", "The ustaz said to learn before we invest.", "Gold price went up again.", "Police said the minister's investment video is fake.", "My fixed deposit matures on {day}."],
         ["Shall we keep it there?", "Check the company with the Securities Commission first.", "I will renew it at the counter.", "Do not follow people blindly.", "Better pay off the car loan."],
         ["", "What do you think?", "Let us talk tonight."]),
  "ms": (["Dividen ASB dah keluar.", "Ustaz kata belajar dulu sebelum labur.", "Harga emas naik lagi.", "Polis kata video menteri pasal pelaburan tu palsu.", "Simpanan tetap saya matang pada {day}."],
         ["Kita biar je kat situ?", "Semak syarikat dengan Suruhanjaya Sekuriti dulu.", "Saya sambung di kaunter nanti.", "Jangan ikut orang membabi buta.", "Baik habiskan hutang kereta."],
         ["", "Macam mana?", "Malam ni kita bincang."])},
 "buy_sell": {
  "en": (["I looked at the iPhone, it is in good condition.", "Got the concert tickets from the official site.", "The agent said we can view the condo on {day}.", "The car passed inspection.", "Fresh durian just came in, RM{rm} for a basket.", "I transferred RM{rm} for the table."],
         ["Meet at the shop, test it, then pay.", "Yours is in my app.", "No payment until we sign the agreement.", "We pay after the name transfer at JPJ.", "Come to the stall and choose yourself.", "Please check, the driver comes at 5."],
         ["", "Ok?", "Thanks."]),
  "ms": (["Saya dah tengok iPhone tu, keadaan elok.", "Dah dapat tiket konsert dari laman rasmi.", "Ejen kata kita boleh tengok kondo pada {day}.", "Kereta tu lulus pemeriksaan.", "Durian baru sampai, RM{rm} sebakul.", "Saya dah transfer RM{rm} untuk meja tu."],
         ["Jumpa di kedai, test dulu baru bayar.", "Tiket awak ada dalam app saya.", "Tak payah bayar apa-apa sampai tandatangan perjanjian.", "Kita bayar lepas tukar nama di JPJ.", "Datang gerai dan pilih sendiri.", "Tolong semak, pemandu datang pukul 5."],
         ["", "Boleh?", "Terima kasih."])},
 "home": {
  "en": (["Mum, I will be late, football practice.", "Dad's clinic check-up is on {day}.", "My phone fell but it still works.", "Your son did well in the sports day.", "I landed at Heathrow.", "Grandma is out of hospital."],
         ["Eat first, do not wait.", "Bring the medicine list.", "I will send it for repair tomorrow.", "Parents can collect the photos at the office.", "I bought gifts and will carry them home.", "She wants to see everyone."],
         ["", "Love you.", "Ok bye."]),
  "ms": (["Mak, saya balik lewat, ada latihan bola.", "Ayah ada temujanji klinik pada {day}.", "Telefon saya jatuh tapi masih boleh guna.", "Anak encik bagus masa hari sukan.", "Saya dah sampai Heathrow.", "Nenek dah keluar hospital."],
         ["Makan dulu, tak payah tunggu.", "Bawa senarai ubat.", "Esok saya hantar baiki.", "Ibu bapa boleh ambil gambar di pejabat.", "Saya dah beli hadiah dan bawa balik sendiri.", "Dia nak jumpa semua orang."],
         ["", "Sayang mak.", "Ok bye."])},
 "bills": {
  "en": (["TNB: planned maintenance in your area on {day}.", "Your water bill for this month is RM{rm}.", "The council put up new parking signs.", "Did you top up the toll card?", "Internet will be down for an hour tonight."],
         ["Power will be off from 9am to 1pm.", "Pay in the app or at any counter by the due date.", "Pay with the parking app from 8am.", "It had only RM2 this morning.", "Sorry for the trouble."],
         ["", "Thank you.", "Please save your work."]),
  "ms": (["TNB: penyelenggaraan berjadual di kawasan anda pada {day}.", "Bil air bulan ini RM{rm}.", "Majlis dah pasang papan tanda parkir baru.", "Dah tambah nilai kad tol?", "Internet terputus sejam malam ini."],
         ["Bekalan terputus 9 pagi hingga 1 petang.", "Bayar dalam aplikasi atau mana-mana kaunter sebelum tarikh akhir.", "Bayar guna aplikasi parkir mulai 8 pagi.", "Pagi tadi tinggal RM2.", "Maaf atas kesulitan."],
         ["", "Terima kasih.", "Sila simpan kerja anda."])},
 "news": {
  "en": (["Bank Negara kept the interest rate unchanged.", "The ministry announced new help for small businesses.", "Heavy rain closed two roads in the north.", "The ringgit is stronger this week.", "Police arrested four men for running a call centre scam.", "The state will build more affordable homes.", "Petrol price stays the same."],
         ["Our housing loan stays as it is.", "Details will come in the budget speech.", "The minister said the work starts next year.", "Drivers should use the old road.", "They will be charged in court.", "Prices of goods may go down a little."],
         ["", "Read more in the paper tomorrow.", "I heard it on the radio."]),
  "ms": (["Bank Negara mengekalkan kadar faedah.", "Kementerian mengumumkan bantuan baharu untuk peniaga kecil.", "Hujan lebat menyebabkan dua jalan ditutup di utara.", "Nilai ringgit lebih kukuh minggu ini.", "Polis menahan empat lelaki kerana mengendalikan pusat panggilan scam.", "Kerajaan negeri akan membina lebih banyak rumah mampu milik.", "Harga petrol kekal sama."],
         ["Ansuran rumah kita tak berubah.", "Butiran akan diumumkan dalam pembentangan belanjawan.", "Menteri berkata kerja bermula tahun depan.", "Pemandu dinasihatkan menggunakan jalan lama.", "Mereka akan didakwa di mahkamah.", "Harga barang mungkin turun sedikit."],
         ["", "Baca lagi dalam akhbar esok.", "Saya dengar di radio."])},
 "service": {
  "en": (["Your order was cancelled as you asked.", "The seller sent your item back because nobody was home.", "Ward 5 needs a nurse now.", "School trip on {day}, please give RM{rm} to the class teacher.", "Your booking is confirmed.", "The clinic moved your appointment."],
         ["The refund goes back the way you paid, in five days.", "The seller will write to you inside the app.", "Please call the ward desk.", "Pack a hat and a bottle of water.", "Show this message at the counter.", "Ask at reception if the time does not suit you."],
         ["", "Sorry for the trouble.", "Thank you."]),
  "ms": (["Pesanan anda dibatalkan seperti yang diminta.", "Penjual menerima semula barang kerana tiada orang di rumah.", "Wad 5 perlukan jururawat sekarang.", "Lawatan sekolah pada {day}, sila beri RM{rm} kepada guru kelas.", "Tempahan anda disahkan.", "Klinik menukar tarikh temujanji anda."],
         ["Bayaran balik masuk ikut cara anda membayar, dalam lima hari.", "Penjual akan menulis kepada anda dalam aplikasi.", "Sila hubungi kaunter wad.", "Bawa topi dan sebotol air.", "Tunjukkan mesej ini di kaunter.", "Tanya di kaunter jika masa tidak sesuai."],
         ["", "Maaf atas kesulitan.", "Terima kasih."])},
 "parcels": {
  "en": (["Your {shop} order {trk} was delivered.", "Rider is on the way with your lunch.", "Your parcel is at the guardhouse.", "Please collect your parcel at the post office."],
         ["Rate it in the app.", "Please be ready with RM{rm} cash as you ordered.", "Tell the guard your unit number.", "Bring your IC and the slip."],
         ["", "Thank you.", "Office hours only."]),
  "ms": (["Pesanan {shop} {trk} anda telah dihantar.", "Rider dalam perjalanan dengan makan tengah hari anda.", "Bungkusan anda di pondok pengawal.", "Sila ambil bungkusan di pejabat pos."],
         ["Beri penilaian dalam aplikasi.", "Sediakan RM{rm} tunai seperti yang anda pesan.", "Beritahu pengawal nombor unit.", "Bawa IC dan slip."],
         ["", "Terima kasih.", "Waktu pejabat sahaja."])},
}


def build(rng, fill, noise, scams=26, honest=34, source=None):
    """About the same number of messages for every theme and language. Some have only one part, as real messages often do."""
    rows = []
    def mix(parts, n):
        a, b, c = parts; out = set()
        for _ in range(n * 6):
            if len(out) >= n: break
            k = rng.random(); x, y, z = rng.choice(a), rng.choice(b), rng.choice(c)
            out.add(" ".join(p for p in ((x, y, z) if k < .55 else (x, y) if k < .8 else (y, x) if k < .9 else (y, z)) if p))
        return sorted(out)
    for y, src, n in ((1, source.SCAM if source else SCAM, scams), (0, source.HAM if source else HAM, honest)):
        for theme, v in src.items():
            cat, langs = v if y else ("none", v)
            for lang, parts in langs.items():
                rows += [dict(text=noise(fill(t, lang, rng), lang, rng), label=y, lang=lang, category=cat, source="authored", group=f"M:{theme}", split="train") for t in mix(parts, n)]
    return rows
