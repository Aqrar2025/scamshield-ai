import { clerkMiddleware } from "@clerk/nextjs/server";

// Only pages and routes that use an account go through Clerk. Everything else, the checker included, never talks to it on the server.
export default clerkMiddleware();
// "/__clerk" is where Clerk’s own script and sign-in requests pass through this site. Clerk needs that on a vercel.app address.
export const config = { matcher: ["/__clerk/(.*)", "/account(.*)", "/sign-in(.*)", "/sign-up(.*)", "/api/(opinion|checkout|portal|account)(.*)"] };
