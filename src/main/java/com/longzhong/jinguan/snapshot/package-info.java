/**
 * 快照域:控制快照组装与签名下发。可依赖 catalog/controlversion/entitlement/ingest(吊销
 * 查询)/policy/pricing/security(签名)/serviceidentity(鉴权)/tenant/topology——快照是
 * 只读聚合出口,是唯一允许广泛依赖业务域的上层模块。
 */
@org.springframework.modulith.ApplicationModule(
    allowedDependencies = {
      "catalog",
      "controlversion",
      "entitlement",
      "ingest",
      "policy",
      "pricing",
      "security",
      "serviceidentity",
      "tenant",
      "topology"
    })
package com.longzhong.jinguan.snapshot;
