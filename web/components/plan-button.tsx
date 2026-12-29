"use client";
import { useAuth } from "@clerk/nextjs";
import Link from "next/link";
import { NAME, type Plan } from "@/lib/plans";
import { Go } from "./forms";
import { T } from "./lang";

export function PlanButton({ plan, open }: { plan: Plan; open: boolean }) {
  const { isSignedIn } = useAuth(), name = NAME[plan];
  if (plan === "free") return isSignedIn ? <Link className="button" href="/" data-track="free check"><T en="Check something" ms="Semak sesuatu" /></Link> : <Link className="button" href="/sign-up" data-track="free sign up"><T en="Create a free account" ms="Buka akaun percuma" /></Link>;
  if (!open) return <p className="notice"><T en={`${name} is not on sale yet.`} ms={`${name} belum dijual.`} /></p>;
  return isSignedIn ? <Go to="/api/checkout" send={{ plan }} track={`get ${plan}`} quiet={plan === "pro"}><T en={`Get ${name}`} ms={`Dapatkan ${name}`} /></Go> : <Link className={`button ${plan === "plus" ? "main" : ""}`} href="/sign-up?redirect_url=/plans" data-track={`${plan} sign up`}><T en={`Create an account to get ${name}`} ms={`Buka akaun untuk mendapatkan ${name}`} /></Link>;
}
