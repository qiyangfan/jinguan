/* 登录页只保留统一身份入口；未配置统一身份时不展示本地账密。 */

import { useEffect, useState } from "react";

import { ErrorAlert } from "@/components/error-alert";
import { Button } from "@/components/ui/button";
import { Card, CardContent, CardDescription, CardHeader, CardTitle } from "@/components/ui/card";

export default function LoginPage() {
  const [state, setState] = useState<"checking" | "enabled" | "disabled" | "error">("checking");
  const [checkAttempt, setCheckAttempt] = useState(0);

  useEffect(() => {
    let cancelled = false;
    void (async () => {
      try {
        const response = await fetch("/auth/oidc/enabled");
        if (!response.ok) {
          throw new Error("登录配置检查请求失败");
        }
        const data: unknown = await response.json();
        if (
          typeof data !== "object" ||
          data === null ||
          !("enabled" in data) ||
          typeof data.enabled !== "boolean"
        ) {
          throw new Error("登录配置检查响应无效");
        }
        if (!cancelled) setState(data.enabled ? "enabled" : "disabled");
      } catch {
        if (!cancelled) setState("error");
      }
    })();
    return () => {
      cancelled = true;
    };
  }, [checkAttempt]);

  return (
    <div className="flex min-h-screen items-center justify-center bg-background px-4 pb-[max(1rem,env(safe-area-inset-bottom))]">
      <Card className="w-full max-w-sm">
        <CardHeader>
          <CardTitle as="h2" className="text-primary">
            锦官 · 控制面
          </CardTitle>
          <CardDescription>使用公司统一身份登录；锦官不保存密码。</CardDescription>
        </CardHeader>
        <CardContent className="space-y-4">
          {state === "checking" && (
            <p className="text-sm text-muted-foreground">正在检查登录配置…</p>
          )}
          {state === "enabled" && (
            <Button asChild className="h-11 w-full">
              <a href="/auth/oidc/start">使用统一身份登录</a>
            </Button>
          )}
          {state === "disabled" && (
            <p className="text-sm text-destructive">
              统一身份未配置，请联系运维；统一身份不可用时无法新建登录。
            </p>
          )}
          {state === "error" && (
            <div className="space-y-2">
              <ErrorAlert text="无法检查登录配置，请确认服务连接后重试。" />
              <Button
                variant="outline"
                className="h-11 w-full"
                onClick={() => {
                  setState("checking");
                  setCheckAttempt((n) => n + 1);
                }}
              >
                重试
              </Button>
            </div>
          )}
        </CardContent>
      </Card>
    </div>
  );
}
