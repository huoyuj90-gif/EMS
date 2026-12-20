package com.ems.equipment.service;

/**
 * 设备二维码：内容为 H5 扫码报修入口 URL，PNG 落盘到 ${ems.upload.dir}/qr/{code}.png。
 */
public interface QrCodeService {

    /** 生成（不存在时）并返回可访问的相对地址 /uploads/qr/{code}.png。 */
    String ensureQrCode(String equipmentCode);

    byte[] pngBytes(String equipmentCode);
}
