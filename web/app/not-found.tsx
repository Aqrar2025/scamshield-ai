import Link from "next/link";
import { T } from "@/components/lang";
export default function NotFound() {
  return (
    <section className="page"><div className="wrap narrow">
      <h1><T en="There is no page here" ms="Tiada halaman di sini" /></h1>
      <p className="intro"><T en="The address may be mistyped, or the page has moved." ms="Alamat ini mungkin tersalah taip, atau halamannya telah dipindahkan." /></p>
      <div className="pair"><Link className="button main" href="/"><T en="Check a message" ms="Semak mesej" /></Link><Link className="button" href="/download"><T en="Get the app" ms="Dapatkan aplikasi" /></Link><Link className="button" href="/contact"><T en="Contact us" ms="Hubungi kami" /></Link></div>
    </div></section>
  );
}
