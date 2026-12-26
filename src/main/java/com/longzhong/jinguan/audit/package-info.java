/** 审计域:控制面操作审计与破窗审计镜像,append-only 事实记录。可依赖 lease(租约互斥)/common; 审计是几乎全域的横切依赖,自身不得反向依赖业务域。 */
@org.springframework.modulith.ApplicationModule(allowedDependencies = {"lease", "common"})
package com.longzhong.jinguan.audit;
