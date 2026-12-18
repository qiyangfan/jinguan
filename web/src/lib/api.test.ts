/* 验证 401 续期、并发合并、失败清态和 access token 内存存储。 */

import { afterEach, beforeEach, describe, expect, it, type Mock, vi } from "vitest";

function jsonResponse(status: number, body: unknown): Promise<Response> {
  return Promise.resolve(
    new Response(JSON.stringify(body), {
      status,
      headers: { "Content-Type": "application/json" },
    }),
  );
}

/** 构造客户端可解码的假 JWT。 */
function b64uJson(o: unknown): string {
  const bytes = new TextEncoder().encode(JSON.stringify(o));
  let bin = "";
  bytes.forEach((b) => (bin += String.fromCharCode(b)));
  return btoa(bin).replace(/\+/g, "-").replace(/\//g, "_").replace(/=+$/, "");
}

function makeJwt(payload: Record<string, unknown>): string {
  return `${b64uJson({ alg: "HS256", typ: "JWT" })}.${b64uJson(payload)}.sig`;
}

async function loadApi() {
  vi.resetModules();
  return import("./api");
}

/** openapi-fetch 将 Request 传给 fetch。 */
function pathOf(input: RequestInfo | URL): string {
  return new URL(input instanceof Request ? input.url : String(input), "http://localhost").pathname;
}

function headersOf(input: RequestInfo | URL, init?: RequestInit): Headers {
  return input instanceof Request ? input.headers : new Headers(init?.headers);
}

function responsePathCount(path: string): number {
  return fetchMock.mock.calls.filter(([input]) => pathOf(input) === path).length;
}

let fetchMock: Mock<typeof fetch>;

beforeEach(() => {
  fetchMock = vi.fn<typeof fetch>();
  vi.stubGlobal("fetch", fetchMock);
});
afterEach(() => vi.unstubAllGlobals());

describe("api 会话链路", () => {
  it("401 单飞:并发 3 个请求只触发一次 /auth/refresh,且全部重放成功", async () => {
    let refreshCount = 0;
    let refreshed = false;
    fetchMock.mockImplementation((input: RequestInfo | URL) => {
      const path = pathOf(input);
      if (path === "/auth/refresh") {
        refreshCount++;
        refreshed = true;
        return jsonResponse(200, { token: makeJwt({ uid: 1, sub: "u1", role: "USER" }) });
      }
      if (path === "/wallet/balance") {
        return refreshed
          ? jsonResponse(200, { subject: "sub-u1", balanceCredits: 5 })
          : jsonResponse(401, { detail: "token 过期" });
      }
      throw new Error("unexpected path: " + path);
    });

    const { client, unwrap } = await loadApi();
    const call = () => unwrap<{ balanceCredits: number }>(client.GET("/wallet/balance"));
    const results = await Promise.all([call(), call(), call()]);

    expect(refreshCount).toBe(1); // 并发 401 只触发一次刷新
    expect(results.map((r) => r.balanceCredits)).toEqual([5, 5, 5]); // 全部重放成功
  });

  it("API 与文件下载并发 401 时共用成功续期并各重试一次", async () => {
    let refreshCount = 0;
    let initialResolve!: () => void;
    let refreshResolve!: (response: Promise<Response>) => void;
    const initialRequests = new Set<string>();
    const bothInitialRequests = new Promise<void>((resolve) => {
      initialResolve = resolve;
    });
    const pendingRefresh = new Promise<Promise<Response>>((resolve) => {
      refreshResolve = resolve;
    });
    fetchMock.mockImplementation(async (input: RequestInfo | URL, init?: RequestInit) => {
      const path = pathOf(input);
      if (path === "/auth/refresh") {
        refreshCount += 1;
        return pendingRefresh;
      }
      if (path === "/wallet/balance" || path === "/admin/services/kongming/projection/export") {
        if (headersOf(input, init).get("Authorization") === "Bearer refreshed") {
          return path === "/wallet/balance"
            ? jsonResponse(200, { subject: "sub-u1", balanceCredits: 5 })
            : Promise.resolve(new Response("data", { status: 200 }));
        }
        initialRequests.add(path);
        if (initialRequests.size === 2) initialResolve();
        return jsonResponse(401, { detail: "token 过期" });
      }
      throw new Error("unexpected path: " + path);
    });

    const { client, unwrap, setAccessToken } = await loadApi();
    const controls = await import("./control-api");
    setAccessToken(makeJwt({ uid: 1, sub: "u1", role: "USER" }));
    const createObjectURL = vi.fn(() => "blob:x");
    const revokeObjectURL = vi.fn();
    vi.stubGlobal("URL", Object.assign(URL, { createObjectURL, revokeObjectURL }));
    vi.spyOn(HTMLAnchorElement.prototype, "click").mockImplementation(() => {});

    const balance = unwrap(client.GET("/wallet/balance"));
    const download = controls.downloadProjection("kongming");
    await bothInitialRequests;
    refreshResolve(jsonResponse(200, { token: "refreshed" }));
    const results = await Promise.allSettled([balance, download]);

    expect(results.map((result) => result.status)).toEqual(["fulfilled", "fulfilled"]);
    expect(refreshCount).toBe(1);
    expect(responsePathCount("/wallet/balance")).toBe(2);
    expect(responsePathCount("/admin/services/kongming/projection/export")).toBe(2);
  });

  it("API 与文件下载共用续期失败结果且不重复请求", async () => {
    let refreshCount = 0;
    let initialResolve!: () => void;
    let refreshResolve!: (response: Promise<Response>) => void;
    const initialRequests = new Set<string>();
    const bothInitialRequests = new Promise<void>((resolve) => {
      initialResolve = resolve;
    });
    const pendingRefresh = new Promise<Promise<Response>>((resolve) => {
      refreshResolve = resolve;
    });
    fetchMock.mockImplementation(async (input: RequestInfo | URL) => {
      const path = pathOf(input);
      if (path === "/auth/refresh") {
        refreshCount += 1;
        return pendingRefresh;
      }
      if (path === "/wallet/balance" || path === "/admin/services/kongming/projection/export") {
        initialRequests.add(path);
        if (initialRequests.size === 2) initialResolve();
        return jsonResponse(401, { detail: "token 过期" });
      }
      throw new Error("unexpected path: " + path);
    });

    const { client, unwrap, setAccessToken } = await loadApi();
    const controls = await import("./control-api");
    setAccessToken(makeJwt({ uid: 1, sub: "u1", role: "USER" }));
    const results = Promise.allSettled([
      unwrap(client.GET("/wallet/balance")),
      controls.downloadProjection("kongming"),
    ]);
    await bothInitialRequests;
    refreshResolve(jsonResponse(401, { detail: "refresh 无效" }));

    const settled = await results;
    expect(settled.every((result) => result.status === "rejected")).toBe(true);
    expect(refreshCount).toBe(1);
    expect(responsePathCount("/wallet/balance")).toBe(1);
    expect(responsePathCount("/admin/services/kongming/projection/export")).toBe(1);
  });

  it("刷新失败:清态回落(广播 sessionCleared),原请求不无限重试", async () => {
    fetchMock.mockImplementation((input: RequestInfo | URL) => {
      const path = pathOf(input);
      if (path === "/auth/refresh") return jsonResponse(401, { detail: "refresh 无效" });
      if (path === "/wallet/balance") return jsonResponse(401, { detail: "token 过期" });
      throw new Error("unexpected path: " + path);
    });

    const { client, unwrap, onSessionCleared, setAccessToken } = await loadApi();
    const onCleared = vi.fn();
    onSessionCleared(onCleared);
    setAccessToken(makeJwt({ uid: 1, sub: "u1", role: "USER" }));

    await expect(unwrap(client.GET("/wallet/balance"))).rejects.toMatchObject({ status: 401 });
    expect(onCleared).toHaveBeenCalledTimes(1); // 清态广播恰好一次
  });

  it("登录 401 属认证端点自身错误:不得触发 /auth/refresh", async () => {
    let refreshCount = 0;
    fetchMock.mockImplementation((input: RequestInfo | URL) => {
      const path = pathOf(input);
      if (path === "/auth/refresh") {
        refreshCount++;
        return jsonResponse(200, { token: makeJwt({ uid: 1, sub: "u1", role: "USER" }) });
      }
      if (path === "/auth/break-glass") return jsonResponse(401, { detail: "denied" });
      throw new Error("unexpected path: " + path);
    });

    const { client, unwrap } = await loadApi();
    await expect(unwrap(client.POST("/auth/break-glass"))).rejects.toMatchObject({ status: 401 });
    expect(refreshCount).toBe(0);
  });

  it("重放后仍 401:熔断(不再第二次刷新)并清态回落", async () => {
    let refreshCount = 0;
    let balanceCalls = 0;
    fetchMock.mockImplementation((input: RequestInfo | URL) => {
      const path = pathOf(input);
      if (path === "/auth/refresh") {
        refreshCount++;
        return jsonResponse(200, { token: makeJwt({ uid: 1, sub: "u1", role: "USER" }) });
      }
      if (path === "/wallet/balance") {
        balanceCalls++;
        return jsonResponse(401, { detail: "denied" });
      }
      throw new Error("unexpected path: " + path);
    });

    const { client, unwrap, onSessionCleared, setAccessToken } = await loadApi();
    const onCleared = vi.fn();
    onSessionCleared(onCleared);
    setAccessToken(makeJwt({ uid: 1, sub: "u1", role: "USER" }));

    await expect(unwrap(client.GET("/wallet/balance"))).rejects.toMatchObject({ status: 401 });
    expect(refreshCount).toBe(1); // 恰一次刷新
    expect(balanceCalls).toBe(2); // 原始 + 重放各一次,无二次循环
    expect(onCleared).toHaveBeenCalledTimes(1); // 重放仍 401 → 清态回落
  });

  it("access 仅内存:清态后的请求不携带 Authorization 头", async () => {
    let lastAuthHeader: string | null = null;
    fetchMock.mockImplementation((input: RequestInfo | URL) => {
      const path = pathOf(input);
      if (path === "/wallet/balance") {
        lastAuthHeader = headersOf(input).get("Authorization");
        return jsonResponse(401, { detail: "denied" });
      }
      if (path === "/auth/refresh") return jsonResponse(401, { detail: "refresh 无效" });
      throw new Error("unexpected path: " + path);
    });

    const { client, unwrap, setAccessToken, clearAccessToken } = await loadApi();
    setAccessToken(makeJwt({ uid: 1, sub: "u1", role: "USER" }));
    await unwrap(client.GET("/wallet/balance")).catch(() => undefined);
    expect(lastAuthHeader).toMatch(/^Bearer /);

    clearAccessToken();
    await unwrap(client.GET("/wallet/balance")).catch(() => undefined);
    expect(lastAuthHeader).toBeNull(); // 内存态已清,无凭证外泄(Headers.get 无头即 null)
  });
});
