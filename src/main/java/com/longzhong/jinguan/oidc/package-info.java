/** OIDC 登录域:外部身份提供方对接与登录回调。可依赖 lease(状态清理互斥)/user(用户身份)。 */
@org.springframework.modulith.ApplicationModule(allowedDependencies = {"lease", "user"})
package com.longzhong.jinguan.oidc;
