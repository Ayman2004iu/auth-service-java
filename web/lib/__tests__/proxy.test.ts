import { afterEach, beforeAll, beforeEach, describe, expect, it, vi } from "vitest";
import { NextRequest } from "next/server";
import { SESSION_COOKIE_NAME } from "../session-cookie-name";

vi.hoisted(() => {
  process.env.SESSION_SECRET = "unit-test-session-secret-0123456789abcdef";
  process.env.AUTH_API_URL = "http://auth.test";
});

import { proxy } from "../../proxy";
import { sealSession, unsealSession } from "../session";

const fetchMock = vi.fn();
let sealed: string;

function jwt(expSeconds: number): string {
  const encode = (value: object) => Buffer.from(JSON.stringify(value)).toString("base64url");
  return `${encode({ alg: "HS256" })}.${encode({ sub: "42", email: "user@example.com", exp: expSeconds })}.sig`;
}

function errorResponse(status: number, error: string): Response {
  return new Response(JSON.stringify({ success: false, error }), { status });
}

function visitAccount() {
  return proxy(
    new NextRequest("http://portal.test/account", {
      headers: { cookie: `${SESSION_COOKIE_NAME}=${sealed}` },
    }),
  );
}

function expectPageServedWithSessionUntouched(response: Response) {
  expect(response.headers.get("location")).toBeNull();
  expect(response.headers.get("x-middleware-next")).toBe("1");
  expect(response.headers.get("set-cookie")).toBeNull();
}

describe("proxy silent refresh", () => {
  beforeAll(async () => {
    sealed = await sealSession({
      accessToken: "expired",
      refreshToken: "refresh-1",
      accessTokenExpiresAtMs: Date.now() - 1000,
      userId: 42,
      email: "user@example.com",
    });
  });

  beforeEach(() => {
    vi.stubGlobal("fetch", fetchMock);
    vi.spyOn(console, "error").mockImplementation(() => undefined);
  });

  afterEach(() => {
    fetchMock.mockReset();
    vi.unstubAllGlobals();
    vi.restoreAllMocks();
  });

  it("stores the rotated pair in the session cookie", async () => {
    const exp = Math.floor(Date.now() / 1000) + 900;
    fetchMock.mockResolvedValue(
      new Response(JSON.stringify({ token: jwt(exp), tokenType: "Bearer", refreshToken: "refresh-2" })),
    );

    const response = await visitAccount();

    const cookie = response.cookies.get(SESSION_COOKIE_NAME)!.value;
    expect((await unsealSession(cookie)).refreshToken).toBe("refresh-2");
  });

  it("clears the session and redirects to login when the refresh token is rejected with 401", async () => {
    fetchMock.mockResolvedValue(errorResponse(401, "Invalid credentials"));

    const response = await visitAccount();

    expect(response.headers.get("location")).toBe("http://portal.test/login?next=%2Faccount");
    expect(response.cookies.get(SESSION_COOKIE_NAME)?.value).toBe("");
  });

  it("keeps the session when a parallel request already rotated the token (409)", async () => {
    fetchMock.mockResolvedValue(errorResponse(409, "Refresh already in progress"));

    expectPageServedWithSessionUntouched(await visitAccount());
  });

  it.each([429, 500, 502, 503])("keeps the session when the backend answers %i", async (status) => {
    fetchMock.mockResolvedValue(errorResponse(status, "Unavailable"));

    expectPageServedWithSessionUntouched(await visitAccount());
  });

  it("keeps the session when the backend is unreachable", async () => {
    fetchMock.mockRejectedValue(new TypeError("fetch failed"));

    expectPageServedWithSessionUntouched(await visitAccount());
  });
});
