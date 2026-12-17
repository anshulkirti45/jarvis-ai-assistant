package com.anshul.jarvis;

import java.awt.*;

public class DesktopTest {
    public static void main(String[] args) {
        System.out.println("Headless: " +
                GraphicsEnvironment.isHeadless());

        try {
            Robot robot = new Robot();
            System.out.println("Robot created successfully!");

            robot.delay(2000);
            System.out.println("Desktop access is working.");

        } catch (Exception e) {
            e.printStackTrace();
        }
    }
}
