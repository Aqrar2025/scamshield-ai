import Image from "next/image";
import Link from "next/link";
import { T } from "@/components/lang";
export default function NotFound() {
  return (
    <section className="page lost"><div className="wrap">
      <Image src="/art/robot.webp" width={760} height={792} sizes="(max-width: 860px) 70vw, 420px" alt="" preload />
      <div><p className="big" aria-hidden="true">404</p>
        <h1><T en="There is no page here" ms="Tiada halaman di sini" /></h1>
        <p className="intro"><T en="The address may be mistyped, or the page has moved." ms="Alamat ini mungkin tersalah taip, atau halamannya telah dipindahkan." /></p>
        <div className="pair"><Link className="button main" href="/"><T en="Check a message" ms="Semak mesej" /></Link><Link className="button" href="/download"><T en="Get the app" ms="Dapatkan aplikasi" /></Link><Link className="button" href="/contact"><T en="Contact us" ms="Hubungi kami" /></Link></div></div>
    </div></section>
  );
}
