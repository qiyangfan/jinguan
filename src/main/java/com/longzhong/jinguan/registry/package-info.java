/** 注册域:服务注册、心跳与健康视图。可依赖 audit/common/lease(互斥)/serviceidentity(身份)。 */
@org.springframework.modulith.ApplicationModule(
    allowedDependencies = {"audit", "common", "lease", "serviceidentity"})
package com.longzhong.jinguan.registry;
