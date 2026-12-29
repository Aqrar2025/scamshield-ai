import "server-only";
/** Whether Plus and Pro can be bought. */
export const paymentsOn = () => !!process.env.STRIPE_SECRET_KEY && !!process.env.STRIPE_WEBHOOK_SECRET;
