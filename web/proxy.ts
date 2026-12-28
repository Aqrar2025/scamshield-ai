import { clerkMiddleware } from "@clerk/nextjs/server";

// Only pages and routes that use an account go through Clerk. Everything else, the checker included, never talks to it on the server.
export default clerkMiddleware();
export const config = { matcher: ["/account(.*)", "/sign-in(.*)", "/sign-up(.*)", "/api/(opinion|checkout|portal|account)(.*)"] };
