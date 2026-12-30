import "server-only";
/** Anything that is not clearly a live key is treated as a test key. */
export const isTest = () => !/_live_/.test(process.env.STRIPE_SECRET_KEY ?? "");
export const stripeReady = () => !!process.env.STRIPE_SECRET_KEY && !!process.env.STRIPE_WEBHOOK_SECRET;
/**
 * Whether this person can buy Plus and Pro. While STRIPE_TESTERS names someone, only they can, also with live keys, so that the owner can
 * try a real payment first. Without it, live keys sell to everyone and test keys to nobody: a test card costs nothing.
 */
export const paymentsOn = (userId?: string) => {
  const few = (process.env.STRIPE_TESTERS ?? "").split(",").map((t) => t.trim()).filter(Boolean);
  return stripeReady() && (few.length ? !!userId && few.includes(userId) : !isTest());
};
