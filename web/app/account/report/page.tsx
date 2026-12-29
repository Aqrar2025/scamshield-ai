import { auth } from "@clerk/nextjs/server";
import type { Metadata } from "next";
import { ReportView } from "@/components/report-view";
import { member, monthOf } from "@/lib/db";
import { paymentsOn } from "@/lib/on";
import { can } from "@/lib/plans";
import { MONTH, summarise, thisMonth } from "@/lib/report";

export const metadata: Metadata = { title: "Monthly report", robots: { index: false } };

export default async function Page({ searchParams }: { searchParams: Promise<{ month?: string }> }) {
  const { userId } = await auth.protect(), asked = (await searchParams).month ?? "", month = MONTH.test(asked) ? asked : thisMonth(), m = await member(userId);
  return <ReportView r={can(m.plan, paymentsOn(userId)).reports ? summarise(month, await monthOf(userId, `${month}-01`)) : null} trial={m.plan !== "pro"} made={new Date().toISOString()} />;
}
