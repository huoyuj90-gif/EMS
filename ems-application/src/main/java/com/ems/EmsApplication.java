package com.ems;

import org.mybatis.spring.annotation.MapperScan;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableScheduling;

/**
 * EMS 启动类。模块化单体：仅本模块可执行，业务能力来自各 Maven 模块。
 */
@SpringBootApplication(scanBasePackages = "com.ems")
@EnableScheduling
@MapperScan({
        "com.ems.system.mapper",
        "com.ems.equipment.mapper",
        "com.ems.schedule.mapper",
        "com.ems.spare.mapper",
        "com.ems.repair.mapper"
        // 后续里程碑按模块追加：stat / pm
})
public class EmsApplication {

    public static void main(String[] args) {
        SpringApplication.run(EmsApplication.class, args);
    }
}
