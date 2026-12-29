import type { Metadata } from "next";
import { Auth } from "@/components/auth";
export const metadata: Metadata = { title: "Create an account" };
export default async function Page({ params }: { params: Promise<{ rest?: string[] }> }) { return <Auth rest={!!(await params).rest?.length} />; }
