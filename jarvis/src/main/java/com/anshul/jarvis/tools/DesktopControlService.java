package com.anshul.jarvis.tools;

import org.springframework.stereotype.Service;

import java.awt.*;
import java.awt.event.InputEvent;
import java.awt.event.KeyEvent;
import java.io.IOException;
import java.net.URI;
import java.util.Locale;
import java.util.Map;

@Service
public class DesktopControlService {

    private final Map<String,String> applications = Map.of(
            "notepad", "notepad.exe",
            "calculator", "calc.exe",
            "file explorer", "explorer.exe",
            "task manager", "taskmgr.exe"
    );

    private Robot robot;

    private final Map<String, Integer> supportedKeys = Map.ofEntries(
            Map.entry("enter", KeyEvent.VK_ENTER),
            Map.entry("tab", KeyEvent.VK_TAB),
            Map.entry("escape", KeyEvent.VK_ESCAPE),
            Map.entry("backspace", KeyEvent.VK_BACK_SPACE),
            Map.entry("delete", KeyEvent.VK_DELETE),
            Map.entry("space", KeyEvent.VK_SPACE),
            Map.entry("up", KeyEvent.VK_UP),
            Map.entry("down", KeyEvent.VK_DOWN),
            Map.entry("left", KeyEvent.VK_LEFT),
            Map.entry("right", KeyEvent.VK_RIGHT),
            Map.entry("home", KeyEvent.VK_HOME),
            Map.entry("end", KeyEvent.VK_END)
    );


    private Robot getRobot() throws AWTException {

        System.out.println("===== ROBOT DIAGNOSTICS =====");

        System.out.println("Headless: " +
                GraphicsEnvironment.isHeadless());

        System.out.println("Java version: " +
                System.getProperty("java.version"));

        System.out.println("User: " +
                System.getProperty("user.name"));

        System.out.println("OS: " +
                System.getProperty("os.name"));

        System.out.println("Display devices: " +
                GraphicsEnvironment
                        .getLocalGraphicsEnvironment()
                        .getScreenDevices().length);

        if (GraphicsEnvironment.isHeadless()) {
            throw new AWTException("Desktop is not available.");
        }

        if (robot == null) {
            robot = new Robot();
            robot.setAutoDelay(40);
            System.out.println("Robot initialized successfully.");
        }

        return robot;
    }


    public String openApplication(String name) {

        if (name == null || name.isBlank()) {
            return "Please specify the application.";
        }

        String key = name.trim().toLowerCase(Locale.ROOT);
        String executable = applications.get(key);

        if (executable == null) {
            return "This application is not supported yet.";
        }

        try {
            new ProcessBuilder(executable).start();

            String windowTitle = switch (key) {
                case "notepad" -> "Notepad";
                case "calculator" -> "Calculator";
                case "file explorer" -> "File Explorer";
                case "task manager" -> "Task Manager";
                default -> key;
            };

            boolean focused = focusWindow(windowTitle);

            if (focused) {
                return "Opened and focused " + name;
            }

            return "Opened " + name + ", but could not focus its window.";

        } catch (IOException e) {
            return "Could not open " + name + ": " + e.getMessage();
        }
    }


    public String openWebsite(String address) {
        if (address == null || address.isBlank()) {
            return "Please specify a website.";
        }

        String url = address.trim();

        if (!url.matches("(?i)^https?://.*")) {
            url = "https://" + url;
        }

        try {
            java.net.URI uri = java.net.URI.create(url);

            if (!"https".equalsIgnoreCase(uri.getScheme())
                    && !"http".equalsIgnoreCase(uri.getScheme())) {
                return "Only HTTP and HTTPS websites are supported.";
            }

            String host = uri.getHost();

            if (host == null || !host.contains(".")) {
                return "Invalid website address.";
            }

            new ProcessBuilder(
                    "rundll32.exe",
                    "url.dll,FileProtocolHandler",
                    uri.toString()
            ).start();

            return "Opened website: " + uri;

        } catch (Exception e) {
            return "Could not open website: " + e.getMessage();
        }
    }

    public String typeText(String text){
        if(text==null || text.isBlank()){
            return "No text to write!!!";
        }
        try{
            Robot r = getRobot();
            for(char character : text.toCharArray()){
                if(character<32 || character>136){
                    return "Only basic ASCII characters are allowed currently";
                }

                int keycode = KeyEvent.getExtendedKeyCodeForChar(character);
                if(keycode==KeyEvent.VK_UNDEFINED){
                    return "The character is undefined!!!";
                }
                boolean shift = Character.isUpperCase(character)
                        || "~!@#$%^&*()_+{}|:\"<>?".indexOf(character) >= 0;

                if(shift){
                    r.keyPress(KeyEvent.VK_SHIFT);
                }

                r.keyPress(keycode);
                r.keyRelease(keycode);

                if(shift){
                    r.keyRelease(KeyEvent.VK_SHIFT);
                }
            }
            return "Text typed successfully!!!";

        } catch (AWTException e) {
            return "Could not type text: " + e.getMessage();
        }
    }

    public String pressKey(String key){
        if(key==null || key.isBlank()){
            return "Please specify a key!!!";
        }

        Integer keycode = supportedKeys.get(key.trim().toLowerCase(Locale.ROOT));

        if(keycode==null){
            return "key not supporte yet!!!";
        }

        try{
            Robot r = getRobot();
            r.keyPress(keycode);
            r.keyRelease(keycode);
            return "Key pressed successfully!!!";
        } catch (Exception e) {
            return "Cannot press the key " + e.getMessage();
        }
    }


    // Executes supported keyboard shortcuts.
    public String hotkey(String shortcut) {

        if (shortcut == null || shortcut.isBlank()) {
            return "Please specify a keyboard shortcut.";
        }

        Map<String, Integer> modifiers = Map.of(
                "ctrl", KeyEvent.VK_CONTROL,
                "alt", KeyEvent.VK_ALT,
                "shift", KeyEvent.VK_SHIFT
        );

        try {
            String[] keys = shortcut.toLowerCase(Locale.ROOT)
                    .replace(" ", "")
                    .split("\\+");

            if (keys.length < 2 || keys.length > 3) {
                return "Invalid keyboard shortcut.";
            }

            Robot r = getRobot();

            int[] modifierCodes = new int[keys.length - 1];

            for (int i = 0; i < keys.length - 1; i++) {
                Integer code = modifiers.get(keys[i]);

                if (code == null) {
                    return "Unsupported modifier: " + keys[i];
                }

                modifierCodes[i] = code;
            }

            Integer mainKey = supportedKeys.get(keys[keys.length - 1]);

            if (mainKey == null) {
                mainKey = KeyEvent.getExtendedKeyCodeForChar(
                        keys[keys.length - 1].charAt(0)
                );
            }

            if (mainKey == KeyEvent.VK_UNDEFINED) {
                return "Unsupported shortcut key.";
            }

            for (int code : modifierCodes) {
                r.keyPress(code);
            }

            r.keyPress(mainKey);
            r.keyRelease(mainKey);

            for (int i = modifierCodes.length - 1; i >= 0; i--) {
                r.keyRelease(modifierCodes[i]);
            }

            return "Keyboard shortcut executed: " + shortcut;

        } catch (Exception e) {
            return "Could not execute shortcut: " + e.getMessage();
        }
    }


    public String moveMouse(int x, int y){
        try{
            Robot r = getRobot();
            Dimension screen = Toolkit.getDefaultToolkit().getScreenSize();
            if(x<0 || y<0 || x>=screen.width || y>=screen.height){
                return "Mouse coordinates are out of the screen";
            }
            r.mouseMove(x,y);
            return "Mouse moved to (" + x + ", " + y + ").";

        } catch (AWTException e) {
            return "Could not move mouse: " + e.getMessage();
        }
    }

    public String clickMouse(int x, int y, String button, int clicks){
        try{
            Robot r = getRobot();
            Dimension screen = Toolkit.getDefaultToolkit().getScreenSize();
            if(x<0 || y<0 || x>=screen.width || y>=screen.height){
                return "Mouse coordinates are out of the screen";
            }

            int buttonMask = switch (button.toLowerCase(Locale.ROOT)){
                case "left" -> InputEvent.BUTTON1_DOWN_MASK;
                case "right" -> InputEvent.BUTTON3_DOWN_MASK;
                case "middle" -> InputEvent.BUTTON2_DOWN_MASK;
                default -> -1;
            };

            if(clicks<1 || clicks>2){
                return "Only single and double clicks are allowed";
            }

            if(buttonMask==-1){
                return "Unsupported click!!!";
            }

            r.mouseMove(x,y);

            for(int i=0;i<clicks;i++){
                r.mousePress(buttonMask);
                r.mouseRelease(buttonMask);
                r.delay(100);
            }

            return clicks == 2
                    ? "Double-clicked at (" + x + ", " + y + ")."
                    : "Clicked at (" + x + ", " + y + ").";

        } catch (AWTException e) {
            return "Could not click mouse: " + e.getMessage();
        }
    }

    public String scrollMouse(int amount) {
        if (amount == 0 || Math.abs((long) amount) > 20) {
            return "Scroll amount must be between -20 and 20, excluding zero.";
        }

        try {
            Robot r = getRobot();
            r.mouseWheel(amount);
            return amount > 0
                    ? "Scrolled down."
                    : "Scrolled up.";

        } catch (AWTException e) {
            return "Could not scroll: " + e.getMessage();
        }
    }

    public String dragMouse(int startX, int startY, int endX, int endY) {
        try {
            Robot r = getRobot();

            Dimension screen = Toolkit.getDefaultToolkit().getScreenSize();

            if (startX < 0 || startY < 0 ||
                    endX < 0 || endY < 0 ||
                    startX >= screen.width || endX >= screen.width ||
                    startY >= screen.height || endY >= screen.height) {

                return "Drag coordinates are outside the screen.";
            }

            r.mouseMove(startX, startY);
            r.delay(200);

            r.mousePress(InputEvent.BUTTON1_DOWN_MASK);

            try {
                int steps = 20;

                for (int i = 1; i <= steps; i++) {
                    int x = startX + (endX - startX) * i / steps;
                    int y = startY + (endY - startY) * i / steps;

                    r.mouseMove(x, y);
                    r.delay(15);
                }

            } finally {
                r.mouseRelease(InputEvent.BUTTON1_DOWN_MASK);
            }

            return "Dragged from (" + startX + ", " + startY +
                    ") to (" + endX + ", " + endY + ").";

        } catch (AWTException e) {
            return "Could not drag mouse: " + e.getMessage();
        }
    }


    public boolean focusWindow(String windowTitle) {
        try {
            String script = """
                $shell = New-Object -ComObject WScript.Shell
                Start-Sleep -Milliseconds 700
                $result = $shell.AppActivate('%s')
                if ($result) {
                    exit 0
                } else {
                    exit 1
                }
                """.formatted(windowTitle.replace("'", "''"));

            Process process = new ProcessBuilder(
                    "powershell.exe",
                    "-NoProfile",
                    "-NonInteractive",
                    "-Command",
                    script
            ).start();

            return process.waitFor() == 0;

        } catch (Exception e) {
            System.out.println("Could not focus window: " + e.getMessage());
            return false;
        }
    }


}
