package com.ems.equipment.service.impl;

import com.ems.common.api.ErrorCode;
import com.ems.common.exception.BizException;
import com.ems.equipment.service.QrCodeService;
import com.google.zxing.BarcodeFormat;
import com.google.zxing.EncodeHintType;
import com.google.zxing.WriterException;
import com.google.zxing.common.BitMatrix;
import com.google.zxing.qrcode.QRCodeWriter;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Map;

/**
 * 二维码实现：ZXing 生成 PNG，落盘到 ${ems.upload.dir}/qr/，由 /uploads/** 静态映射读取。
 * 二维码内容为 H5 报修入口：{ems.qr.entry-url}?code={设备编码}。
 */
@Slf4j
@Service
public class QrCodeServiceImpl implements QrCodeService {

    private static final int SIZE = 300;

    private final Path qrDir;
    private final String entryUrl;

    public QrCodeServiceImpl(@Value("${ems.upload.dir:./uploads}") String uploadDir,
                             @Value("${ems.qr.entry-url:http://localhost:5173/h5/repair}") String entryUrl) {
        this.qrDir = Paths.get(uploadDir).toAbsolutePath().normalize().resolve("qr");
        this.entryUrl = entryUrl;
    }

    @Override
    public String ensureQrCode(String equipmentCode) {
        Path target = qrDir.resolve(equipmentCode + ".png");
        if (!Files.exists(target)) {
            writePng(equipmentCode, target);
        }
        return "/uploads/qr/" + equipmentCode + ".png";
    }

    @Override
    public byte[] pngBytes(String equipmentCode) {
        Path target = qrDir.resolve(equipmentCode + ".png");
        try {
            if (!Files.exists(target)) {
                writePng(equipmentCode, target);
            }
            return Files.readAllBytes(target);
        } catch (IOException ex) {
            throw new BizException(ErrorCode.INTERNAL_ERROR, "二维码读取失败：" + ex.getMessage());
        }
    }

    private void writePng(String equipmentCode, Path target) {
        String content = entryUrl + "?code=" + equipmentCode;
        try {
            Files.createDirectories(qrDir);
            BitMatrix matrix = new QRCodeWriter().encode(content, BarcodeFormat.QR_CODE, SIZE, SIZE,
                    Map.of(EncodeHintType.CHARACTER_SET, "UTF-8", EncodeHintType.MARGIN, 1));
            BufferedImage image = new BufferedImage(SIZE, SIZE, BufferedImage.TYPE_INT_RGB);
            for (int x = 0; x < SIZE; x++) {
                for (int y = 0; y < SIZE; y++) {
                    image.setRGB(x, y, matrix.get(x, y) ? 0xFF000000 : 0xFFFFFFFF);
                }
            }
            ImageIO.write(image, "png", target.toFile());
            log.info("[qr] 生成二维码 {} -> {}", content, target);
        } catch (IOException | WriterException ex) {
            throw new BizException(ErrorCode.INTERNAL_ERROR, "二维码生成失败：" + ex.getMessage());
        }
    }
}
