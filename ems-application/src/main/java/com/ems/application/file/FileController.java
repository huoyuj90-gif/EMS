package com.ems.application.file;

import com.ems.common.api.ErrorCode;
import com.ems.common.api.Result;
import com.ems.common.exception.BizException;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * 现场照片上传（《03》8.1）：单张 ≤5MB、仅 JPG/PNG，落盘 ${ems.upload.dir}/{yyyyMM}/{uuid}.{ext}。
 * 回读由 WebMvcConfig 的 /uploads/** 静态映射提供。
 */
@Slf4j
@RestController
@RequestMapping("/api/files")
public class FileController {

    private static final long MAX_SIZE = 5L * 1024 * 1024;
    private static final Set<String> ALLOWED = Set.of("jpg", "jpeg", "png");

    @Value("${ems.upload.dir:./uploads}")
    private String uploadDir;

    @PostMapping("/upload")
    public Result<Map<String, String>> upload(@RequestParam("file") MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw new BizException(ErrorCode.BAD_REQUEST, "请选择要上传的文件");
        }
        if (file.getSize() > MAX_SIZE) {
            throw new BizException(ErrorCode.BAD_REQUEST, "单张照片不能超过 5MB");
        }
        String original = file.getOriginalFilename() == null ? "photo.jpg" : file.getOriginalFilename();
        String ext = original.contains(".")
                ? original.substring(original.lastIndexOf('.') + 1).toLowerCase(Locale.ROOT)
                : "";
        if (!ALLOWED.contains(ext)) {
            throw new BizException(ErrorCode.BAD_REQUEST, "仅支持 JPG / PNG 图片");
        }
        String month = LocalDate.now().format(DateTimeFormatter.ofPattern("yyyyMM"));
        String fileName = UUID.randomUUID().toString().replace("-", "") + "." + ext;
        Path dir = Paths.get(uploadDir).toAbsolutePath().normalize().resolve(month);
        try {
            Files.createDirectories(dir);
            file.transferTo(dir.resolve(fileName).toFile());
        } catch (IOException e) {
            log.error("[upload] 保存文件失败", e);
            throw new BizException(ErrorCode.INTERNAL_ERROR, "照片保存失败，请重试");
        }
        String url = "/uploads/" + month + "/" + fileName;
        return Result.ok(Map.of("url", url, "name", original));
    }
}
