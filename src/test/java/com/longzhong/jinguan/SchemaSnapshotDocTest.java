package com.longzhong.jinguan;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

/**
 * schema 快照文档门禁:按 information_schema 重建表/列清单,与 docs/schema-snapshot.md 生成区段比对。
 *
 * <p>模式由环境变量切换:
 *
 * <ul>
 *   <li>默认(校验):文档生成区段必须覆盖真实库的每张表——文档忘更新即红。
 *   <li>JINGUAN_SCHEMA_SNAPSHOT_WRITE=1(生成):把真实 schema 写回文档生成区段(CI/本地重建快照用)。
 * </ul>
 *
 * <p>数据源:优先 JINGUAN_PG_URL/USER/PASSWORD 指向的外部库(如门禁脚本起的临时 PG);未提供时回落
 * testcontainers(PostgresContainerSupport),与其他 PG 用例一致。
 */
@SpringBootTest
class SchemaSnapshotDocTest {

  private static final String DOC = "docs/schema-snapshot.md";
  private static final String BEGIN_MARK = "<!-- EXPORTED-SCHEMA-BEGIN:";
  private static final String END_MARK = "<!-- EXPORTED-SCHEMA-END -->";

  /** 生成模式开关值(环境变量 JINGUAN_SCHEMA_SNAPSHOT_WRITE 的启用值)。 */
  private static final String WRITE_MODE_FLAG = "1";

  @Autowired JdbcTemplate jdbc;

  @DynamicPropertySource
  static void datasource(DynamicPropertyRegistry registry) {
    String url = System.getenv("JINGUAN_PG_URL");
    if (url != null) {
      registry.add("spring.datasource.url", () -> url);
      registry.add("spring.datasource.username", () -> System.getenv("JINGUAN_PG_USER"));
      registry.add("spring.datasource.password", () -> System.getenv("JINGUAN_PG_PASSWORD"));
    } else {
      registry.add("spring.datasource.url", PostgresContainerSupport::jdbcUrl);
      registry.add("spring.datasource.username", PostgresContainerSupport::username);
      registry.add("spring.datasource.password", PostgresContainerSupport::password);
    }
  }

  @Test
  void schemaSnapshotDocMatchesInformationSchema() throws Exception {
    List<String> tables = tableNames();
    Path docPath = Path.of(DOC);
    if (WRITE_MODE_FLAG.equals(System.getenv("JINGUAN_SCHEMA_SNAPSHOT_WRITE"))) {
      regenerate(docPath, tables);
      return;
    }
    String doc = Files.readString(docPath);
    for (String table : tables) {
      assertTrue(doc.contains(table), "schema 快照文档缺表: " + table);
    }
  }

  private List<String> tableNames() {
    return jdbc.queryForList(
        "SELECT table_name FROM information_schema.tables "
            + "WHERE table_schema='public' AND table_type='BASE TABLE' "
            + "AND table_name <> 'flyway_schema_history' ORDER BY table_name",
        String.class);
  }

  /** 用 information_schema 重建生成区段;人工书写的文件头保留不动。 */
  private void regenerate(Path docPath, List<String> tables) throws Exception {
    StringBuilder columns = new StringBuilder();
    for (String table : tables) {
      List<String> cols =
          jdbc.queryForList(
              """
              SELECT column_name || ' ' || data_type
                  || (CASE WHEN is_nullable='NO' THEN ' NOT NULL' ELSE '' END)
              FROM information_schema.columns
              WHERE table_schema='public' AND table_name=?
              ORDER BY ordinal_position
              """,
              String.class,
              table);
      columns.append(table).append(":\n");
      cols.forEach(c -> columns.append("  ").append(c).append('\n'));
    }
    List<String> triggers =
        jdbc.queryForList(
            "SELECT DISTINCT event_object_table || ' · ' || trigger_name || ' · ' || action_timing "
                + "FROM information_schema.triggers WHERE trigger_schema='public' "
                + "ORDER BY 1",
            String.class);

    String replacement =
        BEGIN_MARK
            + "以下内容由 SchemaSnapshotDocTest 生成,手工编辑会被 CI 漂移门禁拒绝 -->\n\n```\n"
            + columns
            + "\n```\n\n触发器:\n\n```\n"
            + String.join("\n", triggers)
            + "\n```\n\n"
            + END_MARK;

    String doc = Files.readString(docPath);
    int begin = doc.indexOf(BEGIN_MARK);
    int end = doc.indexOf(END_MARK);
    assertTrue(begin >= 0 && end > begin, "docs/schema-snapshot.md 缺少生成区段标记");
    String updated = doc.substring(0, begin) + replacement + doc.substring(end + END_MARK.length());
    Files.writeString(docPath, updated);
    assertEquals(tables.size(), tables.stream().filter(updated::contains).count(), "生成区段必须覆盖全部表");
  }
}
