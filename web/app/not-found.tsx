import Link from "next/link";
export default function NotFound() { return <section className="page"><div className="wrap narrow"><h1>There is no page here</h1><p className="intro">The address may be mistyped, or the page has moved.</p><Link className="button main" href="/">Go to the checker</Link></div></section>; }
