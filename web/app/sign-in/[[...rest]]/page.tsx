import { SignIn } from "@clerk/nextjs";
import type { Metadata } from "next";
export const metadata: Metadata = { title: "Sign in" };
export default function Page() { return <section className="page centre"><SignIn /></section>; }
