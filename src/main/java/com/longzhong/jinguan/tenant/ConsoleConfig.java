package com.longzhong.jinguan.tenant;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Configuration;

/** 启用控制台跳转配置。 */
@Configuration
@EnableConfigurationProperties(ConsoleConfigProperties.class)
public class ConsoleConfig {}
