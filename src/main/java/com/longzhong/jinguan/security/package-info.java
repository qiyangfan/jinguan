/** 安全域:认证、鉴权、JWT、破窗与签名原语。可依赖 audit(审计)/common;安全是横切依赖, 自身不得反向依赖业务域。 */
@org.springframework.modulith.ApplicationModule(allowedDependencies = {"audit", "common"})
package com.longzhong.jinguan.security;
