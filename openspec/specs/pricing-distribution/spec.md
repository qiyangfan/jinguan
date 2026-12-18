## Purpose

渠道/价目运营(ADMIN CRUD):对齐 muniu `admin.PricingView` 逐字段,经控制快照作为只读共享数据下发给已纳管服务。

## Requirements

### Requirement: 价目运营态

ADMIN 可经 `/admin/pricing` 对 alias 做 upsert(整体覆盖,刷新 updated_at)与删除;multiplier 必须匹配 `^\d+(\.\d{1,4})?$`,time_windows JSON 数组(window 非空 + multiplier 合法)在服务层与控制器双层校验,损坏数据必须 (MUST) 在读取时拒绝。

#### Scenario: 非法倍率拒绝
- **WHEN** 提交 multiplier="1.5.2"
- **THEN** 400,价目保持原值

### Requirement: 价目快照投影

共享控制快照中的 `pricing` 节必须 (MUST) 使用 `{"pricing":[PricingView]}`,字段 snake_case 逐字段对齐 muniu:alias/source/currency/input/cached_input/output/timezone/time_windows/updated_at;金额 credit(1e-9)转去尾零十进制字符串(scale 9,0→"0")。

#### Scenario: 逐字段投影
- **WHEN** 已纳管服务拉取控制快照
- **THEN** `sections.pricing` 的字段与锦官管理视图无漂移,凭据类字段不出现
