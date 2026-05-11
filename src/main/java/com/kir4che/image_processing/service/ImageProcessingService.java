package com.kir4che.image_processing.service;

import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.Set;
import java.util.function.IntUnaryOperator;

@Service
public class ImageProcessingService {

    private static final String OUTPUT_FORMAT = "png";
    private static final Set<String> ALLOWED_MIME_TYPES = Set.of(
            "image/jpeg", "image/png", "image/gif", "image/webp", "image/bmp"
    );

    /**
     * 根據 filterType 套用對應濾鏡
     *
     * @param imageFile  上傳的影像檔案
     * @param filterType 濾鏡名稱（invert / brightness / shadow / solarize / saturation / contrast）
     * @param value      調整數值（invert 忽略此參數）
     */
    public byte[] applyFilter(final MultipartFile imageFile,
                              final String filterType,
                              final int value) throws IOException {
        return switch (filterType.toLowerCase()) {
            case "invert"     -> invertImage(imageFile);
            case "brightness" -> brightnessImage(imageFile, value);
            case "shadow"     -> shadowImage(imageFile, value);
            case "solarize"   -> solarizeFilter(imageFile, value);
            case "saturation" -> saturationImage(imageFile, value);
            case "contrast"   -> contrastImage(imageFile, value);
            default -> throw new IOException("不支援的濾鏡類型：" + filterType
                    + "。支援的類型：invert、brightness、shadow、solarize、saturation、contrast");
        };
    }

    // 負片：每個 channel 取反，保留 Alpha。
    private byte[] invertImage(final MultipartFile imageFile) throws IOException {
        return processImage(imageFile, argb -> (argb & 0xFF000000) | (~argb & 0x00FFFFFF));
    }

    // 亮度：每個 channel 加減 value，範圍限制在 0 ~ 255。
    private byte[] brightnessImage(final MultipartFile imageFile, int value) throws IOException {
        validateRange(value, -255, 255, "brightness");
        return processImage(imageFile, argb ->
                applyToRGB(argb, c -> clamp(c + value))
        );
    }

    // 陰影：將每個 channel 下限截斷至 value，提升暗部亮度。
    private byte[] shadowImage(final MultipartFile imageFile, int value) throws IOException {
        validateRange(value, 0, 255, "shadow");
        return processImage(imageFile, argb ->
                applyToRGB(argb, c -> Math.max(value, c))
        );
    }

    // 曝光：低於 value 的 channel 值取反，模擬曝光效果。
    private byte[] solarizeFilter(final MultipartFile imageFile, int value) throws IOException {
        validateRange(value, 0, 255, "solarize");
        return processImage(imageFile, argb ->
                applyToRGB(argb, c -> c < value ? 255 - c : c)
        );
    }

    // 飽和度：value > 0 增加飽和；value < 0 降低飽和並趨近灰階；value = -100 時完全灰階。
    private byte[] saturationImage(final MultipartFile imageFile, int value) throws IOException {
        validateRange(value, -100, 100, "saturation");
        double factor = 1.0 + value / 100.0;
        return processImage(imageFile, argb -> {
            int r = (argb >> 16) & 0xFF;
            int g = (argb >>  8) & 0xFF;
            int b =  argb        & 0xFF;
            int gray = (int)(0.299 * r + 0.587 * g + 0.114 * b);
            int nr = clamp((int)(gray + factor * (r - gray)));
            int ng = clamp((int)(gray + factor * (g - gray)));
            int nb = clamp((int)(gray + factor * (b - gray)));
            return (argb & 0xFF000000) | (nr << 16) | (ng << 8) | nb;
        });
    }

    // 對比度：value > 0 增強對比；value < 0 降低對比並趨近中間灰。
    private byte[] contrastImage(final MultipartFile imageFile, int value) throws IOException {
        validateRange(value, -100, 100, "contrast");
        double factor = 1.0 + value / 100.0;
        return processImage(imageFile, argb ->
                applyToRGB(argb, c -> clamp((int)(factor * (c - 128) + 128)))
        );
    }

    // 讀取上傳的圖片，逐像素套用指定的濾鏡處理後，將結果輸出為 byte[]。
    private byte[] processImage(MultipartFile imageFile, IntUnaryOperator pixelFilter) throws IOException {
        validateImageFile(imageFile);

        BufferedImage original = ImageIO.read(imageFile.getInputStream());
        if (original == null) {
            throw new IOException("無法解析影像，請確認檔案格式是否支援（JPEG、PNG、GIF、WEBP、BMP）");
        }

        int width  = original.getWidth();
        int height = original.getHeight();
        BufferedImage processed = new BufferedImage(width, height, BufferedImage.TYPE_INT_ARGB);

        for (int y = 0; y < height; y++) {
            for (int x = 0; x < width; x++) {
                processed.setRGB(x, y, pixelFilter.applyAsInt(original.getRGB(x, y)));
            }
        }

        ByteArrayOutputStream outputStream = new ByteArrayOutputStream();
        ImageIO.write(processed, OUTPUT_FORMAT, outputStream);
        return outputStream.toByteArray();
    }

    // 驗證上傳的圖片檔案是否有效且為支援格式
    private void validateImageFile(MultipartFile imageFile) throws IOException {
        if (imageFile == null || imageFile.isEmpty()) {
            throw new IOException("請上傳有效的影像檔案");
        }
        String contentType = imageFile.getContentType();
        if (contentType == null || !ALLOWED_MIME_TYPES.contains(contentType.toLowerCase())) {
            throw new IOException("不支援的檔案類型：" + contentType + "。允許的類型：JPEG、PNG、GIF、WEBP、BMP");
        }
    }

    // 驗證數值是否落在指定範圍內
    private void validateRange(int value, int min, int max, String filterName) throws IOException {
        if (value < min || value > max) {
            throw new IOException(filterName + " 的 value 需在 " + min + " ~ " + max + " 之間，實際傳入：" + value);
        }
    }

    // 將 channel 值限制在 0 ~ 255
    private int clamp(int value) {
        return Math.max(0, Math.min(255, value));
    }

    // 將 channelFilter 分別套用至 R、G、B 三個 channel，並重新組裝為 ARGB 整數。
    private int applyToRGB(int argb, IntUnaryOperator channelFilter) {
        int a = (argb >> 24) & 0xFF;
        int r = channelFilter.applyAsInt((argb >> 16) & 0xFF);
        int g = channelFilter.applyAsInt((argb >>  8) & 0xFF);
        int b = channelFilter.applyAsInt( argb        & 0xFF);
        return (a << 24) | (r << 16) | (g << 8) | b;
    }
}
