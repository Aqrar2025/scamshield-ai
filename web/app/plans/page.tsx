import type { Metadata } from "next";
import { PlanButton } from "@/components/plan-button";
import { OPINIONS, PRICE } from "@/lib/plans";
import { isTest, paymentsOn } from "@/lib/stripe";

export const metadata: Metadata = { title: "Plans", description: "Checking is free. Plus adds more second opinions from scam.ai." };
export const revalidate = 300;

export default function Plans() {
  const open = paymentsOn();
  return (
    <section className="page"><div className="wrap">
      <h1>Checking is free. It always will be.</h1>
      <p className="intro">You never have to pay to find out whether a message looks like a scam. Plus pays for more second opinions, which cost us money each time.</p>
      {open && isTest() && <p className="notice">Payments are in test mode. No real card is charged.</p>}
      <div className="plans">
        <div>
          <h2>Free</h2><p className="price"><b>RM0</b></p>
          <ul><li>Unlimited checks in your browser</li><li>The reasons, in English and Malay</li><li>What to do next, and who to call</li><li>{OPINIONS.free} second opinions a month with a free account</li></ul>
          <PlanButton plan="free" open={open} />
        </div>
        <div className="plus">
          <h2>Plus</h2><p className="price"><b>{PRICE}</b> a month</p>
          <ul><li>Everything in Free</li><li>{OPINIONS.plus} second opinions a month from scam.ai</li><li>Cancel any time and keep it until the month ends</li></ul>
          <PlanButton plan="plus" open={open} />
        </div>
      </div>
      <h2>What is a second opinion?</h2>
      <p>scam.ai is a separate company with its own scam detector. When you ask, our server sends it the text and adds its answer to ours. It can raise a score, but never lower one. A check it cannot answer does not count against your month.</p>
      <p>All ScamShield users share a daily limit for scam.ai, so on a busy day you may have to wait until tomorrow.</p>
    </div></section>
  );
}
