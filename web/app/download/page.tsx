import type { Metadata } from "next";
import Image from "next/image";
import Link from "next/link";
import { T } from "@/components/lang";
import { APP } from "@/lib/app";
export const metadata: Metadata = { title: "Get the Android app", description: `ScamShield AI ${APP.version} for ${APP.android}.` };

export default function Download() {
  const from = new URL(APP.file).host;
  return (
    <section className="page"><div className="wrap narrow words">
      <Image className="beside" src="/art/podium.webp" width={900} height={900} sizes="260px" alt="" preload />
      <h1><T en="Get the Android app" ms="Dapatkan aplikasi Android" /></h1>
      <p className="intro"><T en="Free, with no account. It checks messages on your phone, even without internet." ms="Percuma, tanpa akaun. Ia menyemak mesej di telefon anda, walaupun tanpa internet." /></p>
      <p className="get"><a className="button main" href={APP.file} data-track="download app"><T en={`Download ScamShield ${APP.version}`} ms={`Muat turun ScamShield ${APP.version}`} /></a><span><T en={`${APP.size}, ${APP.android}. Released ${APP.released}`} ms={`${APP.size}, ${APP.androidMs}. Dikeluarkan ${APP.releasedMs}`} /></span></p>
      <p className="notice"><T en="This is a hackathon prototype. We have tested it on an Android emulator, but not yet on real phones." ms="Ini prototaip hackathon. Kami telah mengujinya pada emulator Android, tetapi belum pada telefon sebenar." /></p>
      <h2><T en="How to install it" ms="Cara memasangnya" /></h2>
      <ol>
        <li><T en="Open this page on your Android phone and tap the download button." ms="Buka halaman ini di telefon Android anda dan tekan butang muat turun." /></li>
        <li><T en="Open the downloaded file. Android asks whether this browser may install apps. Allow it, then tap Install." ms="Buka fail yang dimuat turun. Android akan bertanya sama ada pelayar ini boleh memasang aplikasi. Benarkan, kemudian tekan Pasang." /></li>
        <li><T en="Afterwards, turn that permission off again in Android’s settings." ms="Selepas itu, matikan semula kebenaran tersebut dalam tetapan Android." /></li>
      </ol>
      <h2><T en="The stronger check, mmBERT" ms="Semakan yang lebih kuat, mmBERT" /></h2>
      <p><T en="Phones with about 4 GB of memory or more get mmBERT, a much larger language model, by themselves. It is 156 MB, once, and waits for Wi-Fi. You can stop it on the home screen. It then reads the messages you check, on your phone and without internet. On our hard test it caught all 24 scams with 2 false alarms. The small model that comes with the app, and answers until then, caught 18 with 1. We wrote that test ourselves, so real messages will be harder." ms="Telefon dengan memori kira-kira 4 GB atau lebih mendapat mmBERT, model bahasa yang jauh lebih besar, secara automatik. Saiznya 156 MB, sekali sahaja, dan ia menunggu Wi-Fi. Anda boleh menghentikannya di skrin utama. Selepas itu, ia membaca mesej yang anda semak, pada telefon anda dan tanpa internet. Dalam ujian sukar kami, ia mengesan kesemua 24 penipuan dengan 2 amaran palsu. Model kecil yang disertakan dalam aplikasi, dan menjawab sementara itu, mengesan 18 dengan 1. Kami menulis ujian itu sendiri, jadi mesej sebenar akan lebih sukar." /></p>
      <h2><T en="Is it safe to install an app from a website?" ms="Selamatkah memasang aplikasi dari laman web?" /></h2>
      <p><T en="Usually not, and our own app will tell you so. Scammers often send fake apps this way. ScamShield is not on Google Play yet, so only download it from this page, and never from a link someone sends you." ms="Biasanya tidak, dan aplikasi kami sendiri akan memberitahu anda perkara yang sama. Penipu sering menghantar aplikasi palsu dengan cara ini. ScamShield belum ada di Google Play, jadi muat turun aplikasi ini dari halaman ini sahaja, dan jangan sekali-kali melalui pautan yang dihantar oleh orang lain." /></p>
      <p><T en={<>If Google Play Protect blocks it, please leave Play Protect on. The <Link href="/" data-track="checker from download">checker on this site</Link> gives the same kind of result without installing anything.</>} ms={<>Jika Google Play Protect menyekatnya, sila biarkan Play Protect terus aktif. <Link href="/" data-track="checker from download">Penyemak di laman ini</Link> memberi keputusan yang serupa tanpa memasang apa-apa.</>} /></p>
      <details><summary data-track="file fingerprint"><T en="Check that the file is ours" ms="Pastikan fail itu milik kami" /></summary><dl className="facts">
        <dt><T en="Comes from" ms="Sumber" /></dt><dd><code>{from}</code></dd><dt><T en="App ID" ms="ID aplikasi" /></dt><dd><code>{APP.id}</code></dd><dt><T en="SHA-256 fingerprint" ms="Cap jari SHA-256" /></dt><dd><code>{APP.sha256}</code></dd></dl></details>
      <h2><T en="On an iPhone or computer?" ms="Guna iPhone atau komputer?" /></h2>
      <p><T en={<>There is no app for those, but the <Link href="/" data-track="checker from download iphone">checker on this site</Link> works there too, even without internet once you have opened it. To keep it on your Home Screen:</>} ms={<>Tiada aplikasi untuk peranti itu, tetapi <Link href="/" data-track="checker from download iphone">penyemak di laman ini</Link> juga berfungsi di situ, termasuk tanpa internet selepas anda pernah membukanya. Untuk menyimpannya di Skrin Utama:</>} /></p>
      <ol>
        <li><T en="iPhone or iPad: open this site in Safari, tap Share, then Add to Home Screen." ms="iPhone atau iPad: buka laman ini dalam Safari, ketik Kongsi, kemudian Tambah ke Skrin Utama." /></li>
        <li><T en="Computer: in Chrome or Edge, choose Install in the address bar." ms="Komputer: dalam Chrome atau Edge, pilih Pasang pada bar alamat." /></li>
      </ol>
    </div></section>
  );
}
