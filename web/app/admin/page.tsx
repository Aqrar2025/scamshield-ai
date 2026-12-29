import { auth } from "@clerk/nextjs/server";
import type { Metadata } from "next";
import { notFound } from "next/navigation";
import { AdminView } from "@/components/admin-view";
import { overview, people } from "@/lib/admin";
import { isAdmin } from "@/lib/db";

export const metadata: Metadata = { title: "Super admin", robots: { index: false } };

/** For the owner. To everyone else this page does not exist. */
export default async function Admin() {
  const { userId } = await auth.protect();
  if (!(await isAdmin(userId))) notFound();
  const [first, list] = await Promise.all([overview(userId), people(userId, "")]);
  return <AdminView first={first} list={list} />;
}
