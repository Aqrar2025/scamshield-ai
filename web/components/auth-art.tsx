"use client";
import { useEffect, useRef, useState } from "react";

export const SHIELD = "M50 2C64 13 80 20 97 22c3 40-12 72-47 92C15 94 0 62 3 22 20 20 36 13 50 2z";
/** From the outside in, so each one is drawn on top of the one before it. */
const RIPPLES = [["#0A2580", 700], ["#0C3BC4", 530], ["#0B5FFF", 385], ["#2E93FF", 268], ["#6CCBFF", 184], ["#061339", 132]] as const;

/**
 * The picture behind signing in: our shield with ripples in its own shape around it. The padlock snaps shut, the ripples spread, and then
 * the shield glides to a new place for every step, with the ripples trailing after it. All of it is decoration.
 */
export function AuthArt({ step }: { step: string }) {
  const [pulse, setPulse] = useState(0), first = useRef(true);
  useEffect(() => { if (first.current) { first.current = false; return; } setPulse((n) => n + 1); }, [step]);
  return (
    <div className="auth-art" aria-hidden="true">
      {RIPPLES.map(([fill, size], i) => <svg key={fill} className="ripple" viewBox="0 0 100 116" style={{ width: size, "--i": RIPPLES.length - 1 - i } as React.CSSProperties}><path d={SHIELD} fill={fill} /></svg>)}
      <svg key={pulse} className="ripple pulse" viewBox="0 0 100 116" style={{ width: 150 }}><path d={SHIELD} fill="none" stroke="#CFE6FF" strokeWidth="1.6" /></svg>
      <svg className="ripple core" viewBox="0 0 100 116">
        <defs><linearGradient id="af" x1="0" y1="0" x2=".5" y2="1"><stop offset="0" stopColor="#CFE0FF" /><stop offset=".45" stopColor="#4C8BFF" /><stop offset="1" stopColor="#0B5FFF" /></linearGradient><linearGradient id="ap" x1="0" y1="0" x2="0" y2="1"><stop offset="0" stopColor="#1A3FD6" /><stop offset="1" stopColor="#0A1C8C" /></linearGradient><linearGradient id="al" x1="0" y1="0" x2="0" y2="1"><stop offset="0" stopColor="#FFF" /><stop offset="1" stopColor="#B9D3FF" /></linearGradient></defs>
        <path fill="url(#af)" d={SHIELD} /><path fill="url(#ap)" d="M50 15c11 8 23 13 36 15.500 1 30-10 54-36 70.500C24 84.500 13 60.500 14 30.500 27 28 39 23 50 15z" />
        <path className="shackle" fill="none" stroke="#EAF2FF" strokeWidth="7.500" d="M38 56V45a12 12 0 0 1 24 0v11" /><rect x="30" y="52" width="40" height="32" rx="6" fill="url(#al)" /><path fill="#0A1C8C" d="M50 61a5 5 0 0 1 2.600 9.300l1.400 7.200h-8l1.400-7.200A5 5 0 0 1 50 61z" />
      </svg>
    </div>
  );
}
