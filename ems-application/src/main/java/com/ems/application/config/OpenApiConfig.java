package com.ems.application.config;

import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * OpenAPI 文档：验收强调可演示，Swagger UI 常开（/swagger-ui.html）。
 */
@Configuration
public class OpenApiConfig {

    @Bean
    public OpenAPI emsOpenApi() {
        return new OpenAPI().info(new Info()
                .title("EMS 设备维修管理系统 API")
                .version("1.0.0")
                .description("对应 docs/design/03-接口设计.md；统一响应 {code,message,data}，code 与 HTTP 状态码一致。"));
    }
}
