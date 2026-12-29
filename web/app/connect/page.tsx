import { UserButton } from "@clerk/nextjs";
import { auth, currentUser } from "@clerk/nextjs/server";
import type { Metadata } from "next";
import { ConnectView } from "@/components/connect-view";
import { SHAPE } from "@/lib/phone";

export const metadata: Metadata = { title: "Sign in to the app", robots: { index: false } };

/** Opened by the Android app. Signing in comes first if needed, then one question. Nothing is handed over without a press on Yes. */
export default async function Connect({ searchParams }: { searchParams: Promise<{ c?: string | string[]; l?: string | string[] }> }) {
  const { c, l } = await searchParams, challenge = typeof c === "string" && SHAPE.test(c) ? c : null;
  if (!challenge) return <ConnectView challenge={null} who="" malay={l === "ms"} />;
  await auth.protect();
  const u = await currentUser();
  return <ConnectView challenge={challenge} who={u?.primaryEmailAddress?.emailAddress ?? u?.username ?? ""} malay={l === "ms"}><UserButton showName /></ConnectView>;
}
