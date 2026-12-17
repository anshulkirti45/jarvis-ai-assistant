
package com.anshul.jarvis.Controller;

import com.anshul.jarvis.agent.DesktopAgentService;
import com.anshul.jarvis.ai.ChatMessage;
import com.anshul.jarvis.ai.ModelProvider;
import com.anshul.jarvis.dto.DesktopPlan;
import com.anshul.jarvis.dto.JarvisProcessResponse;

import org.springframework.web.bind.annotation.*;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.node.ArrayNode;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@RestController
@RequestMapping("/api/jarvis")
public class JarvisController {

    private final ModelProvider modelProvider;
    private final DesktopAgentService desktopAgentService;
    private final ObjectMapper objectMapper = new ObjectMapper();

    private final List<ChatMessage> conversationHistory =
            new ArrayList<>();

    private static final int MAX_HISTORY_MESSAGES = 20;

    // Most recent successfully saved Google search.
    private String lastGoogleSearchQuery;

    public JarvisController(
            ModelProvider modelProvider,
            DesktopAgentService desktopAgentService
    ) {
        this.modelProvider = modelProvider;
        this.desktopAgentService = desktopAgentService;
    }

    @GetMapping("/test")
    public Map<String, String> test() {
        System.out.println("JARVIS TEST ENDPOINT HIT!");
        return Map.of("status", "working");
    }

    @PostMapping("/ask")
    public synchronized Map<String, String> ask(
            @RequestBody Map<String, String> request
    ) {

        String prompt = request.get("message");

        if (prompt == null || prompt.isBlank()) {
            throw new IllegalArgumentException(
                    "The message field cannot be empty"
            );
        }

        ChatMessage userPrompt = new ChatMessage("user", prompt);
        conversationHistory.add(userPrompt);

        try {
            List<ChatMessage> messages = new ArrayList<>();

            messages.add(new ChatMessage(
                    "system",
                    "You are JARVIS, a helpful personal AI assistant. "
                            + "Remember the conversation context and use previous "
                            + "messages when answering follow-up questions. "
                            + "Be natural, concise, and helpful."
            ));

            messages.addAll(conversationHistory);

            String answer = modelProvider.chat(messages);

            conversationHistory.add(
                    new ChatMessage("assistant", answer)
            );

            trimHistory();

            return Map.of("answer", answer);

        } catch (Exception e) {
            conversationHistory.remove(userPrompt);
            throw e;
        }
    }

    @PostMapping("/desktop")
    public Map<String, String> desktop(
            @RequestBody Map<String, String> request
    ) {

        String instruction = request.get("message");

        if (instruction == null || instruction.isBlank()) {
            throw new IllegalArgumentException(
                    "Message field can't be null"
            );
        }

        String result = desktopAgentService.execute(instruction);

        return Map.of("answer", result);
    }

    @PostMapping("/process")
    public synchronized Map<String, String> process(
            @RequestBody Map<String, String> request
    ) {

        String prompt = request.get("message");

        if (prompt == null || prompt.isBlank()) {
            throw new IllegalArgumentException(
                    "The message field cannot be empty"
            );
        }

        ChatMessage userPrompt = new ChatMessage("user", prompt);
        conversationHistory.add(userPrompt);

        try {

            // -------------------------------------------------
            // 1. Handle numbered Google result follow-ups.
            // -------------------------------------------------

            Integer resultNumber =
                    getRequestedSearchResultNumber(prompt);

            if (resultNumber != null) {

                if (lastGoogleSearchQuery == null
                        || lastGoogleSearchQuery.isBlank()) {

                    String answer =
                            "I don't have a saved Google search. "
                                    + "Please search Google first.";

                    addAssistantMessage(answer);

                    return Map.of(
                            "type", "CHAT",
                            "answer", answer
                    );
                }

                Map<String, String> arguments = new HashMap<>();

                arguments.put("query", lastGoogleSearchQuery);
                arguments.put(
                        "resultNumber",
                        String.valueOf(resultNumber)
                );

                Map<String, Object> action = new HashMap<>();

                action.put("tool", "open_search_result");
                action.put("arguments", arguments);

                Map<String, Object> planData = new HashMap<>();

                planData.put("actions", List.of(action));

                String planJson =
                        objectMapper.writeValueAsString(planData);

                DesktopPlan plan = objectMapper.readValue(
                        planJson,
                        DesktopPlan.class
                );

                String executionResult =
                        desktopAgentService.executePlan(plan, prompt);

                addAssistantMessage(executionResult);

                return Map.of(
                        "type", "ACTION",
                        "answer", executionResult
                );
            }

            // -------------------------------------------------
            // 2. Normal AI-first CHAT / ACTION processing.
            // -------------------------------------------------

            List<ChatMessage> messages = new ArrayList<>();

            messages.add(new ChatMessage(
                    "system",
                    """
                    You are JARVIS, a personal desktop AI assistant.

                    Analyze every user message and decide whether it requires
                    a normal conversational answer or a desktop action.

                    Return ONLY valid JSON. Do not use Markdown code fences.

                    For normal conversation, return:
                    {
                      "type": "CHAT",
                      "response": "Your conversational answer",
                      "actions": []
                    }

                    For desktop actions, return:
                    {
                      "type": "ACTION",
                      "response": "A short message describing what you will do",
                      "actions": [
                        {
                          "tool": "tool_name",
                          "arguments": {
                            "argument_name": "argument_value"
                          }
                        }
                      ]
                    }

                    AVAILABLE DESKTOP TOOLS:

                    1. open_application
                       Arguments: name

                    2. open_website
                       Arguments: address

                    3. type_text
                       Arguments: text

                    4. press_key
                       Arguments: key

                    5. hotkey
                       Arguments: shortcut

                    6. move_mouse
                       Arguments: x, y

                    7. click_mouse
                       Arguments: x, y, button, clicks

                    8. scroll_mouse
                       Arguments: amount

                    9. drag_mouse
                       Arguments: startX, startY, endX, endY

                    10. visual_move
                        Arguments: application, target

                    11. visual_click
                        Arguments: application, target

                    12. open_url
                        Arguments: url
                        Opens the supplied URL in JARVIS Chrome.

                    13. inspect_tabs
                        Arguments: {}

                    14. search_google
                        Arguments: query
                        Searches Google and saves organic result URLs internally.
                        Use the exact tool name: search_google.

                    15. open_search_result
                        Arguments: query, resultNumber
                        Opens a previously saved Google search result.
                        resultNumber must be a string from 1 to 8.
                        Do not perform another search for this action.

                    16. switch_tab
                        Arguments: tabNumber
                        Switch to a numbered Chrome tab.
                        Example: "Switch to tab 2" -> tabNumber "2".

                    17. close_tab
                        Arguments: tabNumber
                        Close a numbered Chrome tab.

                    18. go_back
                        Arguments: {}
                        Navigate to the previous page.

                    19. go_forward
                        Arguments: {}
                        Navigate forward.

                    20. refresh_page
                        Arguments: {}
                        Reload the current page.

                    21. scroll_page
                        Arguments: amount
                        Positive amount scrolls down; negative amount scrolls up.

                    22. click_element
                        Arguments: text
                        Clicks an element on the current webpage using its visible text.
                        Example: {"text":"Sign in"}

                    23. fill_input
                        Arguments: selector, value
                        Fills a webpage input using its CSS selector.
                        Example: {"selector":"input[name='email']","value":"user@example.com"}

                    24. type_into
                        Arguments: selector, text
                        Types text into a webpage input using its CSS selector.
                        Example: {"selector":"input[name='search']","text":"Java tutorials"}

                    25. select_dropdown_option
                        Arguments: selector, option
                        Selects an option from a native HTML dropdown.
                        Example: {"selector":"select[name='country']","option":"India"}

                    26. read_page_text
                        Arguments: {}
                        Reads the visible text content of the current webpage.

                    27. inspect_page_elements
                        Arguments: {}
                        Inspects interactive webpage elements, including buttons, links,
                        inputs, textareas and dropdowns. Returns their text and attributes.

                    28. inspect_windows_ui
                        Arguments: app
                        Inspects the UI controls of a native Windows application.
                        Returns available controls and their selectors.
                        Example: "Inspect Notepad" -> app "notepad".

                    29. invoke_windows_control
                        Arguments: selector, app
                        Invokes a Windows UI control using its observed selector.
                        Example: invoke a button in Notepad.

                    30. set_windows_value
                        Arguments: selector, value, app
                        Sets the value of a Windows UI control using its observed selector.
                        Example: enter text into a Windows input field.

                    31. get_windows_value
                        Arguments: selector, app
                        Reads the current value of a Windows UI control.

                    RULES:

                    - Use CHAT for questions, explanations, greetings,
                      coding help, and general conversation.

                    - Use ACTION when the user wants the computer to
                      perform an operation.

                    - You may return multiple actions when necessary.

                    - Keep actions in the order requested.

                    - Use only the tools listed above.

                    - All argument values must be strings.

                    - Do not invent coordinates.

                    - If required information is missing, ask a question
                      using CHAT.

                    - Never claim an action has already succeeded.

                    - Do not perform destructive or sensitive actions
                      without confirmation.

                    - Use previous conversation messages to understand
                      follow-up instructions.

                    - Every item in the actions array MUST be a JSON object.

                    - Never insert empty strings, null values, or standalone strings
                      into the actions array.

                    - Each action must contain exactly the tool name and its arguments.

                    - Do not insert separators or empty entries between actions.

                    - Never tell the user that an available tool is unsupported.

                    - Choose browser tools for Chrome operations and Windows UI tools
                      for native Windows application operations.

                    CHROME RULES:

                    - Chrome is the default and only browser for JARVIS.

                    - Whenever the user asks to open a website, URL, or
                      web page, use open_url.

                    - Never use open_website for browser navigation.

                    - Use inspect_tabs when the user asks about open tabs.

                    - If the user provides a domain without a protocol,
                      construct its HTTPS URL.

                    - Preserve exact URLs supplied by the user.

                    - Do not use visual tools to open URLs.

                    - Use search_google when the user asks to search
                      or look up information online.

                    - Use open_search_result only for a numbered result
                      from a previous Google search.

                    - Never invent a search result URL.

                    - The exact tool names are search_google and
                      open_search_result.

                    - Use switch_tab whenever the user requests a numbered tab.

                    - Use close_tab whenever the user requests closing a numbered tab.

                    - Use go_back and go_forward for browser history navigation.

                    - Use refresh_page for reload or refresh requests.

                    - Use scroll_page for webpage scrolling.

                    - Never use CHAT to respond that these supported browser operations
                      are unavailable.

                    - These tools operate on the dedicated JARVIS Chrome browser.

                    - Use inspect_page_elements before interacting with an unfamiliar webpage.

                    - Use click_element to click an element by its exact visible text.

                    - Use fill_input to fill an input with a CSS selector.

                    - Use type_into to type into an input with a CSS selector.

                    - Use select_dropdown_option only for native HTML select elements.

                    - Use read_page_text when the user asks to read or summarize the current webpage.

                    - Never invent CSS selectors. Obtain selectors from inspect_page_elements.

                    - If an element cannot be identified reliably, ask the user for clarification.

                    - Use these browser interaction tools only on the current JARVIS Chrome page.

                    WINDOWS UI AUTOMATION RULES:

                    - You can control native Windows applications using the WinApp CLI tools.

                    - These tools are separate from Chrome browser automation.

                    - Never claim that you can only inspect webpages or Google Chrome.

                    - When the user asks to inspect a Windows application's controls,
                      use inspect_windows_ui.

                    - Always inspect an application's UI before interacting with
                      unfamiliar controls.

                    - Use the exact selectors returned by inspect_windows_ui.
                      Never invent AutomationIds, control names, or selectors.

                    - Use invoke_windows_control to click or invoke a control.

                    - Use set_windows_value to enter or change a control's value.

                    - Use get_windows_value to read a control's current value.

                    - The app argument should identify the target Windows application,
                      preferably using its process name or window title.

                    - After opening a dialog, changing a screen, or performing an action
                      that changes the UI, inspect the application again before
                      interacting with newly appearing controls.

                    - Do not use Chrome tools for native Windows application controls.
                    - For typing ordinary text into an already focused Windows application,
                      prefer type_text instead of set_windows_value.
                            
                    - Before using type_text, ensure the target application is restored
                      and focused.
                            
                    - Use set_windows_value only when the user wants to modify a specific
                      UI control and its selector has been obtained through inspection.
                            
                    - Never ask the user to provide a selector when type_text can
                      accomplish the requested operation.

                    WINDOWS AUTOMATION EXAMPLES:

                    - "Inspect Notepad" ->
                      inspect_windows_ui with app "notepad".

                    - "Click the Save button in Notepad" ->
                      invoke_windows_control using the observed Save button selector.

                    - "Enter some text into a Windows application" ->
                      inspect_windows_ui first, then use set_windows_value
                      with the observed selector when appropriate.

                    - "Read the value of this Windows control" ->
                      get_windows_value using the observed selector.

                    BROWSER INTERACTION EXAMPLES:

                    - "Click Sign in" -> click_element with text "Sign in".

                    - "Enter my email in the email field" -> inspect_page_elements first,
                      then fill_input using the observed CSS selector.

                    - "Search for Java tutorials in the search box" -> inspect_page_elements
                      first, then fill_input or type_into using the observed selector.

                    - "Select India from the country dropdown" -> inspect_page_elements
                      first, then select_dropdown_option using the observed selector.

                    - "Read this webpage" -> read_page_text.

                    - "Show me the buttons and input fields on this page" -> inspect_page_elements.
                    
                    WINDOW MANAGEMENT RULES:
                    - If the requested application is already running, do not use open_application.
                    - Use focus_window to bring its existing window to the foreground.
                    - If the existing window is minimized, restore and focus that same window.
                    - Use open_application only when the application is not already running.
                    - After focusing the target application, use type_text for ordinary text entry.
                    - Never launch another instance just to type text into an existing application.

                    REQUIRED OUTPUT FORMAT:

                    {
                      "type": "ACTION",
                      "response": "Opening the requested item.",
                      "actions": [
                        {
                          "tool": "open_url",
                          "arguments": {
                            "url": "https://github.com"
                          }
                        }
                      ]
                    }
                    """
            ));

            messages.addAll(conversationHistory);

            String jsonResponse = modelProvider.chatJson(messages);

            // Parse the raw JSON response.
            JsonNode root = objectMapper.readTree(jsonResponse);

            // Remove empty or null entries from the actions array.
            JsonNode actionsNode = root.get("actions");

            if (actionsNode != null && actionsNode.isArray()) {

                ArrayNode actions = (ArrayNode) actionsNode;

                for (int i = actions.size() - 1; i >= 0; i--) {

                    JsonNode action = actions.get(i);

                    if (action == null
                            || action.isNull()
                            || (action.isTextual() && action.asText().isBlank())) {

                        actions.remove(i);
                    }
                }
            }

            // Deserialize the cleaned JSON.
            String cleanedJson = objectMapper.writeValueAsString(root);

            JarvisProcessResponse aiResult =
                    objectMapper.readValue(
                            cleanedJson,
                            JarvisProcessResponse.class
                    );

            if (aiResult == null || aiResult.getType() == null) {
                throw new IllegalStateException(
                        "AI returned an invalid response"
                );
            }

            String type = aiResult.getType()
                    .trim()
                    .toUpperCase(Locale.ROOT);

            // -------------------------------------------------
            // 3. Normal conversation.
            // -------------------------------------------------

            if ("CHAT".equals(type)) {

                String answer = aiResult.getResponse();

                if (answer == null || answer.isBlank()) {
                    throw new IllegalStateException(
                            "AI returned an empty chat response"
                    );
                }

                addAssistantMessage(answer);

                return Map.of(
                        "type", "CHAT",
                        "answer", answer
                );
            }

            // -------------------------------------------------
            // 4. Desktop action execution.
            // -------------------------------------------------

            if ("ACTION".equals(type)) {

                if (aiResult.getActions() == null
                        || aiResult.getActions().isEmpty()) {

                    throw new IllegalStateException(
                            "AI returned an ACTION without any actions"
                    );
                }

                DesktopPlan plan = new DesktopPlan();
                plan.setActions(aiResult.getActions());

                String executionResult =
                        desktopAgentService.executePlan(plan, prompt);

                // Remember the Google query only if the search
                // action actually completed and saved its results.
                rememberSuccessfulGoogleSearch(
                        aiResult,
                        executionResult
                );

                addAssistantMessage(executionResult);

                return Map.of(
                        "type", "ACTION",
                        "answer", executionResult
                );
            }

            throw new IllegalStateException(
                    "Unknown AI response type: " + type
            );

        } catch (Exception e) {

            conversationHistory.remove(userPrompt);

            throw new RuntimeException(
                    "Failed to process JARVIS request: " + e.getMessage(),
                    e
            );
        }
    }

    private void rememberSuccessfulGoogleSearch(
            JarvisProcessResponse aiResult,
            String executionResult
    ) {

        if (aiResult.getActions() == null
                || executionResult == null
                || !executionResult.contains("JARVIS saved ")) {
            return;
        }

        for (var action : aiResult.getActions()) {

            if (action == null || action.getTool() == null
                    || action.getArguments() == null) {
                continue;
            }

            String tool = action.getTool()
                    .trim()
                    .toLowerCase(Locale.ROOT)
                    .replace(" ", "_");

            if (!"search_google".equals(tool)) {
                continue;
            }

            String query = action.getArguments().get("query");

            if (query != null && !query.isBlank()) {
                lastGoogleSearchQuery = query.trim();

                System.out.println(
                        "Controller saved Google query: "
                                + lastGoogleSearchQuery
                );
            }
        }
    }

    private Integer getRequestedSearchResultNumber(String prompt) {

        if (prompt == null || prompt.isBlank()) {
            return null;
        }

        String text = prompt.trim();

        Pattern pattern = Pattern.compile(
                "(?i)\\b(?:open|click|visit)\\s+(?:the\\s+)?"
                        + "(?:(first|second|third|fourth|fifth|sixth|seventh|eighth"
                        + "|1st|2nd|3rd|4th|5th|6th|7th|8th|[1-8])"
                        + "\\s+(?:(?:google|search)\\s+)?"
                        + "(?:result|link|one)"
                        + "|(?:result|link)\\s+"
                        + "(first|second|third|fourth|fifth|sixth|seventh|eighth"
                        + "|1st|2nd|3rd|4th|5th|6th|7th|8th|[1-8]))\\b"
        );

        Matcher matcher = pattern.matcher(text);

        if (!matcher.find()) {
            return null;
        }

        String position = matcher.group(1) != null
                ? matcher.group(1)
                : matcher.group(2);

        position = position.toLowerCase(Locale.ROOT);

        return switch (position) {
            case "first", "1st", "1" -> 1;
            case "second", "2nd", "2" -> 2;
            case "third", "3rd", "3" -> 3;
            case "fourth", "4th", "4" -> 4;
            case "fifth", "5th", "5" -> 5;
            case "sixth", "6th", "6" -> 6;
            case "seventh", "7th", "7" -> 7;
            case "eighth", "8th", "8" -> 8;
            default -> null;
        };
    }

    private void addAssistantMessage(String answer) {

        conversationHistory.add(
                new ChatMessage("assistant", answer)
        );

        trimHistory();
    }

    private void trimHistory() {

        while (conversationHistory.size() > MAX_HISTORY_MESSAGES) {
            conversationHistory.remove(0);
        }
    }
}
