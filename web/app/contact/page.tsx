import type { Metadata } from "next";
import { Contact } from "@/components/forms";
export const metadata: Metadata = { title: "Contact" };
export default function Page() {
  return <section className="page"><div className="wrap narrow"><h1>Contact us</h1><p className="intro">For questions, mistakes in a result, or requests about your data. If you have just lost money, call your bank and <a href="tel:997">997</a> instead. We cannot stop a transfer.</p><Contact /></div></section>;
}
