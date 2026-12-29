import { clerkMiddleware } from "@clerk/nextjs/server";

// Live sign-in on a vercel.app address goes through this site: Clerk's script and requests use /__clerk, and this passes them on.
const live = (process.env.NEXT_PUBLIC_CLERK_PUBLISHABLE_KEY ?? "").startsWith("pk_live_");

// Only pages and routes that use an account go through Clerk. Everything else, the checker included, never talks to it on the server.
// The app's own routes, /api/app/*, are left out on purpose: they use the app's key (lib/phone.ts), not a Clerk session.
export default clerkMiddleware({ frontendApiProxy: { enabled: live } });
export const config = { matcher: ["/__clerk/:path*", "/account(.*)", "/connect(.*)", "/checkout(.*)", "/admin(.*)", "/sign-in(.*)", "/sign-up(.*)", "/api/(opinion|checkout|portal|account|connect|dashboard|activity|report|admin)(.*)"] };
