package com.ems.system.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;

/**
 * 认证相关配置。mode=demo 时用配置里的演示账号，mode=db 时查 sys_user。
 * 演示模式只允许在 dev profile 打开，避免绕过数据库鉴权。
 */
@Data
@Component
@ConfigurationProperties(prefix = "ems.auth")
public class AuthProperties {

    /** demo | db */
    private String mode = "db";

    private List<DemoUser> demoUsers = new ArrayList<>();

    @Data
    public static class DemoUser {
        private Long id;
        private String username;
        private String password;
        private String realName;
        private String role;
        private Long deptId;
        private String deptName;
        private Boolean supervisor;
    }
}
