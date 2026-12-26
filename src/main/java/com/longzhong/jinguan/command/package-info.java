/**
 * 命令域:控制命令队列(提交/认领/确认/归档)与 action 目录。可依赖 audit(审计)/common/
 * lease(租约互斥)/security(鉴权)/serviceidentity(服务鉴权);saga 经 SagaCommandGateway 端口访问本域,反向依赖不存在。
 */
@org.springframework.modulith.ApplicationModule(
    allowedDependencies = {"audit", "common", "lease", "security", "serviceidentity"})
package com.longzhong.jinguan.command;
