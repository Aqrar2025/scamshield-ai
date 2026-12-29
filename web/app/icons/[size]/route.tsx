import { ImageResponse } from "next/og";
import { shieldUrl } from "@/lib/mark";

/** Square icons for phones that add the site to their Home Screen. Drawn once, at build time. */
export const dynamic = "force-static";
export const dynamicParams = false;
export const generateStaticParams = () => ["180", "192", "512"].map((size) => ({ size }));
export async function GET(_: Request, { params }: { params: Promise<{ size: string }> }) {
  const n = Number((await params).size);
  // eslint-disable-next-line @next/next/no-img-element, jsx-a11y/alt-text
  return new ImageResponse(<img src={shieldUrl("#030A24")} width={n} height={n} />, { width: n, height: n });
}
