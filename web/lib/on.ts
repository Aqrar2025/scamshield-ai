import "server-only";
/** Anything that is not clearly a live key is treated as a test key. */
export const isTest = () => !/_live_/.test(process.env.STRIPE_SECRET_KEY ?? "");
export const stripeReady = () => !!process.env.STRIPE_SECRET_KEY && !!process.env.STRIPE_WEBHOOK_SECRET;
/** Whether this person can buy Plus and Pro. With test keys only the testers can: a test card costs nothing, so on the live site anyone could otherwise give themselves Pro. */
export const paymentsOn = (userId?: string) => stripeReady() && (!isTest() || (!!userId && (process.env.STRIPE_TESTERS ?? "").split(",").some((t) => t.trim() === userId)));
