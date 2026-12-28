/* 管理供应商、模型路由和能力目录；保存时整包替换。密钥只保存环境变量名。 */
/* 草稿状态机、校验规则、载荷转换与预设分组收编在 features/topology-draft 模块，页面只做编排。 */

import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { Plus, RefreshCw, Trash2 } from "lucide-react";
import { type FormEvent, useReducer, useRef, useState } from "react";

import { BottomSheetContent } from "@/components/bottom-sheet-dialog";
import { ErrorAlert } from "@/components/error-alert";
import { FormRow } from "@/components/form-row";
import { PageHeader } from "@/components/page-header";
import {
  AlertDialog,
  AlertDialogAction,
  AlertDialogCancel,
  AlertDialogContent,
  AlertDialogDescription,
  AlertDialogFooter,
  AlertDialogHeader,
  AlertDialogTitle,
} from "@/components/ui/alert-dialog";
import { Badge } from "@/components/ui/badge";
import { Button } from "@/components/ui/button";
import { Card, CardContent, CardDescription, CardHeader, CardTitle } from "@/components/ui/card";
import { Input } from "@/components/ui/input";
import {
  Select,
  SelectContent,
  SelectItem,
  SelectTrigger,
  SelectValue,
} from "@/components/ui/select";
import {
  Sheet,
  SheetDescription,
  SheetFooter,
  SheetHeader,
  SheetTitle,
} from "@/components/ui/sheet";
import { Skeleton } from "@/components/ui/skeleton";
import { toPayload } from "@/features/topology-draft/convert";
import {
  providerDeleteBlockedHint,
  providerEditFromDef,
} from "@/features/topology-draft/operations";
import { mergeByVendor } from "@/features/topology-draft/presets";
import {
  type DraftAction,
  draftReducer,
  initialDraftState,
  isRevisionCurrent,
} from "@/features/topology-draft/state";
import {
  type Draft,
  EMPTY_EDIT,
  type PendingDelete,
  type ProviderEdit,
} from "@/features/topology-draft/types";
import { submitBlockedHint, validateDraft } from "@/features/topology-draft/validate";
import { errorDetail } from "@/lib/api";
import {
  ADAPTER_LABELS,
  ADAPTERS,
  fetchPresets,
  fetchTopology,
  saveTopology,
  type TopologyPayload,
} from "@/lib/topology-api";

export default function TopologyPage() {
  const queryClient = useQueryClient();
  const topology = useQuery({ queryKey: ["topology"], queryFn: fetchTopology });
  const presets = useQuery({ queryKey: ["topology-presets"], queryFn: fetchPresets });
  const presetVendors = mergeByVendor(presets.data?.presets ?? []);

  const [draftState, dispatch] = useReducer(draftReducer, null, initialDraftState);
  const draft = draftState.draft;
  const dirty = draftState.dirty;
  const [saveError, setSaveError] = useState("");
  const [etag, setEtag] = useState("");
  const draftRevision = useRef(0);

  const [edit, setEdit] = useState<ProviderEdit | null>(null);
  const [pendingDelete, setPendingDelete] = useState<PendingDelete>(null);
  const [deleteBlocked, setDeleteBlocked] = useState("");

  // 查询数据变化时同步草稿，保留未保存的编辑。
  const [hydratedFrom, setHydratedFrom] = useState<TopologyPayload | null>(topology.data ?? null);
  if (topology.data && topology.data !== hydratedFrom) {
    setHydratedFrom(topology.data);
    if (!dirty) {
      dispatch({ type: "hydrate", payload: topology.data });
    }
  }

  /** 统一草稿变更入口：修订号自增、标记未保存并清除历史保存错误。 */
  function mutate(action: DraftAction) {
    draftRevision.current += 1;
    dispatch(action);
    setSaveError("");
  }

  const save = useMutation({
    mutationFn: ({ submittedDraft }: { submittedDraft: Draft; revision: number }) => {
      const err = validateDraft(submittedDraft);
      if (err !== "") {
        throw new Error(err);
      }
      return saveTopology(toPayload(submittedDraft));
    },
    onSuccess: (newEtag, submitted) => {
      setEtag(newEtag);
      setSaveError("");
      if (isRevisionCurrent(draftRevision.current, submitted.revision)) {
        dispatch({ type: "markClean" });
        void queryClient.invalidateQueries({ queryKey: ["topology"] });
      }
    },
    onError: (err) => {
      setSaveError(errorDetail(err));
    },
  });

  function submitProvider(e: FormEvent) {
    e.preventDefault();
    if (!edit || !draft || submitBlockedHint(edit, draft) !== "") {
      return;
    }
    mutate({ type: "applyProviderEdit", edit });
    setEdit(null);
  }

  function requestDeleteProvider(name: string) {
    if (!draft) {
      return;
    }
    const hint = providerDeleteBlockedHint(draft, name);
    if (hint !== "") {
      setDeleteBlocked(hint);
      return;
    }
    setPendingDelete({ type: "provider", value: name });
  }

  function confirmDeleteProvider() {
    if (pendingDelete?.type !== "provider") {
      return;
    }
    const name = pendingDelete.value;
    setPendingDelete(null);
    mutate({ type: "removeProvider", name });
  }

  if (topology.isPending) {
    return (
      <section className="space-y-4">
        <PageHeader title="渠道拓扑" description="供应商 · 模型路由 · 能力目录(整包下发至数据面)" />
        <Skeleton className="h-40 w-full" />
        <Skeleton className="h-64 w-full" />
      </section>
    );
  }

  if (topology.isError || draft === null) {
    return (
      <section className="space-y-4">
        <PageHeader title="渠道拓扑" />
        <ErrorAlert {...(topology.isError ? { text: errorDetail(topology.error) } : {})} />
      </section>
    );
  }

  return (
    <section className="space-y-4">
      <PageHeader
        title="渠道拓扑"
        description="供应商 · 模型路由 · 能力目录(整包下发至数据面)"
        actions={
          <>
            {dirty && (
              <Badge variant="secondary" aria-label="存在未保存修改">
                未保存
              </Badge>
            )}
            <Button className="h-11 md:h-9" onClick={() => setEdit(EMPTY_EDIT)}>
              <Plus className="mr-1 size-4" />
              添加供应商
            </Button>
          </>
        }
      />

      {saveError && <p className="text-sm text-destructive">{saveError}</p>}
      <p className="text-2xs text-muted-foreground">
        当前下发指纹(ETag):{etag || "保存后显示"} · 保存即整包替换并经拉取循环热更新至 muniu
      </p>

      <Card>
        <CardHeader>
          <CardTitle>供应商({draft.providers.length})</CardTitle>
          <CardDescription>
            上游渠道定义;key 只填环境变量引用名,真实密钥由各 muniu 副本自行解析,绝不明文入库
          </CardDescription>
        </CardHeader>
        <CardContent className="grid gap-3 md:grid-cols-2">
          {draft.providers.map((p) => (
            <div key={p.name} className="rounded-lg border bg-background p-3">
              <div className="flex items-center justify-between gap-2">
                <div className="min-w-0">
                  <div className="flex items-center gap-2">
                    <span className="truncate font-medium">{p.name}</span>
                    <Badge variant="outline">{ADAPTER_LABELS[p.adapter] ?? p.adapter}</Badge>
                  </div>
                  <p className="truncate text-2xs text-muted-foreground">{p.base_url}</p>
                </div>
                <div className="flex shrink-0 items-center gap-1">
                  <Button
                    variant="ghost"
                    size="icon"
                    className="size-11 md:size-9"
                    aria-label={`编辑 ${p.name}`}
                    onClick={() => setEdit(providerEditFromDef(p))}
                  >
                    <RefreshCw className="size-4" />
                  </Button>
                  <Button
                    variant="ghost"
                    size="icon"
                    className="size-11 md:size-9"
                    aria-label={`删除 ${p.name}`}
                    onClick={() => requestDeleteProvider(p.name)}
                  >
                    <Trash2 className="size-4" />
                  </Button>
                </div>
              </div>
              <p className="mt-2 truncate text-2xs text-muted-foreground">
                env:{p.keys.map((k) => k.env).join("、")} · weight {p.weight} · priority{" "}
                {p.priority}
              </p>
            </div>
          ))}
          {draft.providers.length === 0 && (
            <p className="text-sm text-muted-foreground">
              尚未配置供应商——点击右上角「添加供应商」,从官方预设一键回填开始。
            </p>
          )}
        </CardContent>
      </Card>

      <Card>
        <CardHeader className="flex-row items-start justify-between space-y-0">
          <div className="space-y-1.5">
            <CardTitle>模型路由({draft.routes.length})</CardTitle>
            <CardDescription>对外别名 → 候选供应商模型;别名即客户端请求的 model 名</CardDescription>
          </div>
          <Button
            variant="outline"
            size="sm"
            className="h-11 shrink-0 px-4 md:h-8"
            onClick={() => mutate({ type: "addRoute" })}
          >
            <Plus className="mr-1 size-4" />
            新增别名
          </Button>
        </CardHeader>
        <CardContent className="space-y-4">
          {draft.routes.map((entry, ri) => (
            <div key={`${entry.alias}-${ri}`} className="rounded-lg border p-3">
              <div className="flex items-center gap-2">
                <Input
                  value={entry.alias}
                  onChange={(e) =>
                    mutate({ type: "updateRouteAlias", routeIndex: ri, alias: e.target.value })
                  }
                  className="min-w-0 flex-1 md:w-48 md:flex-none"
                  aria-label="路由别名"
                  placeholder="别名,如 deepseek-chat"
                />
                <Button
                  variant="ghost"
                  size="icon"
                  className="size-11 shrink-0 md:size-9"
                  aria-label={`删除别名 ${entry.alias}`}
                  onClick={() => setPendingDelete({ type: "route", value: entry.alias })}
                >
                  <Trash2 className="size-4" />
                </Button>
              </div>
              <div className="mt-3 space-y-2">
                {entry.candidates.map((c, ci) => (
                  <div
                    key={ci}
                    className="grid grid-cols-2 gap-2 rounded-lg border bg-background p-2.5 [&>*]:min-w-0 md:grid-cols-[1.2fr_1.5fr_5rem_5rem_auto] md:rounded-none md:border-0 md:bg-transparent md:p-0"
                  >
                    <Select
                      value={c.provider}
                      onValueChange={(v) =>
                        mutate({
                          type: "updateCandidate",
                          routeIndex: ri,
                          candidateIndex: ci,
                          field: "provider",
                          value: v,
                        })
                      }
                    >
                      <SelectTrigger aria-label="候选供应商" className="max-md:col-span-2">
                        <SelectValue placeholder="选择供应商" />
                      </SelectTrigger>
                      <SelectContent>
                        {draft.providers.map((p) => (
                          <SelectItem key={p.name} value={p.name}>
                            {p.name}
                          </SelectItem>
                        ))}
                      </SelectContent>
                    </Select>
                    <Input
                      value={c.model}
                      onChange={(e) =>
                        mutate({
                          type: "updateCandidate",
                          routeIndex: ri,
                          candidateIndex: ci,
                          field: "model",
                          value: e.target.value,
                        })
                      }
                      className="max-md:col-span-2"
                      placeholder="上游模型 ID"
                      aria-label="上游模型"
                    />
                    <Input
                      value={c.priority}
                      onChange={(e) =>
                        mutate({
                          type: "updateCandidate",
                          routeIndex: ri,
                          candidateIndex: ci,
                          field: "priority",
                          value: e.target.value,
                        })
                      }
                      inputMode="numeric"
                      aria-label="优先级"
                      placeholder="优先级"
                    />
                    <Input
                      value={c.weight}
                      onChange={(e) =>
                        mutate({
                          type: "updateCandidate",
                          routeIndex: ri,
                          candidateIndex: ci,
                          field: "weight",
                          value: e.target.value,
                        })
                      }
                      inputMode="numeric"
                      aria-label="权重"
                      placeholder="权重"
                    />
                    <Button
                      variant="ghost"
                      size="icon"
                      aria-label="删除该候选"
                      className="size-11 max-md:col-span-2 max-md:justify-self-end md:size-9"
                      onClick={() =>
                        setPendingDelete({
                          type: "candidate",
                          routeIndex: ri,
                          candidateIndex: ci,
                          routeAlias: entry.alias,
                          value: `${c.provider}/${c.model}`,
                        })
                      }
                    >
                      <Trash2 className="size-4" />
                    </Button>
                  </div>
                ))}
                <Button
                  variant="outline"
                  size="sm"
                  className="h-11 px-4 md:h-8"
                  onClick={() => mutate({ type: "addCandidate", routeIndex: ri })}
                >
                  <Plus className="mr-1 size-3.5" />
                  添加候选
                </Button>
              </div>
            </div>
          ))}
          {draft.routes.length === 0 && (
            <p className="text-sm text-muted-foreground">
              尚无路由——至少需要一个别名,否则整包保存会被数据面拒绝。
            </p>
          )}
        </CardContent>
      </Card>

      <Card>
        <CardHeader className="flex-row items-start justify-between space-y-0">
          <div className="space-y-1.5">
            <CardTitle>能力目录({draft.models.length})</CardTitle>
            <CardDescription>
              (provider, model) 声明制;drop_params 逗号分隔,max_output_tokens 0 = 不限制
            </CardDescription>
          </div>
          <Button
            variant="outline"
            size="sm"
            className="h-11 shrink-0 px-4 md:h-8"
            onClick={() => mutate({ type: "addModel" })}
          >
            <Plus className="mr-1 size-4" />
            声明模型能力
          </Button>
        </CardHeader>
        <CardContent className="space-y-2">
          {draft.models.map((m, mi) => (
            <div
              key={mi}
              className="grid grid-cols-2 gap-2 rounded-lg border bg-background p-2.5 [&>*]:min-w-0 md:grid-cols-[1.2fr_1.5fr_1.5fr_6rem_6rem_auto] md:rounded-none md:border-0 md:bg-transparent md:p-0"
            >
              <Select
                value={m.provider}
                onValueChange={(v) =>
                  mutate({ type: "updateModel", modelIndex: mi, field: "provider", value: v })
                }
              >
                <SelectTrigger aria-label="能力供应商" className="max-md:col-span-2">
                  <SelectValue placeholder="选择供应商" />
                </SelectTrigger>
                <SelectContent>
                  {draft.providers.map((p) => (
                    <SelectItem key={p.name} value={p.name}>
                      {p.name}
                    </SelectItem>
                  ))}
                </SelectContent>
              </Select>
              <Input
                value={m.model}
                onChange={(e) =>
                  mutate({
                    type: "updateModel",
                    modelIndex: mi,
                    field: "model",
                    value: e.target.value,
                  })
                }
                className="max-md:col-span-2"
                placeholder="模型 ID"
                aria-label="能力模型"
              />
              <Input
                value={m.drop_params}
                onChange={(e) =>
                  mutate({
                    type: "updateModel",
                    modelIndex: mi,
                    field: "drop_params",
                    value: e.target.value,
                  })
                }
                className="max-md:col-span-2"
                placeholder="丢弃参数,逗号分隔"
                aria-label="丢弃参数"
              />
              <Select
                value={m.thinking_lock ? "yes" : "no"}
                onValueChange={(v) =>
                  mutate({
                    type: "updateModel",
                    modelIndex: mi,
                    field: "thinking_lock",
                    value: v === "yes",
                  })
                }
              >
                <SelectTrigger aria-label="思考锁">
                  <SelectValue />
                </SelectTrigger>
                <SelectContent>
                  <SelectItem value="no">思考放开</SelectItem>
                  <SelectItem value="yes">思考锁定</SelectItem>
                </SelectContent>
              </Select>
              <Input
                value={m.max_output_tokens}
                onChange={(e) =>
                  mutate({
                    type: "updateModel",
                    modelIndex: mi,
                    field: "max_output_tokens",
                    value: e.target.value,
                  })
                }
                inputMode="numeric"
                aria-label="最大输出"
                placeholder="0 = 不限制"
              />
              <Button
                variant="ghost"
                size="icon"
                aria-label="删除该能力"
                className="size-11 max-md:col-span-2 max-md:justify-self-end md:size-9"
                onClick={() =>
                  setPendingDelete({
                    type: "model",
                    modelIndex: mi,
                    value: `${m.provider}/${m.model}`,
                  })
                }
              >
                <Trash2 className="size-4" />
              </Button>
            </div>
          ))}
          {draft.models.length === 0 && (
            <p className="text-sm text-muted-foreground">
              能力目录为空——选择官方预设的供应商在保存时会自动带入建议模型。
            </p>
          )}
        </CardContent>
      </Card>

      <div className="flex items-center gap-3">
        <Button
          className="h-11 px-6 md:h-9 md:px-4"
          onClick={() =>
            draft && save.mutate({ submittedDraft: draft, revision: draftRevision.current })
          }
          disabled={save.isPending || !dirty}
        >
          {save.isPending ? "保存中…" : "保存整包拓扑"}
        </Button>
        {dirty && (
          <span className="text-2xs text-muted-foreground">改动仅在保存后经拉取循环生效</span>
        )}
      </div>

      <Sheet open={edit !== null} onOpenChange={(open) => !open && setEdit(null)}>
        <BottomSheetContent className="md:max-w-2xl">
          <SheetHeader>
            <SheetTitle>{edit?.original === null ? "添加供应商" : "编辑供应商"}</SheetTitle>
            <SheetDescription>
              从官方预设一键回填,或直接填写;协议分支(OpenAI 兼容 / Anthropic)经适配器下拉切换
            </SheetDescription>
          </SheetHeader>
          {edit && (
            <form onSubmit={submitProvider} className="space-y-4">
              <div className="space-y-2">
                <p className="text-xs text-muted-foreground">
                  官方预设({presetVendors.length} 家,只收厂商第一方端点;点击回填):
                </p>
                {presets.isPending && <Skeleton className="h-16 w-full" />}
                {presets.isError && (
                  <ErrorAlert text={`预设目录加载失败:${errorDetail(presets.error)}`} />
                )}
                {(["cn", "global"] as const).map((region) => {
                  const list = presetVendors.filter((v) => v.region === region);
                  if (list.length === 0) {
                    return null;
                  }
                  return (
                    <div key={region} className="flex flex-wrap gap-1.5">
                      {list.map((vendor) => {
                        /* 优先使用适配器匹配的预设端点。 */
                        const variant =
                          vendor.variants.find((x) => x.adapter === edit.form.adapter) ??
                          vendor.variants[0];
                        if (!variant) return null;
                        return (
                          <Button
                            key={vendor.name}
                            type="button"
                            variant="outline"
                            size="sm"
                            className="h-11 px-3 md:h-8"
                            title={`${vendor.note}(端点 ${variant.base_url})`}
                            onClick={() =>
                              setEdit({
                                ...edit,
                                form: {
                                  ...edit.form,
                                  name: vendor.name,
                                  adapter: variant.adapter,
                                  base_url: variant.base_url,
                                  keys: [
                                    {
                                      env: vendor.env_suggestion,
                                      weight: edit.form.keys[0]?.weight ?? "1",
                                    },
                                  ],
                                },
                                presetModels: vendor.models,
                                presetVariants: vendor.variants,
                              })
                            }
                          >
                            {vendor.display_name}
                          </Button>
                        );
                      })}
                    </div>
                  );
                })}
                {edit.presetModels.length > 0 && (
                  <p className="text-2xs text-muted-foreground">
                    已选预设建议模型:{edit.presetModels.join("、")}(保存时自动写入能力目录)
                  </p>
                )}
              </div>

              <div className="grid gap-3 sm:grid-cols-2">
                <FormRow label="供应商名称" htmlFor="p-name">
                  <Input
                    id="p-name"
                    value={edit.form.name}
                    onChange={(e) =>
                      setEdit({ ...edit, form: { ...edit.form, name: e.target.value } })
                    }
                    placeholder="拓扑内唯一,如 deepseek"
                    required
                  />
                </FormRow>
                <FormRow
                  label="适配器类型"
                  htmlFor="p-adapter"
                  help="数据面出站适配器;Claude 生态分支端点选「Anthropic 协议」"
                >
                  <Select
                    value={edit.form.adapter}
                    onValueChange={(v) => {
                      /* 切换适配器时更新预设端点，保留手动填写的 URL。 */
                      const variants = edit.presetVariants;
                      const target = variants.find((x) => x.adapter === v);
                      const current = edit.form.base_url.trim();
                      const swappable =
                        target !== undefined &&
                        (current === "" || variants.some((x) => x.base_url === current));
                      setEdit({
                        ...edit,
                        form: {
                          ...edit.form,
                          adapter: v,
                          base_url: swappable ? target.base_url : edit.form.base_url,
                        },
                      });
                    }}
                  >
                    <SelectTrigger id="p-adapter" className="w-full">
                      <SelectValue />
                    </SelectTrigger>
                    <SelectContent>
                      {ADAPTERS.map((a) => (
                        <SelectItem key={a} value={a}>
                          {a} · {ADAPTER_LABELS[a]}
                        </SelectItem>
                      ))}
                    </SelectContent>
                  </Select>
                </FormRow>
              </div>
              <FormRow
                label="官方端点(Base URL)"
                htmlFor="p-url"
                help="OpenAI 兼容须含版本段(如 /v1);Anthropic 协议为分支基址(如 …/anthropic)"
              >
                <Input
                  id="p-url"
                  value={edit.form.base_url}
                  onChange={(e) =>
                    setEdit({ ...edit, form: { ...edit.form, base_url: e.target.value } })
                  }
                  placeholder="https://api.example.com/v1"
                  required
                />
              </FormRow>
              <div className="grid gap-3 sm:grid-cols-2">
                <FormRow label="weight(≥1)" htmlFor="p-weight">
                  <Input
                    id="p-weight"
                    value={edit.form.weight}
                    onChange={(e) =>
                      setEdit({ ...edit, form: { ...edit.form, weight: e.target.value } })
                    }
                    inputMode="numeric"
                  />
                </FormRow>
                <FormRow label="priority(≥0,小者优先)" htmlFor="p-priority">
                  <Input
                    id="p-priority"
                    value={edit.form.priority}
                    onChange={(e) =>
                      setEdit({ ...edit, form: { ...edit.form, priority: e.target.value } })
                    }
                    inputMode="numeric"
                  />
                </FormRow>
              </div>

              <div className="space-y-2">
                <p className="text-xs text-muted-foreground">
                  key 环境变量引用(只填 env 名,绝不粘贴真实密钥):
                </p>
                {edit.form.keys.map((k, ki) => (
                  <div
                    key={ki}
                    className="grid grid-cols-[1fr_auto] gap-2 sm:grid-cols-[1fr_6rem_auto]"
                  >
                    <Input
                      value={k.env}
                      onChange={(e) =>
                        setEdit({
                          ...edit,
                          form: {
                            ...edit.form,
                            keys: edit.form.keys.map((x, i) =>
                              i === ki ? { ...x, env: e.target.value } : x,
                            ),
                          },
                        })
                      }
                      className="col-span-2 sm:col-span-1"
                      placeholder="如 DEEPSEEK_API_KEY"
                      aria-label="环境变量名"
                    />
                    <Input
                      value={k.weight}
                      onChange={(e) =>
                        setEdit({
                          ...edit,
                          form: {
                            ...edit.form,
                            keys: edit.form.keys.map((x, i) =>
                              i === ki ? { ...x, weight: e.target.value } : x,
                            ),
                          },
                        })
                      }
                      inputMode="numeric"
                      aria-label="key 权重"
                      placeholder="权重"
                    />
                    <Button
                      type="button"
                      variant="ghost"
                      size="icon"
                      className="size-11 md:size-9"
                      aria-label="删除该 key 引用"
                      onClick={() =>
                        setEdit({
                          ...edit,
                          form: { ...edit.form, keys: edit.form.keys.filter((_, i) => i !== ki) },
                        })
                      }
                    >
                      <Trash2 className="size-4" />
                    </Button>
                  </div>
                ))}
                <Button
                  type="button"
                  variant="outline"
                  size="sm"
                  className="h-11 px-4 md:h-8"
                  onClick={() =>
                    setEdit({
                      ...edit,
                      form: { ...edit.form, keys: [...edit.form.keys, { env: "", weight: "1" }] },
                    })
                  }
                >
                  <Plus className="mr-1 size-3.5" />
                  添加 key 引用
                </Button>
              </div>

              <SheetFooter className="sm:flex-row sm:items-center sm:justify-end">
                {submitBlockedHint(edit, draft) !== "" && (
                  <p className="mr-auto text-sm text-destructive">
                    {submitBlockedHint(edit, draft)}
                  </p>
                )}
                <Button
                  type="button"
                  variant="outline"
                  className="h-11 w-full sm:h-9 sm:w-auto"
                  onClick={() => setEdit(null)}
                >
                  取消
                </Button>
                <Button
                  type="submit"
                  className="h-11 w-full sm:h-9 sm:w-auto"
                  disabled={submitBlockedHint(edit, draft) !== ""}
                >
                  {edit.original === null ? "添加" : "保存修改"}
                </Button>
              </SheetFooter>
            </form>
          )}
        </BottomSheetContent>
      </Sheet>

      <AlertDialog
        open={pendingDelete !== null}
        onOpenChange={(open) => !open && setPendingDelete(null)}
      >
        <AlertDialogContent>
          <AlertDialogHeader>
            <AlertDialogTitle>确认删除</AlertDialogTitle>
            <AlertDialogDescription>
              {pendingDelete?.type === "route"
                ? `将删除路由别名 ${pendingDelete.value} 及其全部候选(保存后生效)。`
                : pendingDelete?.type === "provider"
                  ? `将从拓扑中移除供应商 ${pendingDelete.value}(保存后生效)。`
                  : pendingDelete?.type === "candidate"
                    ? `将从路由 ${pendingDelete.routeAlias} 中移除候选 ${pendingDelete.value}(保存后生效)。`
                    : `将从能力目录中移除 ${pendingDelete?.value ?? ""}(保存后生效)。`}
            </AlertDialogDescription>
          </AlertDialogHeader>
          <AlertDialogFooter>
            <AlertDialogCancel>取消</AlertDialogCancel>
            <AlertDialogAction
              onClick={() => {
                switch (pendingDelete?.type) {
                  case "route":
                    mutate({ type: "removeRouteByAlias", alias: pendingDelete.value });
                    setPendingDelete(null);
                    break;
                  case "provider":
                    confirmDeleteProvider();
                    break;
                  case "candidate":
                    mutate({
                      type: "removeCandidate",
                      routeIndex: pendingDelete.routeIndex,
                      candidateIndex: pendingDelete.candidateIndex,
                    });
                    setPendingDelete(null);
                    break;
                  case "model":
                    mutate({ type: "removeModel", modelIndex: pendingDelete.modelIndex });
                    setPendingDelete(null);
                    break;
                }
              }}
            >
              删除
            </AlertDialogAction>
          </AlertDialogFooter>
        </AlertDialogContent>
      </AlertDialog>

      {/* 悬空引用提示 */}
      <AlertDialog
        open={deleteBlocked !== ""}
        onOpenChange={(open) => !open && setDeleteBlocked("")}
      >
        <AlertDialogContent>
          <AlertDialogHeader>
            <AlertDialogTitle>无法删除</AlertDialogTitle>
            <AlertDialogDescription>{deleteBlocked}</AlertDialogDescription>
          </AlertDialogHeader>
          <AlertDialogFooter>
            <AlertDialogAction>知道了</AlertDialogAction>
          </AlertDialogFooter>
        </AlertDialogContent>
      </AlertDialog>
    </section>
  );
}
