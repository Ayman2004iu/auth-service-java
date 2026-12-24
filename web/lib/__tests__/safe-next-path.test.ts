import { describe, expect, it } from "vitest";
import { safeNextPath } from "../safe-next-path";

describe("safeNextPath", () => {
  it("keeps paths on this site", () => {
    expect(safeNextPath("/account/security")).toBe("/account/security");
    expect(safeNextPath("/account?tab=1#top")).toBe("/account?tab=1#top");
  });

  it.each([
    undefined,
    "",
    "account",
    "https://other.example/",
    "//other.example",
    "/\\other.example",
    "/\t/other.example",
    "/\n/other.example",
    "/.//other.example",
    "/..//other.example",
  ])("falls back to the account page for %j", (value) => {
    expect(safeNextPath(value)).toBe("/account");
  });
});
