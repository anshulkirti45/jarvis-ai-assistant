package com.anshul.jarvis.tools;

import org.springframework.stereotype.Service;

import java.awt.*;
import java.awt.image.BufferedImage;

@Service
public class ScreenshotService {

    public BufferedImage captureScreen(){
        try {
            Robot robot = new Robot();
            Rectangle screenBound = new Rectangle(
                    Toolkit.getDefaultToolkit().getScreenSize()
            );
            return robot.createScreenCapture(screenBound);
        } catch (AWTException e) {
            throw new RuntimeException("Failed to capture desktop screenshot", e);
        }

    }
}
