package com.securestorage.service.crypto;

import org.springframework.stereotype.Service;
import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;

@Service
public class SteganographyService {

    private static final String END_DELIMITER = "1111111111111110";

    public byte[] embedMetadata(byte[] imageBytes, String metadata) {
        try {
            BufferedImage image = ImageIO.read(new ByteArrayInputStream(imageBytes));
            if (image == null) {
                throw new IllegalArgumentException("Invalid cover image provided");
            }
            
            // convert image to ARGB to easily manipulate pixels
            BufferedImage argbImage = new BufferedImage(image.getWidth(), image.getHeight(), BufferedImage.TYPE_INT_ARGB);
            argbImage.getGraphics().drawImage(image, 0, 0, null);

            String textBin = textToBinary(metadata) + END_DELIMITER;
            int maxBits = argbImage.getWidth() * argbImage.getHeight() * 3; // 3 channels per pixel (R, G, B)
            if (textBin.length() > maxBits) {
                throw new IllegalArgumentException("Payload too large for the provided cover image");
            }

            int bitIndex = 0;
            int textLength = textBin.length();

            for (int x = 0; x < argbImage.getWidth() && bitIndex < textLength; x++) {
                for (int y = 0; y < argbImage.getHeight() && bitIndex < textLength; y++) {
                    int pixel = argbImage.getRGB(x, y);

                    int a = (pixel >> 24) & 0xff;
                    int r = (pixel >> 16) & 0xff;
                    int g = (pixel >> 8) & 0xff;
                    int b = pixel & 0xff;

                    if (bitIndex < textLength) {
                        r = (r & 0xFE) | (textBin.charAt(bitIndex++) - '0');
                    }
                    if (bitIndex < textLength) {
                        g = (g & 0xFE) | (textBin.charAt(bitIndex++) - '0');
                    }
                    if (bitIndex < textLength) {
                        b = (b & 0xFE) | (textBin.charAt(bitIndex++) - '0');
                    }

                    int newPixel = (a << 24) | (r << 16) | (g << 8) | b;
                    argbImage.setRGB(x, y, newPixel);
                }
            }

            ByteArrayOutputStream baos = new ByteArrayOutputStream();
            ImageIO.write(argbImage, "png", baos);
            return baos.toByteArray();
        } catch (IOException e) {
            throw new RuntimeException("Error processing steganography embedding", e);
        }
    }

    public String extractMetadata(byte[] imageBytes) {
        try {
            BufferedImage image = ImageIO.read(new ByteArrayInputStream(imageBytes));
            if (image == null) {
                throw new IllegalArgumentException("Invalid stego image provided");
            }

            StringBuilder extractedBits = new StringBuilder();

            for (int x = 0; x < image.getWidth(); x++) {
                for (int y = 0; y < image.getHeight(); y++) {
                    int pixel = image.getRGB(x, y);

                    int r = (pixel >> 16) & 0xff;
                    int g = (pixel >> 8) & 0xff;
                    int b = pixel & 0xff;

                    extractedBits.append(r & 1);
                    extractedBits.append(g & 1);
                    extractedBits.append(b & 1);

                    // Check for delimiter every few bits to optimize
                    if (extractedBits.length() >= END_DELIMITER.length() &&
                            extractedBits.substring(extractedBits.length() - END_DELIMITER.length()).equals(END_DELIMITER)) {
                        
                        String binaryText = extractedBits.substring(0, extractedBits.length() - END_DELIMITER.length());
                        return binaryToText(binaryText);
                    }
                }
            }
            throw new IllegalArgumentException("No embedded data found in image");

        } catch (IOException e) {
            throw new RuntimeException("Error extracting metadata from stego image", e);
        }
    }

    private String textToBinary(String text) {
        StringBuilder binary = new StringBuilder();
        for (char c : text.toCharArray()) {
            String binString = String.format("%8s", Integer.toBinaryString(c)).replaceAll(" ", "0");
            binary.append(binString);
        }
        return binary.toString();
    }

    private String binaryToText(String binary) {
        StringBuilder text = new StringBuilder();
        for (int i = 0; i <= binary.length() - 8; i += 8) {
            String byteStr = binary.substring(i, i + 8);
            int charCode = Integer.parseInt(byteStr, 2);
            text.append((char) charCode);
        }
        return text.toString();
    }
}
