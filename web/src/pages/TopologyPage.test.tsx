import { screen, waitFor } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { beforeEach, describe, expect, it, vi } from "vitest";

import {
  fetchPresets,
  fetchTopology,
  saveTopology,
  type TopologyPayload,
} from "@/lib/topology-api";
import { renderWithQuery } from "@/test/render";

import TopologyPage from "./TopologyPage";

vi.mock("@/lib/topology-api", async (importOriginal) => {
  const actual = await importOriginal<typeof import("@/lib/topology-api")>();
  return {
    ...actual,
    fetchPresets: vi.fn(),
    fetchTopology: vi.fn(),
    saveTopology: vi.fn(),
  };
});

const TOPOLOGY: TopologyPayload = {
  providers: [
    {
      name: "deepseek",
      adapter: "deepseek",
      base_url: "https://api.deepseek.com",
      keys: [{ env: "DEEPSEEK_API_KEY", weight: 1 }],
      weight: 1,
      priority: 0,
    },
  ],
  model_routes: {
    "deepseek-chat": [{ provider: "deepseek", model: "deepseek-chat", priority: 0, weight: 1 }],
  },
  models: [],
};

beforeEach(() => {
  vi.clearAllMocks();
  vi.mocked(fetchTopology).mockResolvedValue(TOPOLOGY);
  vi.mocked(fetchPresets).mockResolvedValue({ presets: [] });
});

describe("TopologyPage", () => {
  it("加载后渲染供应商列表", async () => {
    renderWithQuery(<TopologyPage />);

    expect(await screen.findByText("供应商(1)")).toBeInTheDocument();
    expect(screen.getAllByText("deepseek").length).toBeGreaterThan(0);
    expect(screen.getAllByText("https://api.deepseek.com").length).toBeGreaterThan(0);
  });

  it("加载失败时展示错误提示", async () => {
    vi.mocked(fetchTopology).mockRejectedValue(new Error("拓扑加载失败"));
    renderWithQuery(<TopologyPage />);

    expect(await screen.findByRole("alert")).toHaveTextContent("拓扑加载失败");
  });

  it("保存期间继续编辑时保留新草稿和未保存状态", async () => {
    const user = userEvent.setup();
    let resolveSave!: (etag: string) => void;
    vi.mocked(saveTopology).mockImplementation(
      () =>
        new Promise((resolve) => {
          resolveSave = resolve;
        }),
    );
    renderWithQuery(<TopologyPage />);

    await screen.findByText("供应商(1)");
    await user.click(screen.getByRole("button", { name: "编辑 deepseek" }));
    await user.clear(screen.getByLabelText("官方端点(Base URL)"));
    await user.type(screen.getByLabelText("官方端点(Base URL)"), "https://api.deepseek.com/v1");
    await user.click(screen.getByRole("button", { name: "保存修改" }));
    await user.click(screen.getByRole("button", { name: "保存整包拓扑" }));

    await user.click(screen.getByRole("button", { name: "编辑 deepseek" }));
    await user.clear(screen.getByLabelText("官方端点(Base URL)"));
    await user.type(screen.getByLabelText("官方端点(Base URL)"), "https://api.deepseek.com/v2");
    await user.click(screen.getByRole("button", { name: "保存修改" }));
    await waitFor(() => expect(saveTopology).toHaveBeenCalledTimes(1));
    resolveSave("etag-saved");

    expect(await screen.findByLabelText("存在未保存修改")).toBeInTheDocument();
    expect(screen.getByText("https://api.deepseek.com/v2")).toBeInTheDocument();
  });

  it("没有并发编辑时保存成功会清除未保存状态", async () => {
    const user = userEvent.setup();
    vi.mocked(saveTopology).mockResolvedValue("etag-saved");
    renderWithQuery(<TopologyPage />);

    await screen.findByText("供应商(1)");
    await user.click(screen.getByRole("button", { name: "编辑 deepseek" }));
    await user.clear(screen.getByLabelText("官方端点(Base URL)"));
    await user.type(screen.getByLabelText("官方端点(Base URL)"), "https://api.deepseek.com/v1");
    await user.click(screen.getByRole("button", { name: "保存修改" }));
    await user.click(screen.getByRole("button", { name: "保存整包拓扑" }));

    await waitFor(() => expect(screen.queryByLabelText("存在未保存修改")).not.toBeInTheDocument());
  });

  it("删除路由候选和能力声明前需要确认", async () => {
    const user = userEvent.setup();
    vi.mocked(fetchTopology).mockResolvedValue({
      ...TOPOLOGY,
      models: [
        {
          provider: "deepseek",
          model: "deepseek-chat",
          drop_params: [],
          thinking_lock: false,
          max_output_tokens: 0,
        },
      ],
    });
    renderWithQuery(<TopologyPage />);

    await screen.findByText("供应商(1)");
    await user.click(screen.getByRole("button", { name: "删除该候选" }));
    expect(screen.getByRole("alertdialog")).toHaveTextContent(
      "将从路由 deepseek-chat 中移除候选 deepseek/deepseek-chat",
    );
    await user.click(screen.getByRole("button", { name: "取消" }));
    expect(screen.getByRole("button", { name: "删除该候选" })).toBeInTheDocument();

    await user.click(screen.getByRole("button", { name: "删除该候选" }));
    await user.click(screen.getByRole("button", { name: "删除" }));
    expect(screen.queryByRole("button", { name: "删除该候选" })).not.toBeInTheDocument();

    await user.click(screen.getByRole("button", { name: "删除该能力" }));
    expect(screen.getByRole("alertdialog")).toHaveTextContent(
      "将从能力目录中移除 deepseek/deepseek-chat",
    );
    await user.click(screen.getByRole("button", { name: "删除" }));
    expect(screen.queryByRole("button", { name: "删除该能力" })).not.toBeInTheDocument();
  });
});
