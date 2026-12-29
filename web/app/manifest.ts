import type { MetadataRoute } from "next";
export default function manifest(): MetadataRoute.Manifest {
  return {
    name: "ScamShield AI", short_name: "ScamShield", description: "Check a suspicious message, link or phone number.", start_url: "/", scope: "/", display: "standalone", background_color: "#030A24", theme_color: "#030A24", lang: "en", categories: ["security", "utilities"],
    icons: [{ src: "/icons/192", sizes: "192x192", type: "image/png", purpose: "any" }, { src: "/icons/512", sizes: "512x512", type: "image/png", purpose: "any" }, { src: "/icons/512", sizes: "512x512", type: "image/png", purpose: "maskable" }],
    shortcuts: [{ name: "Check a message", url: "/#paste" }, { name: "Practice", url: "/practice" }],
  };
}
