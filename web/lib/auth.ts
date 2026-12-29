export type Say = { en: string; ms: string };
/** The rules set in Clerk for this site. Clerk checks them again. */
export const SHORTEST = 15;
export const NAME = /^[A-Za-z0-9_-]{4,64}$/, EMAIL = /^[^\s@<>"',;]+@[^\s@<>"',;]+\.[^\s@<>"',;]{2,}$/;
export const ERR = {
  empty: { en: "Fill this in first.", ms: "Sila isi dahulu." }, none: { en: "No account uses that email or username.", ms: "Tiada akaun menggunakan e-mel atau nama pengguna itu." }, wrong: { en: "That password is not right.", ms: "Kata laluan itu salah." },
  google: { en: "This account has no password. Continue with Google instead.", ms: "Akaun ini tiada kata laluan. Teruskan dengan Google." }, code: { en: "That code is not right. Check the newest email.", ms: "Kod itu salah. Semak e-mel yang terbaharu." }, old: { en: "That code has run out. Ask for a new one.", ms: "Kod itu telah tamat tempoh. Minta kod baharu." },
  emailTaken: { en: "That email already has an account. Sign in instead.", ms: "E-mel itu sudah mempunyai akaun. Log masuk sahaja." }, nameTaken: { en: "That username is taken. Try another one.", ms: "Nama pengguna itu telah digunakan. Cuba yang lain." }, email: { en: "Check the email address.", ms: "Semak alamat e-mel itu." },
  name: { en: "Use 4 to 64 letters, numbers, - or _ for the username.", ms: "Gunakan 4 hingga 64 huruf, nombor, - atau _ untuk nama pengguna." }, short: { en: `The password needs at least ${SHORTEST} characters.`, ms: `Kata laluan perlu sekurang-kurangnya ${SHORTEST} aksara.` },
  leaked: { en: "That password has appeared in a data leak on another site, so it is not safe. Choose “Forgot password?” to set a new one, or use a different one.", ms: "Kata laluan itu pernah muncul dalam kebocoran data di laman lain, jadi ia tidak selamat. Pilih “Lupa kata laluan?” untuk menetapkan yang baharu, atau gunakan yang lain." },
  agree: { en: "Tick the box to agree first.", ms: "Tandakan kotak persetujuan dahulu." }, wait: { en: "Too many tries. Wait a minute, then try again.", ms: "Terlalu banyak cubaan. Tunggu seminit, kemudian cuba lagi." }, locked: { en: "This account is locked for an hour after too many wrong tries.", ms: "Akaun ini dikunci selama sejam selepas terlalu banyak cubaan yang salah." },
  offline: { en: "Sign-in could not be reached. Check your connection, then try again.", ms: "Perkhidmatan log masuk tidak dapat dihubungi. Periksa sambungan anda, kemudian cuba lagi." }, other: { en: "These screens cannot finish this sign-in. The standard form can.", ms: "Skrin ini tidak dapat menyelesaikan log masuk ini. Borang biasa boleh." },
} satisfies Record<string, Say>;
export type Why = keyof typeof ERR;

/** Clerk's reason in our words. The Android app has the same list (InAppSignIn.explain). */
export function explain(e: unknown): Why {
  const x = e as { code?: string; status?: number; errors?: { code: string; meta?: { paramName?: string } }[] }, one = x.errors?.[0], code = one?.code ?? x.code ?? "", field = one?.meta?.paramName ?? "";
  if (x.status === 429 || code === "too_many_requests") return "wait";
  if (code === "user_locked") return "locked";
  if (code === "form_identifier_not_found") return "none";
  if (code === "form_password_incorrect" || code === "form_password_or_identifier_incorrect") return "wrong";
  if (code === "strategy_for_user_invalid") return "google";
  if (code === "form_code_incorrect") return "code";
  if (code === "verification_expired" || code === "verification_failed") return "old";
  if (code === "form_password_pwned" || code === "form_password_compromised") return "leaked";
  if (code.startsWith("form_password")) return "short";
  if (code === "form_identifier_exists") return field === "username" ? "nameTaken" : "emailTaken";
  if (field === "username") return "name";
  if (field === "email_address" || field === "identifier") return "email";
  return code === "network_error" || (x.status ?? 0) >= 500 ? "offline" : "other";
}
/** Where to go afterwards: a page of this site, or the account page. Never another site. */
export function goal(search: string, origin: string): string {
  try { const u = new URL(new URLSearchParams(search).get("redirect_url") ?? "/account", origin); return u.origin === origin && !/^\/sign-(in|up)/.test(u.pathname) ? u.pathname + u.search : "/account"; } catch { return "/account"; }
}
