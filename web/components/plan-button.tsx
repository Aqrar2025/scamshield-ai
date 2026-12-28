"use client";
import { useAuth } from "@clerk/nextjs";
import Link from "next/link";
import { Go } from "./forms";
import { T } from "./lang";

export function PlanButton({ plan, open }: { plan: "free" | "plus"; open: boolean }) {
  const { isSignedIn } = useAuth();
  if (plan === "free") return isSignedIn ? <Link className="button" href="/" data-track="free check"><T en="Check something" ms="Semak sesuatu" /></Link> : <Link className="button" href="/sign-up" data-track="free sign up"><T en="Create a free account" ms="Buka akaun percuma" /></Link>;
  if (!open) return <p className="notice"><T en="Plus is not on sale yet." ms="Plus belum dijual." /></p>;
  return isSignedIn ? <Go to="/api/checkout" track="get plus"><T en="Get Plus" ms="Dapatkan Plus" /></Go> : <Link className="button main" href="/sign-up?redirect_url=/plans" data-track="plus sign up"><T en="Create an account to get Plus" ms="Buka akaun untuk mendapatkan Plus" /></Link>;
}
