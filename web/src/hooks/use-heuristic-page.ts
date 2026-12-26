import { useState } from "react";

/**
 * 无总数接口的分页状态：内部页码从 0 开始，分页组件从 1 开始。
 * API 不返回总数，满页即按可能还有下一页多探一页；总页数由调用点传入当前页行数估算。
 */
export function useHeuristicPage(pageSize: number) {
  const [page, setPage] = useState(0);
  /** 满页多探一页：返回给定行数下的页数估计。 */
  const pageCountFor = (length: number) => page + 1 + (length >= pageSize ? 1 : 0);
  return { page, setPage, pageCountFor };
}
