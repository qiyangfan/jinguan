import { useQueryClient } from "@tanstack/react-query";
import { useState } from "react";

import { errorDetail } from "@/lib/api";

/**
 * 控制台页共用的变更反馈三连：成功时清错、置成功提示并失效指定缓存，失败时清成功提示、写错误详情。
 * 提示文案与消失时机由调用点决定，本 hook 只统一状态流转。
 */
export function useMutationFeedback(...invalidateKeys: string[][]) {
  const queryClient = useQueryClient();
  const [error, setError] = useState("");
  const [success, setSuccess] = useState("");

  const succeed = (message: string) => {
    setError("");
    setSuccess(message);
    for (const queryKey of invalidateKeys) {
      void queryClient.invalidateQueries({ queryKey });
    }
  };
  const fail = (err: unknown) => {
    setSuccess("");
    setError(errorDetail(err));
  };

  return { error, success, succeed, fail };
}
