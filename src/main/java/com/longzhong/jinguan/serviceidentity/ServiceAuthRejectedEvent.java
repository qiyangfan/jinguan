package com.longzhong.jinguan.serviceidentity;

/** 服务身份拒绝事件,供告警等副作用处理。 */
public record ServiceAuthRejectedEvent(String serviceId, String scope, String reason) {}
