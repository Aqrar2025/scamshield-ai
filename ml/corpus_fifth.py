"""Fifth batch (CC BY 4.0, ScamShield AI project), written on 30 December 2026 after a reviewer tried the app by hand.

Same shape as corpus_mix.py: openings, requests and endings that prepare_data.py combines, for training only. It covers what the
reviewer found missing: strangers who act like old friends, honest courier and bill notices that link to the real address, and people
who recommend an app. The rest are kinds of scam that no earlier batch had. The locked challenge files were not opened to write it.
"""
SCAM = {
 "friendly_stranger": ("romance", {
  "en": (["Hi, is this Dr {name}? I'm {name}.", "Hello, are you {name} from the badminton group?", "Hi {name}, it's {name}, we met at the seminar in Penang.", "Is this Coach {name}? My assistant gave me this number.", "Hey, long time no see! Do you still remember me?", "Oh, so this is not the tailor? I must have saved the wrong number.", "Good evening, I found your number in my old contacts but I forgot who you are.", "Hi, are you the lady selling the horse riding lessons?"],
         ["Sorry to bother you, but you seem polite. Shall we be friends?", "I am in Kuala Lumpur for business this month and know nobody here.", "Maybe it is fate that we met like this.", "What do you do? I run a beauty company in Singapore.", "Where are you from? I like making new friends.", "You sound like a kind person. Do you use Telegram?", "This is my private number, please save it."],
         ["", "I hope I am not disturbing you.", "Here is my photo so you know who I am.", "My uncle teaches me short term gold trading.", "Nice to know you, dear."]),
  "ms": (["Hai, ini Dr {name} ke? Saya {name}.", "Helo, awak {name} dari kumpulan badminton tu?", "Hai {name}, saya {name}, kita jumpa masa seminar di Pulau Pinang.", "Ini Coach {name} ke? Pembantu saya bagi nombor ni.", "Eh, lama tak jumpa! Masih ingat saya?", "Oh, jadi ini bukan tukang jahit? Saya mungkin tersalah simpan nombor.", "Selamat malam, saya jumpa nombor awak dalam kenalan lama tapi lupa siapa.", "Hai, awak ke yang ajar kelas menunggang kuda?"],
         ["Maaf mengganggu, tapi awak nampak sopan. Boleh kita berkawan?", "Saya di Kuala Lumpur bulan ini untuk urusan kerja dan tak kenal sesiapa.", "Mungkin ini jodoh kita berkenalan.", "Awak kerja apa? Saya ada syarikat kecantikan di Singapura.", "Awak orang mana? Saya suka cari kawan baru.", "Awak macam orang baik. Ada guna Telegram?", "Ini nombor peribadi saya, simpan ya."],
         ["", "Harap saya tak mengganggu.", "Ini gambar saya supaya awak kenal.", "Pakcik saya ajar saya dagangan emas jangka pendek.", "Gembira kenal awak, sayang."])}),
 "fuel_subsidy": ("aid_refund", {
  "en": (["Your petrol subsidy quota has been frozen.", "Your MyKad is not registered for the new fuel price.", "Cash aid for this quarter is waiting under your IC.", "Your digital ID has not been activated.", "Your household record is incomplete, so aid will stop."],
         ["Register your card at {link}", "Fill in your bank login to receive it at {link}", "Send a photo of your MyKad, front and back.", "Key in the code we send you so the quota opens again.", "Pay a RM{rm} activation charge first."],
         ["The list closes in {time}.", "Late names are removed.", "", "Share this with your family."]),
  "ms": (["Kuota subsidi petrol anda telah dibekukan.", "MyKad anda belum didaftarkan untuk harga petrol baharu.", "Bantuan tunai suku ini menunggu atas nama IC anda.", "ID digital anda belum diaktifkan.", "Rekod isi rumah anda tidak lengkap, jadi bantuan akan dihentikan."],
         ["Daftarkan kad anda di {link}", "Isi log masuk bank untuk menerimanya di {link}", "Hantar gambar MyKad depan dan belakang.", "Masukkan kod yang kami hantar supaya kuota dibuka semula.", "Bayar caj pengaktifan RM{rm} dahulu."],
         ["Senarai ditutup dalam {time}.", "Nama yang lewat akan dibuang.", "", "Kongsi dengan keluarga anda."])}),
 "home_service_app": ("malware", {
  "en": (["Aircond cleaning promotion RM{rm} for three units.", "Fresh seafood straight from the jetty, today only.", "House cleaning by trained maids, first visit RM{rm}.", "Durian buffet booking is open.", "Our wedding card is ready, please see the details."],
         ["To book, download our booking file and allow SMS so you get the confirmation.", "Order through the app I am sending here, not from the store.", "Open the attached file and press install.", "Pay the RM{rm} deposit inside the app with your online banking.", "If your phone shows a warning, just press install anyway."],
         ["", "Only ten slots.", "My staff will guide you step by step."]),
  "ms": (["Promosi cuci aircond RM{rm} untuk tiga unit.", "Makanan laut segar terus dari jeti, hari ini sahaja.", "Khidmat kemas rumah oleh pembantu terlatih, lawatan pertama RM{rm}.", "Tempahan bufet durian dibuka.", "Kad kahwin kami dah siap, sila lihat butirannya."],
         ["Untuk tempah, muat turun fail tempahan kami dan benarkan SMS supaya dapat pengesahan.", "Pesan melalui aplikasi yang saya hantar di sini, bukan dari gedung aplikasi.", "Buka fail yang dilampirkan dan tekan pasang.", "Bayar deposit RM{rm} dalam aplikasi itu guna perbankan online.", "Kalau telefon keluar amaran, tekan sahaja pasang juga."],
         ["", "Tinggal sepuluh slot.", "Staf saya akan bimbing satu persatu."])}),
 "invest_group": ("investment", {
  "en": (["You have been added to the VIP share group of Professor {name}.", "Yesterday's members earned RM{bigrm} with one signal.", "Our AI robot trades for you day and night.", "A famous businessman recommends this platform on video.", "The company is about to be listed and we have inside shares."],
         ["Open an account with our assistant and put in RM{rm} to begin.", "Follow the teacher's buy signal at 9pm, everybody buys together.", "Withdrawal is easy, only pay the tax on your profit first.", "Send RM{bigrm} to the company account to lock in your shares.", "Ask any member, all of them have received money."],
         ["", "The group closes at midnight.", "Capital is protected.", "Do not tell people outside the group."]),
  "ms": (["Anda ditambah ke kumpulan saham VIP Profesor {name}.", "Semalam ahli kami untung RM{bigrm} dengan satu isyarat.", "Robot AI kami berdagang untuk anda siang malam.", "Seorang usahawan terkenal mengesyorkan platform ini dalam video.", "Syarikat ini akan disenaraikan dan kami ada saham dalaman."],
         ["Buka akaun dengan pembantu kami dan masukkan RM{rm} untuk mula.", "Ikut isyarat beli cikgu pukul 9 malam, semua beli serentak.", "Pengeluaran mudah, cuma bayar cukai atas untung dahulu.", "Hantar RM{bigrm} ke akaun syarikat untuk kunci saham anda.", "Tanya mana-mana ahli, semua dah terima duit."],
         ["", "Kumpulan ditutup tengah malam.", "Modal dilindungi.", "Jangan beritahu orang di luar kumpulan."])}),
 "company_boss": ("business_email", {
  "en": (["This is your CEO, I am in a meeting and cannot talk.", "Finance team, the supplier needs payment before 3pm.", "I am the new HR manager, we are changing the payroll bank.", "Your director here, this is a private project."],
         ["Send RM{bigrm} to the account I give you and I will sign the papers later.", "Buy five gift cards and send me the codes, I will claim it back for you.", "Reply with your bank login so your salary goes through.", "Do not mention this to anyone in the office yet."],
         ["", "I am counting on you.", "Do it now, please."]),
  "ms": (["Ini CEO anda, saya dalam mesyuarat dan tak boleh bercakap.", "Pasukan kewangan, pembekal perlukan bayaran sebelum 3 petang.", "Saya pengurus HR baharu, kita akan tukar bank gaji.", "Saya pengarah syarikat, ini projek sulit."],
         ["Hantar RM{bigrm} ke akaun yang saya beri, dokumen saya tandatangan kemudian.", "Beli lima kad hadiah dan hantar kodnya, nanti saya bayar balik.", "Balas dengan log masuk bank supaya gaji anda masuk.", "Jangan beritahu sesiapa di pejabat lagi."],
         ["", "Saya harapkan awak.", "Buat sekarang ya."])}),
 "wrong_transfer": ("purchase", {
  "en": (["I transferred RM{rm} to you by mistake, please check.", "Sorry aunty, my son sent money to the wrong account, it was yours.", "Someone put RM{bigrm} in your account, that is loan money."],
         ["Please send it back to this other account number.", "Return it to my friend's account because mine is blocked.", "If you keep it our lawyer will call you, so pay back today with interest.", "I will report you as a thief if it is not returned in one hour."],
         ["", "Here is the receipt.", "Please help, it is for my mother's treatment."]),
  "ms": (["Saya tersalah transfer RM{rm} kepada awak, tolong semak.", "Maaf makcik, anak saya hantar duit ke akaun salah, akaun makcik.", "Ada orang masukkan RM{bigrm} dalam akaun awak, itu duit pinjaman."],
         ["Tolong hantar balik ke nombor akaun lain ini.", "Pulangkan ke akaun kawan saya sebab akaun saya disekat.", "Kalau simpan, peguam kami akan hubungi, jadi bayar balik hari ini dengan faedah.", "Saya akan lapor awak pencuri jika tak dipulangkan dalam sejam."],
         ["", "Ini resitnya.", "Tolonglah, itu untuk rawatan mak saya."])}),
 "debt_threat": ("extortion", {
  "en": (["Your loan app payment is one day late.", "You are the guarantor for {name}'s loan.", "We have your contact list and your photo."],
         ["Pay RM{rm} now or we message every person in your phone.", "Your picture will be posted as a cheat on Facebook tonight.", "Settle RM{bigrm} or our men will visit your office."],
         ["", "Last chance.", "Your boss will know."]),
  "ms": (["Bayaran aplikasi pinjaman anda lewat sehari.", "Anda penjamin untuk pinjaman {name}.", "Kami ada senarai kenalan dan gambar anda."],
         ["Bayar RM{rm} sekarang atau kami mesej semua orang dalam telefon anda.", "Gambar anda akan dipaparkan sebagai penipu di Facebook malam ini.", "Selesaikan RM{bigrm} atau orang kami datang ke pejabat anda."],
         ["", "Peluang terakhir.", "Bos anda akan tahu."])}),
 "pilgrim_ticket": ("travel", {
  "en": (["Special umrah package RM{bigrm}, flights and hotel included.", "Haj without waiting, we have our own quota.", "Cheap flight tickets to Bali through my cousin in the airline.", "Villa in Langkawi, half price this school holiday."],
         ["Pay in full today to hold your seat.", "Transfer to our manager's account, the office account is being repaired.", "Pass me your passport photo and RM{rm} booking money.", "No refund, but you may pay in two parts if you start now."],
         ["", "Three seats left.", "Many families have gone with us."]),
  "ms": (["Pakej umrah istimewa RM{bigrm}, termasuk tiket dan hotel.", "Haji tanpa menunggu, kami ada kuota sendiri.", "Tiket penerbangan murah ke Bali melalui sepupu saya di syarikat penerbangan.", "Vila di Langkawi, separuh harga cuti sekolah ini."],
         ["Bayar penuh hari ini untuk kunci tempat.", "Transfer ke akaun pengurus kami, akaun pejabat sedang dibaiki.", "Beri gambar pasport dan duit tempahan RM{rm}.", "Tiada bayaran balik, tapi boleh bayar dua kali kalau mula sekarang."],
         ["", "Tinggal tiga tempat.", "Ramai keluarga dah pergi dengan kami."])}),
}
HAM = {
 "real_courier": {
  "en": (["Pos Laju: parcel {trk} is out for delivery today.", "J&T Express: your parcel {trk} has arrived at the hub.", "We tried to deliver {trk} but nobody was home.", "Your parcel {trk} is ready for collection at the post office.", "DHL: shipment {trk} has cleared customs.", "Your item {trk} will be sent again on {day}."],
         ["Track it at https://www.pos.com.my", "See the status at https://www.jtexpress.my/tracking", "Check the status in our app.", "Bring your IC and the notice card.", "Our rider will call when he is downstairs.", "You can choose another day in the app."],
         ["", "Thank you.", "No payment is needed.", "Counter hours are 8.30am to 5pm."]),
  "ms": (["Pos Laju: bungkusan {trk} dalam penghantaran hari ini.", "J&T Express: bungkusan {trk} telah tiba di hab.", "Kami cuba menghantar {trk} tetapi tiada orang di rumah.", "Bungkusan {trk} sedia diambil di pejabat pos.", "DHL: kiriman {trk} telah lepas kastam.", "Barang {trk} akan dihantar semula pada {day}."],
         ["Jejak di https://www.pos.com.my", "Lihat status di https://www.jtexpress.my/tracking", "Semak status dalam aplikasi kami.", "Bawa IC dan kad notis.", "Rider kami akan telefon apabila sampai di bawah.", "Anda boleh pilih hari lain dalam aplikasi."],
         ["", "Terima kasih.", "Tiada bayaran diperlukan.", "Kaunter dibuka 8.30 pagi hingga 5 petang."])},
 "real_bill": {
  "en": (["TNB: your bill for this month is RM{rm}.", "Your Unifi bill of RM{rm} is ready.", "Your assessment tax notice is out.", "Reminder: your road tax ends next month.", "Your e-filing is open until the end of April."],
         ["Pay in the myTNB app or at https://www.mytnb.com.my", "View it at https://mytax.hasil.gov.my", "Pay at any post office or in your banking app.", "Renew at the JPJ counter or in the MyJPJ app.", "Ignore this if you have already paid."],
         ["", "Thank you.", "We never ask for your password."]),
  "ms": (["TNB: bil anda bulan ini RM{rm}.", "Bil Unifi anda RM{rm} sudah sedia.", "Notis cukai taksiran anda telah dikeluarkan.", "Peringatan: cukai jalan anda tamat bulan depan.", "E-Filing anda dibuka hingga hujung April."],
         ["Bayar dalam aplikasi myTNB atau di https://www.mytnb.com.my", "Lihat di https://mytax.hasil.gov.my", "Bayar di mana-mana pejabat pos atau dalam aplikasi bank anda.", "Perbaharui di kaunter JPJ atau dalam aplikasi MyJPJ.", "Abaikan jika sudah dibayar."],
         ["", "Terima kasih.", "Kami tidak pernah meminta kata laluan anda."])},
 "someone_at_the_door": {
  "en": (["Hi, is this Mr {name}? I'm from the clinic.", "Hello, is this {name}? I'm your Grab driver.", "Hi {name}, this is {name} from HR.", "Is this {name}'s mother? I'm the class teacher.", "Hi, are you {name}? I'm here to fix the aircond.", "Hello {name}, we met at the open house on Saturday."],
         ["Your appointment is moved to {day}.", "I am at the lobby, which block?", "Your interview is on {day} at our office.", "He has a slight fever, can you come and get him?", "I am at the guardhouse now.", "I am the agent for the house in Subang, do you want to view it again?"],
         ["", "Thank you.", "Call the clinic if the time does not suit you."]),
  "ms": (["Hai, ini Encik {name} ke? Saya dari klinik.", "Helo, ini {name}? Saya pemandu Grab.", "Hai {name}, saya {name} dari HR.", "Ini ibu {name} ke? Saya guru kelasnya.", "Hai, ini {name}? Saya datang nak baiki aircond.", "Helo {name}, kita jumpa masa rumah terbuka Sabtu lepas."],
         ["Temujanji anda ditukar ke {day}.", "Saya di lobi, blok mana ya?", "Temu duga anda pada {day} di pejabat kami.", "Dia demam sikit, boleh datang ambil?", "Saya di pondok pengawal sekarang.", "Saya ejen rumah di Subang tu, nak tengok sekali lagi?"],
         ["", "Terima kasih.", "Telefon klinik jika masa tak sesuai."])},
 "recommend_app": {
  "en": (["I made an app for my school project.", "Try this app, it helped me save on groceries.", "The bank has a new version of its app.", "Our condo now uses an app for visitors.", "This one tells you if a message looks like a scam."],
         ["You can get it from Google Play.", "Tell me what you think after using it.", "Update it from the app store when you have Wi-Fi.", "The management office can help you register.", "It is free and has no ads."],
         ["", "No hurry.", "Thanks for testing."]),
  "ms": (["Saya buat aplikasi untuk projek sekolah.", "Cubalah aplikasi ni, banyak membantu saya jimat belanja dapur.", "Bank ada versi baharu aplikasinya.", "Kondo kita sekarang guna aplikasi untuk pelawat.", "Yang ini boleh beritahu kalau mesej nampak macam scam."],
         ["Boleh dapat dari Google Play.", "Beritahu pendapat awak lepas guna.", "Kemas kini dari gedung aplikasi bila ada Wi-Fi.", "Pejabat pengurusan boleh bantu daftar.", "Ia percuma dan tiada iklan."],
         ["", "Tak perlu tergesa-gesa.", "Terima kasih sebab cuba."])},
 "group_life": {
  "en": (["The share price of my company went up a little.", "Our savings group collects RM{rm} on the first of the month.", "I paid you back RM{rm} for dinner.", "The boss says the report can wait until {day}.", "We are booking the umrah trip with the same agent as last year.", "The loan for the car was approved at the bank."],
         ["Check the group list, everybody has signed.", "Let me know if it has not arrived.", "The agent's office is next to the mosque, we pay there.", "I will sign the papers at the branch.", "Bring your passport to the office."],
         ["", "See you there.", "Alhamdulillah."]),
  "ms": (["Harga saham syarikat saya naik sikit.", "Kutu kita kutip RM{rm} setiap awal bulan.", "Saya dah bayar balik RM{rm} untuk makan malam.", "Bos kata laporan boleh tunggu sampai {day}.", "Kami tempah umrah dengan ejen yang sama macam tahun lepas.", "Pinjaman kereta dah lulus di bank."],
         ["Semak senarai kumpulan, semua dah tandatangan.", "Beritahu kalau belum masuk.", "Pejabat ejen di sebelah masjid, kita bayar di situ.", "Saya akan tandatangan dokumen di cawangan.", "Bawa pasport ke pejabat."],
         ["", "Jumpa di sana.", "Alhamdulillah."])},
 "printed_news": {   # the formal style of newspapers and notices, about the same subjects as the scams above
  "en": (["The Pilgrims Fund said the haj quota for next year has not changed.", "The company reported a net profit of RM{bigrm} million for the quarter.", "Professor {name} gave a talk on share markets at the university.", "The minister said the fuel subsidy will be paid through the MyKad system.", "The court fined a man for running an unlicensed loan business.", "The airline will add more flights during the school holidays.", "The team won the gold medal after a close final."],
         ["The announcement was made in a statement yesterday.", "Members of the public can get more information at the nearest office.", "Applications will be opened to those who are eligible next month.", "He said the programme had helped more than a thousand families.", "The results will be published on the official website."],
         ["", "About two hundred people attended the event.", "The project is expected to be completed by the end of the year."]),
  "ms": (["Tabung Haji memaklumkan kuota haji bagi tahun hadapan tidak berubah.", "Syarikat itu mencatatkan keuntungan bersih RM{bigrm} juta bagi suku tersebut.", "Profesor {name} menyampaikan ceramah mengenai pasaran saham di universiti berkenaan.", "Menteri berkata subsidi petrol akan disalurkan melalui sistem MyKad.", "Mahkamah mendenda seorang lelaki kerana menjalankan perniagaan pinjaman tanpa lesen.", "Syarikat penerbangan itu akan menambah penerbangan semasa cuti sekolah.", "Pasukan itu memenangi pingat emas selepas perlawanan akhir yang sengit."],
         ["Perkara itu diumumkan dalam satu kenyataan semalam.", "Orang ramai boleh mendapatkan maklumat lanjut di pejabat berhampiran.", "Permohonan akan dibuka kepada mereka yang layak bulan hadapan.", "Beliau berkata program itu telah membantu lebih seribu keluarga.", "Keputusan akan disiarkan di laman web rasmi."],
         ["", "Kira-kira dua ratus orang menghadiri majlis itu.", "Projek itu dijangka siap menjelang akhir tahun."])},
 "public_life": {
  "en": (["The village head welcomed the visitors at the community hall.", "Students from three schools joined the reading competition.", "The hospital opened a new ward for children.", "Farmers in the north began planting rice this week.", "Researchers found a new kind of frog near the river.", "The association will hold its annual meeting on {day}.", "Islam teaches us to look after our neighbours."],
         ["He thanked everyone who had worked hard to make it a success.", "The cooperation between the two sides has continued for ten years.", "Parents play an important role in the education of their children.", "The government is studying ways to improve the service.", "This shows the importance of teamwork."],
         ["", "The next programme will be held in Kelantan.", "The activity ended at five in the evening."]),
  "ms": (["Ketua kampung menyambut kedatangan para pelawat di balai raya.", "Pelajar dari tiga buah sekolah menyertai pertandingan membaca itu.", "Hospital berkenaan membuka wad baharu untuk kanak-kanak.", "Petani di utara mula menanam padi minggu ini.", "Penyelidik menemui spesies katak baharu berhampiran sungai tersebut.", "Persatuan itu akan mengadakan mesyuarat agung pada {day}.", "Islam mengajar kita supaya menjaga hubungan dengan jiran."],
         ["Beliau mengucapkan terima kasih kepada semua pihak yang bertungkus-lumus menjayakannya.", "Kerjasama antara kedua-dua pihak telah terjalin sejak sepuluh tahun lalu.", "Ibu bapa memainkan peranan penting dalam pendidikan anak-anak.", "Kerajaan sedang mengkaji cara untuk menambah baik perkhidmatan itu.", "Perkara ini menunjukkan betapa pentingnya semangat berpasukan."],
         ["", "Program seterusnya akan berlangsung di Kelantan.", "Aktiviti itu berakhir pada pukul lima petang."])},
 "short_hello": {   # a question about who someone is, and nothing more
  "en": (["Hi, is this {name}?", "Hello, are you {name}?", "Is this Mr {name}'s number?", "Hi {name}!", "Good morning, may I speak to {name}?"], ["", "It's about the meeting.", "Can I call you now?", "I have a question about the house.", "Are you free to talk?"], ["", "Thanks."]),
  "ms": (["Hai, ini {name} ke?", "Helo, ini Encik {name}?", "Ini nombor Puan {name} ke?", "Hai {name}!", "Selamat pagi, boleh saya bercakap dengan {name}?"], ["", "Pasal mesyuarat tu.", "Boleh saya telefon sekarang?", "Saya nak tanya pasal rumah tu.", "Ada masa nak berbual?"], ["", "Terima kasih."])},
}
