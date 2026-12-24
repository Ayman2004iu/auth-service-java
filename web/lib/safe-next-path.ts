const BASE = "http://portal.invalid";
const FALLBACK = "/account";

/** Returns `nextPath` only when it stays on this site, otherwise the account page. */
export function safeNextPath(nextPath: string | undefined): string {
  if (typeof nextPath !== "string" || !nextPath.startsWith("/")) return FALLBACK;
  // Browsers read a backslash as "/" and drop tabs and newlines inside URLs.
  if (/[\\\u0000-\u001f\u007f]/.test(nextPath)) return FALLBACK;

  const url = new URL(nextPath, BASE);
  if (url.origin !== BASE || url.pathname.startsWith("//")) return FALLBACK;
  return url.pathname + url.search + url.hash;
}
