"use client";
import { useAuth } from "@clerk/nextjs";
import Link from "next/link";
import { Go } from "./forms";

export function PlanButton({ plan, open }: { plan: "free" | "plus"; open: boolean }) {
  const { isSignedIn } = useAuth();
  if (plan === "free") return isSignedIn ? <Link className="button" href="/" data-track="free check">Check something</Link> : <Link className="button" href="/sign-up" data-track="free sign up">Create a free account</Link>;
  if (!open) return <p className="notice">Plus is not on sale yet.</p>;
  return isSignedIn ? <Go to="/api/checkout" track="get plus">Get Plus</Go> : <Link className="button main" href="/sign-up?redirect_url=/plans" data-track="plus sign up">Create an account to get Plus</Link>;
}
