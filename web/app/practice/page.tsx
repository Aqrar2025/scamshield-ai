import type { Metadata } from "next";
import { Practice } from "@/components/practice";
import items from "@/generated/practice.json";

export const metadata: Metadata = { title: "Practice", description: "Eight messages in English or Malay. Can you tell which ones are scams?", alternates: { canonical: "/practice" } };
export default function Page() { return <Practice items={items} />; }
