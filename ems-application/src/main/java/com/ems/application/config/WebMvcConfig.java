package com.ems.application.config;

import com.ems.application.security.JwtAuthInterceptor;
import com.ems.application.security.RoleInterceptor;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.CorsRegistry;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.ResourceHandlerRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

import java.nio.file.Path;
import java.nio.file.Paths;

/**
 * 拦截器与静态资源注册。拦截链顺序：JWT 认证 → 角色校验 → Controller。
 * 放行：登录 / 登出 / OpenAPI 文档 / 上传文件回读。
 */
@Configuration
@RequiredArgsConstructor
public class WebMvcConfig implements WebMvcConfigurer {

    private final JwtAuthInterceptor jwtAuthInterceptor;
    private final RoleInterceptor roleInterceptor;

    @Value("${ems.upload.dir:./uploads}")
    private String uploadDir;

    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        registry.addInterceptor(jwtAuthInterceptor)
                .order(1)
                .addPathPatterns("/api/**")
                .excludePathPatterns("/api/auth/login", "/api/auth/logout",
                        "/api/meta/enums", "/api/meta/dicts", "/api/files/upload");

        registry.addInterceptor(roleInterceptor)
                .order(2)
                .addPathPatterns("/api/**");
    }

    /** 开发期前后端分离（Vite 5173）跨域；生产由 Nginx 同源代理，不依赖 CORS。 */
    @Override
    public void addCorsMappings(CorsRegistry registry) {
        registry.addMapping("/api/**")
                .allowedOriginPatterns("http://localhost:*", "http://127.0.0.1:*")
                .allowedMethods("GET", "POST", "PUT", "DELETE", "OPTIONS")
                .allowedHeaders("*")
                .maxAge(3600);
    }

    /** 上传目录由应用直读，生产环境同时由 Nginx 以 /uploads/ 静态暴露。 */
    @Override
    public void addResourceHandlers(ResourceHandlerRegistry registry) {
        Path dir = Paths.get(uploadDir).toAbsolutePath().normalize();
        registry.addResourceHandler("/uploads/**")
                .addResourceLocations(dir.toUri().toString());
    }
}
