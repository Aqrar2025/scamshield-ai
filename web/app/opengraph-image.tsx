import { ImageResponse } from "next/og";
import { shieldUrl } from "@/lib/mark";

export const alt = "ScamShield AI. Paste a message and see what is wrong with it.";
export const size = { width: 1200, height: 630 };
export const contentType = "image/png";
/** What WhatsApp, Telegram and others show under a shared link. */
export default function Preview() {
  return new ImageResponse(
    <div style={{ width: "100%", height: "100%", display: "flex", alignItems: "center", gap: 40, padding: "0 80px", color: "#F4F7FF", background: "linear-gradient(135deg, #030A24 0%, #071A55 70%, #0B3BC4 100%)" }}>
      {/* eslint-disable-next-line @next/next/no-img-element, jsx-a11y/alt-text */}
      <img src={shieldUrl()} width={360} height={360} />
      <div style={{ display: "flex", flexDirection: "column", flex: 1 }}>
        <div style={{ display: "flex", fontSize: 84, letterSpacing: -3 }}>ScamShield<span style={{ color: "#69BDFF", marginLeft: 20 }}>AI</span></div>
        <div style={{ display: "flex", fontSize: 40, lineHeight: 1.35, color: "#C6D3F8", marginTop: 14 }}>Got a strange message? Paste it and see what is wrong with it.</div>
        <div style={{ display: "flex", fontSize: 30, lineHeight: 1.35, color: "#8FB4FF", marginTop: 22 }}>Dapat mesej pelik? Tampal dan lihat apa yang tidak kena.</div>
      </div>
    </div>, size);
}
