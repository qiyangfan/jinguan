#!/usr/bin/env bash
# schema 快照漂移门禁:起一次性 Postgres,由测试进程跑满 Flyway 建库,
# 经 SchemaSnapshotDocTest 按 information_schema 重建 docs/schema-snapshot.md 生成区段后 diff,
# 与入库版本不一致即红(文档必须随迁移同步更新)。本地重建快照: JINGUAN_SCHEMA_SNAPSHOT_LOCAL=1 bash scripts/check-schema-snapshot.sh
set -euo pipefail
cd "$(dirname "$0")/.."

export JAVA_HOME="${JAVA_HOME:-$(mise where java 2>/dev/null || echo "$HOME/.local/share/mise/installs/java/temurin-25.0.4+101.0.LTS")}"
export PATH="$JAVA_HOME/bin:$PATH"
DOC="docs/schema-snapshot.md"
DOCKER_RUNNING=$(docker info >/dev/null 2>&1 && echo 1 || echo 0)

if [ "${JINGUAN_SCHEMA_SNAPSHOT_LOCAL:-0}" = "1" ]; then
  # 本地模式:借助 testcontainers(与 PG 用例同源)直接重建快照文件。
  JINGUAN_SCHEMA_SNAPSHOT_WRITE=1 mvn -q test \
    -Dtest=SchemaSnapshotDocTest -Dsurefire.failIfNoSpecifiedTests=false \
    -DskipTests=false -Djacoco.skip=true -Dpmd.skip=true -Dspotbugs.skip=true -Dspotless.check.skip=true
  echo "已重建 $DOC,请检查后提交。"
  exit 0
fi

# 门禁模式:重建快照到临时文件,再与工作区文档比对;无 Docker 时退化为本地文档自检(缺标记即红)。
if [ "$DOCKER_RUNNING" != "1" ]; then
  echo "Docker 不可用,跳过真实库比对(仅检查文档标记完整性)。"
  grep -q "EXPORTED-SCHEMA-BEGIN" "$DOC"
  grep -q "EXPORTED-SCHEMA-END" "$DOC"
  exit 0
fi

JINGUAN_SCHEMA_SNAPSHOT_WRITE=1 mvn -q test \
  -Dtest=SchemaSnapshotDocTest -Dsurefire.failIfNoSpecifiedTests=false \
  -DskipTests=false -Djacoco.skip=true -Dpmd.skip=true -Dspotbugs.skip=true -Dspotless.check.skip=true

# 生成模式直接改写了文档;与 HEAD 版本比对,不一致即红。
if git diff --exit-code -- "$DOC" >/dev/null; then
  echo "schema 快照一致。"
else
  echo "docs/schema-snapshot.md 与实际 schema 不一致 —— 运行 JINGUAN_SCHEMA_SNAPSHOT_LOCAL=1 bash scripts/check-schema-snapshot.sh 重建后提交。"
  git diff -- "$DOC" | head -40
  exit 1
fi
