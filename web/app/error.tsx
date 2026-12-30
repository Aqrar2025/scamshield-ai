"use client";
import { Trouble } from "@/components/trouble";

export default function Broken({ error }: { error: Error & { digest?: string } }) { return <Trouble error={error} />; }
