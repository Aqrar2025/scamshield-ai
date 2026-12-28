import { SignUp } from "@clerk/nextjs";
import type { Metadata } from "next";
export const metadata: Metadata = { title: "Create an account" };
export default function Page() { return <section className="page centre"><SignUp /></section>; }
