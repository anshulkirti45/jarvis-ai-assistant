
package com.anshul.jarvis.agent;

import com.anshul.jarvis.ai.ChatMessage;
import com.anshul.jarvis.ai.GroqVisionService;
import com.anshul.jarvis.ai.ModelProvider;
import com.anshul.jarvis.dto.DesktopAction;
import com.anshul.jarvis.dto.DesktopPlan;
import com.anshul.jarvis.tools.ChromeAutomationService;
import com.anshul.jarvis.tools.DesktopControlService;
import com.anshul.jarvis.tools.WinAppCliService;

import org.springframework.stereotype.Service;
import tools.jackson.databind.ObjectMapper;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Locale;

@Service
public class DesktopAgentService {

    private final DesktopControlService desktopControlService;
    private final ModelProvider modelProvider;
    private final ObjectMapper objectMapper = new ObjectMapper();
    private final GroqVisionService groqVisionService;
    private final List<String> desktopHistory = new ArrayList<>();
    private final ChromeAutomationService chromeAutomationService;
    private final WinAppCliService winAppCliService;

    private static final int MAX_HISTORY_ENTRIES = 10;
    private static final int MAX_ACTIONS = 10;

    public DesktopAgentService(
            DesktopControlService desktopControlService,
            ModelProvider modelProvider,
            GroqVisionService groqVisionService,
            ChromeAutomationService chromeAutomationService,
            WinAppCliService winAppCliService
    ) {
        this.desktopControlService = desktopControlService;
        this.modelProvider = modelProvider;
        this.groqVisionService = groqVisionService;
        this.chromeAutomationService = chromeAutomationService;
        this.winAppCliService = winAppCliService;
    }

    public synchronized String execute(String instruction) {

        try {
            if (instruction == null || instruction.isBlank()) {
                return "Please provide a desktop command.";
            }

            List<String> historySnapshot = List.copyOf(desktopHistory);

            DesktopPlan plan = createPlan(instruction, historySnapshot);

            return executePlan(plan, instruction);

        } catch (Exception e) {
            e.printStackTrace();
            return "JARVIS couldn't complete the task: " + e.getMessage();
        }
    }

    public synchronized String executePlan(
            DesktopPlan plan,
            String instruction
    ) {

        try {
            if (plan == null ||
                    plan.getActions() == null ||
                    plan.getActions().isEmpty()) {

                return "JARVIS couldn't identify any supported actions.";
            }

            if (plan.getActions().size() > MAX_ACTIONS) {
                return "Rejected plan: too many actions.";
            }

            StringBuilder result = new StringBuilder();

            for (DesktopAction action : plan.getActions()) {

                if (action == null ||
                        action.getTool() == null ||
                        action.getArguments() == null) {

                    result.append("Skipped an invalid action.\n");
                    continue;
                }

                String tool = action.getTool()
                        .trim()
                        .toLowerCase(Locale.ROOT)
                        .replace(" ", "_");

                Map<String, String> arguments = new HashMap<>();

                action.getArguments().forEach((key, value) -> {
                    if (key != null && value != null) {
                        arguments.put(key, value);
                    }
                });

                String validationError = validateAction(tool, arguments);

                if (validationError != null) {
                    result.append(validationError).append("\n");
                    continue;
                }

                switch (tool) {

                    // ==========================================
                    // DESKTOP CONTROL
                    // ==========================================

                    case "open_application" -> {
                        result.append(
                                desktopControlService.openApplication(
                                        arguments.get("name")
                                )
                        ).append("\n");
                    }

                    case "open_website" -> {
                        result.append(
                                desktopControlService.openWebsite(
                                        arguments.get("address")
                                )
                        ).append("\n");
                    }

                    case "type_text" -> {
                        result.append(
                                desktopControlService.typeText(
                                        arguments.get("text")
                                )
                        ).append("\n");
                    }

                    case "press_key" -> {
                        result.append(
                                desktopControlService.pressKey(
                                        arguments.get("key")
                                )
                        ).append("\n");
                    }

                    case "hotkey" -> {
                        result.append(
                                desktopControlService.hotkey(
                                        arguments.get("shortcut")
                                )
                        ).append("\n");
                    }

                    case "move_mouse" -> {
                        int x = Integer.parseInt(arguments.get("x"));
                        int y = Integer.parseInt(arguments.get("y"));

                        result.append(
                                desktopControlService.moveMouse(x, y)
                        ).append("\n");
                    }

                    case "click_mouse" -> {
                        int x = Integer.parseInt(arguments.get("x"));
                        int y = Integer.parseInt(arguments.get("y"));

                        String button = arguments.getOrDefault(
                                "button", "left"
                        );

                        int clicks = Integer.parseInt(
                                arguments.getOrDefault("clicks", "1")
                        );

                        result.append(
                                desktopControlService.clickMouse(
                                        x, y, button, clicks
                                )
                        ).append("\n");
                    }

                    case "scroll_mouse" -> {
                        int amount = Integer.parseInt(
                                arguments.get("amount")
                        );

                        result.append(
                                desktopControlService.scrollMouse(amount)
                        ).append("\n");
                    }

                    case "drag_mouse" -> {
                        int startX = Integer.parseInt(
                                arguments.get("startX")
                        );

                        int startY = Integer.parseInt(
                                arguments.get("startY")
                        );

                        int endX = Integer.parseInt(
                                arguments.get("endX")
                        );

                        int endY = Integer.parseInt(
                                arguments.get("endY")
                        );

                        result.append(
                                desktopControlService.dragMouse(
                                        startX,
                                        startY,
                                        endX,
                                        endY
                                )
                        ).append("\n");
                    }

                    case "visual_move" -> {
                        result.append(
                                performVisualAction(
                                        arguments.get("application"),
                                        arguments.get("target"),
                                        false
                                )
                        ).append("\n");
                    }

                    case "visual_click" -> {
                        result.append(
                                performVisualAction(
                                        arguments.get("application"),
                                        arguments.get("target"),
                                        true
                                )
                        ).append("\n");
                    }

                    // ==========================================
                    // CHROME / PLAYWRIGHT AUTOMATION
                    // ==========================================

                    case "open_url" -> {
                        result.append(
                                chromeAutomationService.openUrl(
                                        arguments.get("url")
                                )
                        ).append("\n");
                    }

                    case "inspect_tabs" -> {
                        result.append(
                                chromeAutomationService.inspectTabs()
                        ).append("\n");
                    }

                    case "search_google" -> {
                        String query = arguments.get("query");

                        System.out.println(
                                "Executing Google search: " + query
                        );

                        result.append(
                                chromeAutomationService.searchGoogle(query)
                        ).append("\n");
                    }

                    case "open_search_result" -> {
                        String query = arguments.get("query");

                        int resultNumber = Integer.parseInt(
                                arguments.get("resultNumber")
                        );

                        result.append(
                                chromeAutomationService.openGoogleResult(
                                        query,
                                        resultNumber
                                )
                        ).append("\n");
                    }

                    case "switch_tab" -> {
                        int tabNumber = Integer.parseInt(
                                arguments.get("tabNumber")
                        );

                        result.append(
                                chromeAutomationService.switchTab(tabNumber)
                        ).append("\n");
                    }

                    case "close_tab" -> {
                        int tabNumber = Integer.parseInt(
                                arguments.get("tabNumber")
                        );

                        result.append(
                                chromeAutomationService.closeTab(tabNumber)
                        ).append("\n");
                    }

                    case "go_back" -> result.append(
                            chromeAutomationService.goBack()
                    ).append("\n");

                    case "go_forward" -> result.append(
                            chromeAutomationService.goForward()
                    ).append("\n");

                    case "refresh_page" -> result.append(
                            chromeAutomationService.refreshPage()
                    ).append("\n");

                    case "scroll_page" -> {
                        int amount = Integer.parseInt(
                                arguments.get("amount")
                        );

                        result.append(
                                chromeAutomationService.scrollPage(amount)
                        ).append("\n");
                    }

                    case "click_element" -> {
                        result.append(
                                chromeAutomationService.clickElement(
                                        arguments.get("text")
                                )
                        ).append("\n");
                    }

                    case "fill_input" -> {
                        result.append(
                                chromeAutomationService.fillInput(
                                        arguments.get("selector"),
                                        arguments.get("value")
                                )
                        ).append("\n");
                    }

                    case "type_into" -> {
                        result.append(
                                chromeAutomationService.typeInto(
                                        arguments.get("selector"),
                                        arguments.get("text")
                                )
                        ).append("\n");
                    }

                    case "select_dropdown_option" -> {
                        result.append(
                                chromeAutomationService.selectDropdownOption(
                                        arguments.get("selector"),
                                        arguments.get("option")
                                )
                        ).append("\n");
                    }

                    case "read_page_text" -> {
                        result.append(
                                chromeAutomationService.readPageText()
                        ).append("\n");
                    }

                    case "inspect_page_elements" -> {
                        result.append(
                                chromeAutomationService.inspectPageElements()
                        ).append("\n");
                    }

                    // ==========================================
                    // WINDOWS UI AUTOMATION - WINAPP CLI
                    // ==========================================

                    case "inspect_windows_ui" -> {
                        result.append(
                                winAppCliService.inspect(
                                        arguments.get("app")
                                )
                        ).append("\n");
                    }

                    case "invoke_windows_control" -> {
                        result.append(
                                winAppCliService.invoke(
                                        arguments.get("selector"),
                                        arguments.get("app")
                                )
                        ).append("\n");
                    }

                    case "set_windows_value" -> {
                        result.append(
                                winAppCliService.setValue(
                                        arguments.get("selector"),
                                        arguments.get("value"),
                                        arguments.get("app")
                                )
                        ).append("\n");
                    }

                    case "get_windows_value" -> {
                        result.append(
                                winAppCliService.getValue(
                                        arguments.get("selector"),
                                        arguments.get("app")
                                )
                        ).append("\n");
                    }

                    default -> result.append(
                            "Rejected unsupported tool: " + tool + "\n"
                    );
                }
            }

            String finalResult = result.toString().trim();

            remember(instruction, finalResult);

            return finalResult;

        } catch (Exception e) {
            e.printStackTrace();
            return "JARVIS couldn't complete the task: " + e.getMessage();
        }
    }

    // ==========================================
    // ACTION VALIDATION
    // ==========================================

    private String validateAction(
            String tool,
            Map<String, String> arguments
    ) {

        switch (tool) {

            case "open_application" -> {
                if (isMissing(arguments, "name")) {
                    return "Missing application name.";
                }
            }

            case "open_website" -> {
                if (isMissing(arguments, "address")) {
                    return "Missing website address.";
                }
            }

            case "type_text" -> {
                if (isMissing(arguments, "text")) {
                    return "Missing text to type.";
                }
            }

            case "press_key" -> {
                if (isMissing(arguments, "key")) {
                    return "Missing key name.";
                }
            }

            case "hotkey" -> {
                if (isMissing(arguments, "shortcut")) {
                    return "Missing keyboard shortcut.";
                }
            }

            case "move_mouse" -> {
                if (!isInteger(arguments, "x") ||
                        !isInteger(arguments, "y")) {
                    return "Mouse movement requires valid x and y coordinates.";
                }
            }

            case "click_mouse" -> {
                if (!isInteger(arguments, "x") ||
                        !isInteger(arguments, "y")) {
                    return "Mouse click requires valid x and y coordinates.";
                }

                if (arguments.containsKey("clicks") &&
                        !isInteger(arguments, "clicks")) {
                    return "Invalid click count.";
                }

                int clicks = Integer.parseInt(
                        arguments.getOrDefault("clicks", "1")
                );

                if (clicks < 1 || clicks > 2) {
                    return "Click count must be 1 or 2.";
                }

                String button = arguments.getOrDefault(
                        "button", "left"
                );

                if (!List.of("left", "right", "middle")
                        .contains(button.toLowerCase(Locale.ROOT))) {
                    return "Invalid mouse button.";
                }
            }

            case "scroll_mouse", "scroll_page" -> {
                if (!isInteger(arguments, "amount")) {
                    return "Missing or invalid scroll amount.";
                }

                int amount = Integer.parseInt(
                        arguments.get("amount")
                );

                if (amount == 0 || amount < -20 || amount > 20) {
                    return "Scroll amount must be between -20 and 20, excluding zero.";
                }
            }

            case "drag_mouse" -> {
                if (!isInteger(arguments, "startX") ||
                        !isInteger(arguments, "startY") ||
                        !isInteger(arguments, "endX") ||
                        !isInteger(arguments, "endY")) {
                    return "Dragging requires valid starting and destination coordinates.";
                }
            }

            case "visual_move", "visual_click" -> {
                if (isMissing(arguments, "application") ||
                        isMissing(arguments, "target")) {
                    return "Missing application or target element.";
                }
            }

            case "open_url" -> {
                if (isMissing(arguments, "url")) {
                    return "Missing URL.";
                }
            }

            case "search_google" -> {
                if (isMissing(arguments, "query")) {
                    return "Missing Google search query.";
                }
            }

            case "open_search_result" -> {
                if (isMissing(arguments, "query") ||
                        !isInteger(arguments, "resultNumber")) {
                    return "Missing search query or valid result number.";
                }

                int resultNumber = Integer.parseInt(
                        arguments.get("resultNumber")
                );

                if (resultNumber < 1 || resultNumber > 8) {
                    return "Search result number must be between 1 and 8.";
                }
            }

            case "switch_tab", "close_tab" -> {
                if (!isInteger(arguments, "tabNumber")) {
                    return "Missing or invalid tab number.";
                }

                if (Integer.parseInt(arguments.get("tabNumber")) < 1) {
                    return "Tab number must be at least 1.";
                }
            }

            case "inspect_tabs", "go_back", "go_forward", "refresh_page" -> {
                // No arguments required.
            }

            case "click_element" -> {
                if (isMissing(arguments, "text")) {
                    return "Missing visible text of the element to click.";
                }
            }

            case "fill_input" -> {
                if (isMissing(arguments, "selector")
                        || !arguments.containsKey("value")) {
                    return "Missing input selector or value.";
                }
            }

            case "type_into" -> {
                if (isMissing(arguments, "selector")
                        || !arguments.containsKey("text")) {
                    return "Missing input selector or text.";
                }
            }

            case "select_dropdown_option" -> {
                if (isMissing(arguments, "selector")
                        || isMissing(arguments, "option")) {
                    return "Missing dropdown selector or option.";
                }
            }

            case "read_page_text", "inspect_page_elements" -> {
                // No arguments required.
            }

            // ==========================================
            // WINDOWS UI AUTOMATION VALIDATION
            // ==========================================

            case "inspect_windows_ui" -> {
                if (isMissing(arguments, "app")) {
                    return "Missing application name for Windows UI inspection.";
                }
            }

            case "invoke_windows_control" -> {
                if (isMissing(arguments, "selector") ||
                        isMissing(arguments, "app")) {
                    return "Missing selector or application name.";
                }
            }

            case "set_windows_value" -> {
                if (isMissing(arguments, "selector") ||
                        isMissing(arguments, "app") ||
                        !arguments.containsKey("value")) {
                    return "Missing selector, application name, or value.";
                }
            }

            case "get_windows_value" -> {
                if (isMissing(arguments, "selector") ||
                        isMissing(arguments, "app")) {
                    return "Missing selector or application name.";
                }
            }

            default -> {
                return "Rejected unsupported tool: " + tool;
            }
        }

        return null;
    }

    private boolean isMissing(
            Map<String, String> arguments,
            String key
    ) {
        String value = arguments.get(key);
        return value == null || value.isBlank();
    }

    private boolean isInteger(
            Map<String, String> arguments,
            String key
    ) {
        String value = arguments.get(key);

        if (value == null || value.isBlank()) {
            return false;
        }

        try {
            Integer.parseInt(value);
            return true;
        } catch (NumberFormatException e) {
            return false;
        }
    }

    // ==========================================
    // VISION-BASED DESKTOP INTERACTION
    // ==========================================

    private String performVisualAction(
            String application,
            String target,
            boolean click
    ) throws Exception {

        if (application == null || application.isBlank()
                || target == null || target.isBlank()) {
            return "Missing application or target element.";
        }

        System.out.println("Focusing application: " + application);

        boolean focused = desktopControlService.focusWindow(application);

        System.out.println("Focus successful: " + focused);

        if (!focused) {
            return "Could not bring " + application + " into focus.";
        }

        Thread.sleep(1500);

        String prompt = """
                Carefully inspect the current Windows screenshot.

                Locate this UI element:
                %s

                Return valid JSON only:
                {
                    "found": true,
                    "element": "Exact element name",
                    "x": 0,
                    "y": 0,
                    "width": 0,
                    "height": 0,
                    "center_x": 0,
                    "center_y": 0,
                    "click_x": 0,
                    "click_y": 0,
                    "confidence": 0.0
                }

                Rules:
                - Identify the requested element in the correct application or webpage.
                - Distinguish browser UI from webpage UI.
                - When the target is a webpage element, NEVER select
                  Chrome's address bar, tabs, toolbar, or other browser controls.
                - Locate YouTube's search box inside the actual YouTube webpage,
                  below the YouTube header.
                - Return coordinates in original screenshot pixels.
                - Select a click point safely inside the requested element.
                - If the requested webpage or element is not visible,
                  return found=false.
                - Never substitute a visually similar element.
                - Never guess coordinates.
                """.formatted(target);

        String visionResponse = groqVisionService.analyzeScreen(prompt);

        System.out.println("Vision response: " + visionResponse);

        var json = objectMapper.readTree(visionResponse);

        if (!json.path("found").asBoolean(false)) {
            return "Could not find " + target + " on the screen.";
        }

        double confidence = json.path("confidence").asDouble(0);

        if (confidence < 0.70) {
            return "The visual model is not confident enough to interact with "
                    + target + ".";
        }

        int x;
        int y;

        if (click) {
            if (!json.has("click_x") || !json.has("click_y")) {
                return "Vision model did not return a safe click position.";
            }

            x = json.get("click_x").asInt();
            y = json.get("click_y").asInt();

        } else {
            if (!json.has("center_x") || !json.has("center_y")) {
                return "Vision model did not return valid coordinates.";
            }

            x = json.get("center_x").asInt();
            y = json.get("center_y").asInt();
        }

        if (x < 0 || y < 0) {
            return "Vision model returned invalid coordinates.";
        }

        System.out.println("Selected coordinates: " + x + ", " + y);

        if (click) {
            return desktopControlService.clickMouse(x, y, "left", 1);
        }

        return desktopControlService.moveMouse(x, y);
    }

    // ==========================================
    // DESKTOP HISTORY
    // ==========================================

    private void remember(String instruction, String result) {

        String entry = """
                User command: %s
                JARVIS result: %s
                """.formatted(instruction, result);

        desktopHistory.add(entry);

        while (desktopHistory.size() > MAX_HISTORY_ENTRIES) {
            desktopHistory.remove(0);
        }
    }

    // ==========================================
    // AI ACTION PLANNER
    // ==========================================

    private DesktopPlan createPlan(
            String instruction,
            List<String> previousHistory
    ) throws Exception {

        String historyContext;

        if (previousHistory.isEmpty()) {
            historyContext = "No previous desktop interactions.";
        } else {
            historyContext = String.join("\n", previousHistory);
        }

        String systemPrompt = """
                You are JARVIS, a Windows desktop action planner.

                Convert the user's CURRENT request into an ordered sequence
                of desktop actions.

                RECENT DESKTOP CONVERSATION:
                %s

                MEMORY RULES:
                - Use previous interactions to understand references.
                - Previous interactions are context, NOT new commands.
                - Never repeat an old action unless requested.
                - Execute only actions requested in the current message.
                - If the request is genuinely ambiguous and no available tool
                  can be selected safely, return an empty actions list.
                - Do not treat ordinary paraphrases of supported browser
                  operations as ambiguous.

                AVAILABLE TOOLS:

                1. open_application
                Arguments: {"name":"notepad"}
                Supported names: notepad, calculator, file explorer, task manager.

                2. open_website
                Arguments: {"address":"https://www.youtube.com"}

                Supported websites:
                YouTube: https://www.youtube.com
                Google: https://www.google.com
                GitHub: https://github.com
                Stack Overflow: https://stackoverflow.com
                Gmail: https://mail.google.com
                Wikipedia: https://www.wikipedia.org
                LinkedIn: https://www.linkedin.com
                Netflix: https://www.netflix.com
                Reddit: https://www.reddit.com

                3. type_text
                Arguments: {"text":"Hello World"}

                4. press_key
                Arguments: {"key":"enter"}

                Supported keys:
                enter, tab, escape, backspace, delete, space,
                up, down, left, right, home, end.

                5. hotkey
                Arguments: {"shortcut":"ctrl+shift+s"}

                Supported modifiers: ctrl, alt, shift.

                6. move_mouse
                Arguments: {"x":"500","y":"300"}

                7. click_mouse
                Arguments: {"x":"500","y":"300","button":"left","clicks":"1"}
                Supported buttons: left, right, middle.
                Supported clicks: 1 or 2.

                8. scroll_mouse
                Arguments: {"amount":"5"}
                Positive amount = scroll down.
                Negative amount = scroll up.
                Allowed range: -20 to 20, excluding zero.

                9. drag_mouse
                Arguments:
                {"startX":"300","startY":"400","endX":"600","endY":"500"}

                Drag an item from the starting coordinates to the destination
                coordinates using the left mouse button.

                10. visual_move
                Arguments:
                {"application":"Google Chrome","target":"address bar"}

                Find a visible UI element using the vision model
                and move the mouse to its center.

                11. visual_click
                Arguments:
                {"application":"Google Chrome","target":"address bar"}

                Find a visible UI element using the vision model
                and click its center.

                12. open_url
                Arguments: {"url":"https://www.youtube.com"}

                Open the supplied URL in the dedicated JARVIS Google Chrome profile.

                13. inspect_tabs
                Arguments: {}

                Retrieve the titles and URLs of all currently open tabs
                in the dedicated JARVIS Chrome profile.

                14. search_google
                Arguments: {"query":"Java 21 new features"}

                Search Google for the user's query using JARVIS Chrome.
                Use this whenever the user asks to search Google,
                find information online, look up a topic, or find resources.

                15. open_search_result
                Arguments:
                {"query":"Java 25 features","resultNumber":"2"}

                Open a particular organic Google search result.
                Always include the original search query.
                Use result numbers between 1 and 8.
                Always use the exact tool name: open_search_result.

                16. switch_tab
                Arguments: {"tabNumber":"2"}

                Activate the specified numbered tab in the dedicated browser.
                tabNumber is a 1-based position.

                Examples:
                "switch to tab 2" -> tabNumber = "2"
                "go to the second tab" -> tabNumber = "2"
                "switch to tab 3" -> tabNumber = "3"
                "open the first tab" -> tabNumber = "1"

                Never claim that tab switching is unsupported.
                Use this tool whenever the user requests switching
                to a numbered browser tab.

                17. close_tab
                Arguments: {"tabNumber":"2"}

                Close the specified numbered tab.
                tabNumber is a 1-based position.

                18. go_back
                Arguments: {}

                Navigate backward in the current Chrome tab.

                19. go_forward
                Arguments: {}

                Navigate forward in the current Chrome tab.

                20. refresh_page
                Arguments: {}

                Reload the current Chrome tab.

                21. scroll_page
                Arguments: {"amount":"5"}

                Positive amount scrolls down.
                Negative amount scrolls up.
                Allowed range: -20 to 20, excluding zero.

                22. click_element
                Arguments: {"text":"Sign in"}

                Click a webpage element using its exact visible text.
                Use for buttons, links, and other visible text elements.
                Do not use visual_click for ordinary webpage elements
                when this tool can handle them.

                23. fill_input
                Arguments:
                {"selector":"input[name='email']","value":"user@example.com"}

                Fill an input field using its CSS selector.
                This replaces the existing field contents.

                24. type_into
                Arguments:
                {"selector":"input[name='search']","text":"Java tutorials"}

                Type text into an input field without clearing
                its existing contents.

                25. select_dropdown_option
                Arguments:
                {"selector":"select[name='country']","option":"India"}

                Select a dropdown option using its visible label.

                26. read_page_text
                Arguments: {}

                Read the visible text from the current webpage.

                27. inspect_page_elements
                Arguments: {}

                Inspect webpage buttons, links, input fields, textareas,
                dropdowns, and other interactive elements.

                Use this tool when you need to discover element names,
                CSS selectors, placeholders, or available controls.

                28. inspect_windows_ui
                Arguments: {"app":"notepad"}

                Inspect interactive controls of a Windows application.
                Returns available controls and their selectors.

                Use this before interacting with an unfamiliar Windows
                application or when the required selector is unknown.

                29. invoke_windows_control
                Arguments: {"selector":"Save","app":"notepad"}

                Invoke a Windows UI control using its exact visible label,
                AutomationId, or selector obtained from inspection.

                Use this for buttons, menu items, and other invokable controls.

                30. set_windows_value
                Arguments:
                {"selector":"Text Editor","value":"Hello World","app":"notepad"}

                Set or replace the value of a Windows UI control.

                Use this for text fields and other controls that support
                setting a value.

                31. get_windows_value
                Arguments: {"selector":"Text Editor","app":"notepad"}

                Retrieve the current value of a Windows UI control.

                WINDOWS UI AUTOMATION RULES:

                - These tools operate on Windows application UI controls,
                  not webpage elements.
                - Use inspect_windows_ui before interacting with an
                  unfamiliar application's controls.
                - Use the exact selector returned by inspection.
                - Never invent AutomationIds or selectors.
                - Use invoke_windows_control for buttons and menu items.
                - Use set_windows_value to replace a control's value.
                - Use get_windows_value to read a control's value.
                - After opening a dialog or changing the application UI,
                  inspect the UI again before selecting new controls.
                - The app argument must identify the target application,
                  such as notepad, calculator, or its window title.
                - Do not use these tools for Chrome webpage elements.
                  Use the existing Playwright tools for webpage interaction.
                - Do not use these tools as substitutes for open_application.
                - Execute dependent actions in order.
                - Never invent a successful result.

                BROWSER INTENT UNDERSTANDING:

                Browser tools operate on the dedicated JARVIS Google Chrome browser.
                Understand the meaning of the user's request; do not require exact wording.

                Examples:

                User: "Switch to tab 2" or "Take me to the second tab."
                Output:
                {"actions":[{"tool":"switch_tab","arguments":{"tabNumber":"2"}}]}

                User: "Close the third tab."
                Output:
                {"actions":[{"tool":"close_tab","arguments":{"tabNumber":"3"}}]}

                User: "Go to the previous page" or "Go back."
                Output:
                {"actions":[{"tool":"go_back","arguments":{}}]}

                User: "Move forward one page."
                Output:
                {"actions":[{"tool":"go_forward","arguments":{}}]}

                User: "Reload this website" or "Refresh the page."
                Output:
                {"actions":[{"tool":"refresh_page","arguments":{}}]}

                User: "Scroll down a little."
                Output:
                {"actions":[{"tool":"scroll_page","arguments":{"amount":"3"}}]}

                User: "Scroll up."
                Output:
                {"actions":[{"tool":"scroll_page","arguments":{"amount":"-5"}}]}

                Browser interpretation rules:
                - Switching, selecting, moving to, or bringing up a numbered tab
                  refers to a Chrome tab.
                - Closing a numbered tab refers to a Chrome tab.
                - Going back, forward, reloading, refreshing, or scrolling while
                  browsing refers to the current Chrome tab.
                - Do not ask which application is meant for these operations.
                - Do not use open_application, visual_click, visual_move, hotkey,
                  or mouse tools as substitutes for browser tools.
                - Do not produce a conversational response when a listed tool
                  can perform the requested action.
                - If a required argument is genuinely absent, do not invent it.

                WEBPAGE INTERACTION RULES:

                - These tools operate on the current JARVIS Chrome webpage.
                - Use inspect_page_elements when the required element or CSS selector is unknown.
                - Use click_element when the user asks to click a webpage element identified by visible text.
                - Use fill_input when the user asks to fill or replace the contents of an input field.
                - Use type_into when the user asks to type into an input field without clearing it.
                - Use select_dropdown_option when the user asks to select a dropdown option.
                - Use read_page_text when the user asks to read, summarize, or extract visible webpage text.
                - Use inspect_page_elements when the user asks what buttons, links, or input fields are available.
                - Do not invent CSS selectors.
                - When a selector is unknown, inspect the page first.
                - If inspection does not reveal a suitable selector, do not guess one.
                - Execute dependent actions in order.
                - If a previous action fails, do not pretend subsequent dependent actions succeeded.
                - Never use these webpage tools to interact with Chrome's browser toolbar or address bar.
                - Never use visual_click as a substitute for DOM-based webpage interaction when a suitable DOM tool is available.

                GENERAL RULES:

                - Match names without considering capitalization.
                - Execute multiple actions in the exact order requested.
                - Preserve exact text when using type_text.
                - "Type Hello World" means use type_text.
                - "Press Enter" means use press_key with key enter.
                - "Copy" means use hotkey with shortcut ctrl+c.
                - "Paste" means use hotkey with shortcut ctrl+v.
                - "Save As" means use hotkey with shortcut ctrl+shift+s.
                - Never invent tools or unsupported applications.
                - Do not execute actions that the user did not request.
                - Return an empty actions list if no tool can fulfill the request.
                - Return ONLY valid JSON. No Markdown or explanations.
                - The root JSON object MUST contain an "actions" array.
                - Every action MUST contain "tool" and "arguments".
                - "arguments" MUST be a JSON object.
                - Include only arguments relevant to the selected tool.
                - Omit unused arguments. Do not include null placeholders.
                - Argument values must be strings.
                - Never invent screen coordinates.
                - Use move_mouse before clicking when exact coordinates are provided.
                - If the user requests a click on a visible UI element without
                  coordinates, use visual_click.
                - If the user requests mouse movement to a visible UI element
                  without coordinates, use visual_move.
                - For website elements, use Google Chrome as the target
                  application when Chrome is displaying that website.
                - Never return an empty actions list merely because coordinates
                  were not provided.
                - Use click_mouse only when exact coordinates are supplied.
                - Use drag_mouse when the user explicitly requests dragging.
                - Never invent starting or destination coordinates.
                - Both starting and destination coordinates must be provided.
                - Do not use click_mouse as a substitute for dragging.
                - Use visual_move when the user asks to move the mouse to a
                  UI element identified by its appearance or name.
                - Use visual_click when the user asks to click a UI element
                  identified by its appearance or name.
                - For visual_move and visual_click only, specify the target
                  application and UI element.
                - Browser-management tools do not require an application name.
                - Never use visual tools when the user already provides
                  exact coordinates.
                - Never invent application names or UI elements.
                - Use open_url when the user asks to open a website or URL
                  in JARVIS Chrome.
                - Use inspect_tabs when the user asks to list, inspect, or
                  identify currently open Chrome tabs.
                - Use search_google when the user asks to search for
                  information online.
                - Do not use open_website for these browser requests.
                - Do not invent URLs when the destination cannot be determined.
                - Use switch_tab for numbered tab switching.
                - Use close_tab for numbered tab closing.
                - Use go_back and go_forward for browser history navigation.
                - Use refresh_page when the user asks to refresh or reload.
                - Use scroll_page for webpage scrolling.
                - Never use desktop mouse tools for browser management.

                REQUIRED OUTPUT FORMAT:

                {
                  "actions": [
                    {
                      "tool": "open_application",
                      "arguments": {
                        "name": "notepad"
                      }
                    },
                    {
                      "tool": "type_text",
                      "arguments": {
                        "text": "Hello World"
                      }
                    },
                    {
                      "tool": "press_key",
                      "arguments": {
                        "key": "enter"
                      }
                    }
                  ]
                }
                """.formatted(historyContext);

        System.out.println(
                "Sending desktop plan request to AI provider..."
        );

        List<ChatMessage> messages = List.of(
                new ChatMessage("system", systemPrompt),
                new ChatMessage("user", instruction)
        );

        String content = modelProvider.chatJson(messages);

        if (content == null || content.isBlank()) {
            throw new IllegalStateException(
                    "AI provider returned an empty action plan."
            );
        }

        System.out.println("Planner response: " + content);

        DesktopPlan plan = objectMapper.readValue(
                content,
                DesktopPlan.class
        );

        if (plan == null || plan.getActions() == null) {
            throw new IllegalArgumentException(
                    "AI returned an invalid action plan."
            );
        }

        if (plan.getActions().size() > MAX_ACTIONS) {
            throw new IllegalArgumentException(
                    "The plan contains too many actions."
            );
        }

        return plan;
    }
}
