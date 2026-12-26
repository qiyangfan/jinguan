/** 控制版本域:控制面单调版本号与观察时间(快照变更检测)。不依赖业务域,是被快照链路 依赖的底层时钟。 */
@org.springframework.modulith.ApplicationModule(allowedDependencies = {})
package com.longzhong.jinguan.controlversion;
