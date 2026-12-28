package com.longzhong.jinguan.ingest;

import java.util.List;
import org.springdoc.core.annotations.ParameterObject;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.RestController;

/** 用量聚合只读视图:按来源/租户/subject/model/日期筛选。 */
@RestController
@PreAuthorize("hasRole('ADMIN')")
public class UsageAggregateAdminController {

  private final UsageAggregateQueryService usageAggregates;

  public UsageAggregateAdminController(UsageAggregateQueryService usageAggregates) {
    this.usageAggregates = usageAggregates;
  }

  @GetMapping("/admin/usage-aggregates")
  public List<UsageAggregateQueryService.AggregateView> aggregates(
      @ParameterObject @ModelAttribute UsageAggregateQuery query) {
    return usageAggregates.queryAggregates(query);
  }
}
