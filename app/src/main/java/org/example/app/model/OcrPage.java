package org.example.app.model;

import java.awt.image.BufferedImage;

public record OcrPage(int pageIndex, BufferedImage image, String hocr) {}
