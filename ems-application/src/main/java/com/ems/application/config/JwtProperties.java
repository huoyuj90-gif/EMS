package com.ems.application.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * JWT 配置。secret 至少 32 字节（HS256），生产用环境变量 EMS_JWT_SECRET 覆盖。
 */
@Data
@ConfigurationProperties(prefix = "ems.jwt")
public class JwtProperties {

    private String secret = "ems-dev-secret-key-should-be-long-enough-32bytes";

    private long expireHours = 12;
}
