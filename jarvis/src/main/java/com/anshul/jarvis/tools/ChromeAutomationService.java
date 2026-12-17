
package com.anshul.jarvis.tools;

import com.microsoft.playwright.Browser;
import com.microsoft.playwright.BrowserContext;
import com.microsoft.playwright.Locator;
import com.microsoft.playwright.Page;
import com.microsoft.playwright.Playwright;

import org.springframework.stereotype.Service;

import java.io.File;
import java.net.URI;
import java.net.URLDecoder;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

@Service
public class ChromeAutomationService {

    private static final String CDP_URL =
            "http://127.0.0.1:9222";

    private static final String PROFILE_PATH =
            "D:\\Jarvis\\chrome-profile";

    private Process chromeProcess;

    private String lastSearchQuery;

    private final List<SearchResult> lastSearchResults =
            new ArrayList<>();

    private record SearchResult(String title, String url) {
    }

    // --------------------------------------------------
    // CHROME STARTUP
    // --------------------------------------------------

    private synchronized boolean ensureChromeRunning() {

        if (isChromeDebuggingAvailable()) {
            return true;
        }

        try {
            String chromePath = findChromeExecutable();

            if (chromePath == null) {
                System.err.println("Google Chrome executable not found.");
                return false;
            }

            ProcessBuilder builder = new ProcessBuilder(
                    chromePath,
                    "--remote-debugging-port=9222",
                    "--user-data-dir=" + PROFILE_PATH,
                    "--no-first-run",
                    "--no-default-browser-check"
            );

            builder.redirectErrorStream(true);

            builder.redirectOutput(
                    new File("D:\\Jarvis\\chrome-startup.log")
            );

            chromeProcess = builder.start();

            for (int i = 0; i < 30; i++) {

                if (isChromeDebuggingAvailable()) {
                    System.out.println(
                            "JARVIS Chrome started successfully."
                    );
                    return true;
                }

                if (!chromeProcess.isAlive()) {
                    System.err.println("Chrome exited unexpectedly.");
                    return false;
                }

                Thread.sleep(500);
            }

            System.err.println(
                    "Chrome debugging endpoint did not become available."
            );

            return false;

        } catch (Exception e) {
            e.printStackTrace();
            return false;
        }
    }

    private String findChromeExecutable() {

        String programFiles = System.getenv("ProgramFiles");
        String programFilesX86 = System.getenv("ProgramFiles(x86)");
        String localAppData = System.getenv("LOCALAPPDATA");

        String[] possiblePaths = {

                programFiles == null ? null :
                        programFiles + "\\Google\\Chrome\\Application\\chrome.exe",

                programFilesX86 == null ? null :
                        programFilesX86 + "\\Google\\Chrome\\Application\\chrome.exe",

                localAppData == null ? null :
                        localAppData + "\\Google\\Chrome\\Application\\chrome.exe"
        };

        for (String path : possiblePaths) {

            if (path != null && new File(path).exists()) {
                return path;
            }
        }

        return null;
    }

    private boolean isChromeDebuggingAvailable() {

        try {
            HttpClient client = HttpClient.newBuilder()
                    .connectTimeout(Duration.ofSeconds(2))
                    .build();

            HttpRequest request = HttpRequest.newBuilder()
                    .uri(URI.create(CDP_URL + "/json/version"))
                    .timeout(Duration.ofSeconds(2))
                    .GET()
                    .build();

            HttpResponse<String> response = client.send(
                    request,
                    HttpResponse.BodyHandlers.ofString()
            );

            return response.statusCode() == 200;

        } catch (Exception e) {
            return false;
        }
    }

    // --------------------------------------------------
    // OPEN WEBSITE
    // --------------------------------------------------

    public String openUrl(String url) {

        if (url == null || url.isBlank()) {
            return "ERROR: URL cannot be empty.";
        }

        try {
            String normalizedUrl = url.trim();

            if (!normalizedUrl.matches("(?i)^https?://.*")) {
                normalizedUrl = "https://" + normalizedUrl;
            }

            URI uri = URI.create(normalizedUrl);

            if (!"http".equalsIgnoreCase(uri.getScheme())
                    && !"https".equalsIgnoreCase(uri.getScheme())) {

                return "ERROR: Only HTTP and HTTPS URLs are supported.";
            }

            if (uri.getHost() == null || uri.getHost().isBlank()) {
                return "ERROR: Invalid website address.";
            }

            if (!ensureChromeRunning()) {
                return "ERROR: Could not start or connect to JARVIS Chrome.";
            }

            try (Playwright playwright = Playwright.create()) {

                Browser browser = playwright.chromium()
                        .connectOverCDP(CDP_URL);

                if (browser.contexts().isEmpty()) {
                    return "ERROR: No Chrome browser context available.";
                }

                BrowserContext context = browser.contexts().get(0);
                Page page = context.newPage();

                page.navigate(
                        normalizedUrl,
                        new Page.NavigateOptions().setTimeout(30000)
                );

                return "Successfully opened: " + page.url()
                        + "\nTitle: " + page.title();
            }

        } catch (Exception e) {
            e.printStackTrace();
            return "ERROR: " + e.getMessage();
        }
    }

    // --------------------------------------------------
    // INSPECT OPEN TABS
    // --------------------------------------------------

    public String inspectTabs() {

        if (!ensureChromeRunning()) {
            return "ERROR: Could not start or connect to JARVIS Chrome.";
        }

        StringBuilder result = new StringBuilder();

        try (Playwright playwright = Playwright.create()) {

            Browser browser = playwright.chromium()
                    .connectOverCDP(CDP_URL);

            result.append("Chrome connected successfully!\n\n");

            int tabNumber = 1;

            for (BrowserContext context : browser.contexts()) {

                for (Page page : context.pages()) {

                    result.append("Tab ")
                            .append(tabNumber++)
                            .append("\n");

                    result.append("Title: ")
                            .append(page.title())
                            .append("\n");

                    result.append("URL: ")
                            .append(page.url())
                            .append("\n\n");
                }
            }

            if (tabNumber == 1) {
                result.append("No open tabs found.");
            }

        } catch (Exception e) {
            e.printStackTrace();
            return "ERROR: " + e.getMessage();
        }

        return result.toString();
    }

    // --------------------------------------------------
    // GOOGLE SEARCH
    // --------------------------------------------------

    public synchronized String searchGoogle(String query) {

        if (query == null || query.isBlank()) {
            return "ERROR: Search query cannot be empty.";
        }

        // Clear old results so they cannot be mistaken for this search.
        lastSearchQuery = null;
        lastSearchResults.clear();

        if (!ensureChromeRunning()) {
            return "ERROR: Could not start or connect to JARVIS Chrome.";
        }

        try (Playwright playwright = Playwright.create()) {

            Browser browser = playwright.chromium()
                    .connectOverCDP(CDP_URL);

            if (browser.contexts().isEmpty()) {
                return "ERROR: No Chrome browser context available.";
            }

            BrowserContext context = browser.contexts().get(0);
            Page page = context.newPage();

            String encodedQuery = URLEncoder.encode(
                    query.trim(),
                    StandardCharsets.UTF_8
            );

            String searchUrl =
                    "https://www.google.com/search?q=" + encodedQuery;

            page.navigate(
                    searchUrl,
                    new Page.NavigateOptions()
                            .setWaitUntil(
                                    com.microsoft.playwright.options.WaitUntilState.DOMCONTENTLOADED
                            )
                            .setTimeout(30000)
            );

            // Allow dynamically rendered result links to appear.
            page.waitForTimeout(2500);

            String bodyText = page.locator("body").innerText();
            String lowerBody = bodyText.toLowerCase(Locale.ROOT);

            if (lowerBody.contains("unusual traffic")
                    || lowerBody.contains("verify you are human")) {

                return "Google is requesting human verification. "
                        + "Please complete it in Chrome and search again.";
            }

            if (lowerBody.contains("before you continue")) {

                return "Google is showing a consent page. "
                        + "Please complete the consent step in Chrome.";
            }

            List<SearchResult> extractedResults = new ArrayList<>();

            // First attempt: links containing Google result headings.
            Locator resultLinks = page.locator("div#search a:has(h3)");

            int totalLinks = resultLinks.count();

            for (int i = 0;
                 i < totalLinks && extractedResults.size() < 8;
                 i++) {

                try {
                    Locator link = resultLinks.nth(i);
                    Locator heading = link.locator("h3").first();

                    String title = heading.innerText().trim();

                    // Get the resolved URL from the browser.
                    String resolvedUrl = String.valueOf(
                            link.evaluate("element => element.href")
                    );

                    addSearchResult(
                            extractedResults,
                            title,
                            resolvedUrl
                    );

                } catch (Exception ignored) {
                    // Skip malformed result entries.
                }
            }

            // Fallback: inspect individual Google result containers.
            if (extractedResults.size() < 3) {

                Locator containers = page.locator("div.MjjYud");

                int containerCount = containers.count();

                for (int i = 0;
                     i < containerCount && extractedResults.size() < 8;
                     i++) {

                    try {
                        Locator container = containers.nth(i);
                        Locator heading = container.locator("h3").first();

                        if (heading.count() == 0) {
                            continue;
                        }

                        String title = heading.innerText().trim();

                        Locator links = container.locator("a[href]");

                        for (int j = 0;
                             j < links.count() && extractedResults.size() < 8;
                             j++) {

                            Locator link = links.nth(j);

                            String resolvedUrl = String.valueOf(
                                    link.evaluate("element => element.href")
                            );

                            int previousSize = extractedResults.size();

                            addSearchResult(
                                    extractedResults,
                                    title,
                                    resolvedUrl
                            );

                            if (extractedResults.size() > previousSize) {
                                break;
                            }
                        }

                    } catch (Exception ignored) {
                        // Skip malformed containers.
                    }
                }
            }

            if (extractedResults.isEmpty()) {

                Object diagnostic = page.locator("a:has(h3)").evaluateAll(
                        """
                        elements => elements.slice(0, 10).map(a => ({
                            title: a.querySelector('h3')?.innerText,
                            href: a.href,
                            rawHref: a.getAttribute('href')
                        }))
                        """
                );

                String temp = "Google URL extraction diagnostic:\n"
                        + new com.fasterxml.jackson.databind.ObjectMapper()
                        .valueToTree(diagnostic).toPrettyString();
                System.out.println(temp);
                return temp;
            }

            lastSearchQuery = query.trim();
            lastSearchResults.addAll(extractedResults);

            return "Google search completed. JARVIS saved "
                    + lastSearchResults.size()
                    + " result URLs. The results are open in Chrome.";

        } catch (Exception e) {
            e.printStackTrace();
            return "ERROR while searching Google: " + e.getMessage();
        }
    }

    // --------------------------------------------------
    // SAVE A SEARCH RESULT
    // --------------------------------------------------

    private void addSearchResult(
            List<SearchResult> results,
            String title,
            String rawUrl
    ) {

        if (title == null || title.isBlank()
                || rawUrl == null || rawUrl.isBlank()
                || results.size() >= 8) {

            return;
        }

        String normalizedUrl = normalizeGoogleResultUrl(rawUrl);

        if (normalizedUrl == null) {
            return;
        }

        boolean duplicate = results.stream()
                .anyMatch(result ->
                        result.url().equalsIgnoreCase(normalizedUrl)
                );

        if (!duplicate) {
            results.add(
                    new SearchResult(title, normalizedUrl)
            );
        }
    }

    // --------------------------------------------------
    // NORMALIZE GOOGLE RESULT URL
    // --------------------------------------------------


    private String normalizeGoogleResultUrl(String rawUrl) {

        if (rawUrl == null || rawUrl.isBlank()) {
            return null;
        }

        try {
            String url = rawUrl.trim();

            if (url.startsWith("//")) {
                url = "https:" + url;
            }

            if (url.startsWith("/")) {
                url = "https://www.google.com" + url;
            }

            URI uri = URI.create(url);

            String host = uri.getHost();

            if (host == null || host.isBlank()) {
                return null;
            }

            String lowerHost = host.toLowerCase(Locale.ROOT);
            String path = uri.getPath();

            String scheme = uri.getScheme();

            if (!"http".equalsIgnoreCase(scheme)
                    && !"https".equalsIgnoreCase(scheme)) {
                return null;
            }

            // Google now uses opaque /goto redirect tokens.
            // Preserve the complete URL; Chrome/Google will resolve it.
            if ((lowerHost.equals("google.com")
                    || lowerHost.equals("www.google.com"))
                    && "/goto".equals(path)) {

                String rawQuery = uri.getRawQuery();

                if (rawQuery == null || !rawQuery.contains("url=")) {
                    return null;
                }

                return uri.toString();
            }

            // Handle older Google /url redirect links.
            if ((lowerHost.equals("google.com")
                    || lowerHost.endsWith(".google.com"))
                    && "/url".equals(path)) {

                String rawQuery = uri.getRawQuery();

                if (rawQuery == null) {
                    return null;
                }

                for (String parameter : rawQuery.split("&")) {

                    String[] parts = parameter.split("=", 2);

                    if (parts.length != 2) {
                        continue;
                    }

                    String key = URLDecoder.decode(
                            parts[0],
                            StandardCharsets.UTF_8
                    );

                    if (key.equals("url") || key.equals("q")) {

                        String destination = URLDecoder.decode(
                                parts[1],
                                StandardCharsets.UTF_8
                        );

                        URI destinationUri = URI.create(destination);

                        String destinationScheme = destinationUri.getScheme();

                        if (destinationUri.getHost() != null
                                && ("http".equalsIgnoreCase(destinationScheme)
                                || "https".equalsIgnoreCase(destinationScheme))) {

                            return destinationUri.toString();
                        }
                    }
                }

                return null;
            }

            // Reject other Google internal links.
            if (lowerHost.equals("google.com")
                    || lowerHost.endsWith(".google.com")
                    || lowerHost.equals("webcache.googleusercontent.com")) {
                return null;
            }

            return uri.toString();

        } catch (Exception e) {
            return null;
        }
    }


    // --------------------------------------------------
    // OPEN NUMBERED GOOGLE RESULT
    // --------------------------------------------------

    public synchronized String openGoogleResult(
            String query,
            int resultNumber
    ) {

        if (query == null || query.isBlank()) {
            return "ERROR: Search query cannot be empty.";
        }

        if (resultNumber < 1 || resultNumber > 8) {
            return "ERROR: Result number must be between 1 and 8.";
        }

        if (lastSearchQuery == null || lastSearchResults.isEmpty()) {

            return "No saved Google search results are available. "
                    + "Please perform a Google search first.";
        }

        if (!lastSearchQuery.equalsIgnoreCase(query.trim())) {

            return "The requested query does not match the most recent "
                    + "saved Google search.";
        }

        if (resultNumber > lastSearchResults.size()) {

            return "Only " + lastSearchResults.size()
                    + " search results were saved. "
                    + "Please choose a valid result number.";
        }

        SearchResult selectedResult =
                lastSearchResults.get(resultNumber - 1);

        if (!ensureChromeRunning()) {
            return "ERROR: Could not connect to JARVIS Chrome.";
        }

        try (Playwright playwright = Playwright.create()) {

            Browser browser = playwright.chromium()
                    .connectOverCDP(CDP_URL);

            if (browser.contexts().isEmpty()) {
                return "ERROR: No Chrome browser context available.";
            }

            BrowserContext context = browser.contexts().get(0);
            Page page = context.newPage();

            page.navigate(
                    selectedResult.url(),
                    new Page.NavigateOptions()
                            .setWaitUntil(
                                    com.microsoft.playwright.options.WaitUntilState.DOMCONTENTLOADED
                            )
                            .setTimeout(30000)
            );

            return "Successfully opened search result "
                    + resultNumber
                    + ": " + selectedResult.title()
                    + "\nURL: " + page.url();

        } catch (Exception e) {
            e.printStackTrace();
            return "ERROR while opening Google result: " + e.getMessage();
        }
    }


    // --------------------------------------------------
    // CHROME TAB AND NAVIGATION CONTROLS
    // --------------------------------------------------

    private Page getLatestPage(BrowserContext context) {
        List<Page> pages = context.pages();

        if (pages.isEmpty()) {
            return null;
        }

        // Playwright does not expose Chrome's focused tab directly.
        // The latest page is used as the current-page approximation.
        return pages.get(pages.size() - 1);
    }

    public synchronized String switchTab(int tabNumber) {

        if (tabNumber < 1) {
            return "ERROR: Tab number must be at least 1.";
        }

        if (!ensureChromeRunning()) {
            return "ERROR: Could not connect to JARVIS Chrome.";
        }

        try (Playwright playwright = Playwright.create()) {

            Browser browser = playwright.chromium()
                    .connectOverCDP(CDP_URL);

            int currentNumber = 1;

            for (BrowserContext context : browser.contexts()) {
                for (Page page : context.pages()) {

                    if (currentNumber == tabNumber) {
                        page.bringToFront();

                        return "Switched to tab " + tabNumber
                                + ": " + page.title()
                                + "\nURL: " + page.url();
                    }

                    currentNumber++;
                }
            }

            return "ERROR: Tab " + tabNumber + " does not exist.";

        } catch (Exception e) {
            e.printStackTrace();
            return "ERROR switching tab: " + e.getMessage();
        }
    }

    public synchronized String closeTab(int tabNumber) {

        if (tabNumber < 1) {
            return "ERROR: Tab number must be at least 1.";
        }

        if (!ensureChromeRunning()) {
            return "ERROR: Could not connect to JARVIS Chrome.";
        }

        try (Playwright playwright = Playwright.create()) {

            Browser browser = playwright.chromium()
                    .connectOverCDP(CDP_URL);

            int currentNumber = 1;

            for (BrowserContext context : browser.contexts()) {
                for (Page page : context.pages()) {

                    if (currentNumber == tabNumber) {

                        String title = page.title();
                        page.close();

                        return "Closed tab " + tabNumber
                                + ": " + title;
                    }

                    currentNumber++;
                }
            }

            return "ERROR: Tab " + tabNumber + " does not exist.";

        } catch (Exception e) {
            e.printStackTrace();
            return "ERROR closing tab: " + e.getMessage();
        }
    }

    public synchronized String goBack() {
        return navigateCurrentPage("back");
    }

    public synchronized String goForward() {
        return navigateCurrentPage("forward");
    }

    public synchronized String refreshPage() {
        return navigateCurrentPage("refresh");
    }

    private String navigateCurrentPage(String operation) {

        if (!ensureChromeRunning()) {
            return "ERROR: Could not connect to JARVIS Chrome.";
        }

        try (Playwright playwright = Playwright.create()) {

            Browser browser = playwright.chromium()
                    .connectOverCDP(CDP_URL);

            if (browser.contexts().isEmpty()) {
                return "ERROR: No Chrome browser context available.";
            }

            BrowserContext context = browser.contexts().get(0);
            Page page = getLatestPage(context);

            if (page == null) {
                return "ERROR: No open Chrome tabs found.";
            }

            switch (operation) {
                case "back" -> page.goBack(
                        new Page.GoBackOptions().setTimeout(15000)
                );

                case "forward" -> page.goForward(
                        new Page.GoForwardOptions().setTimeout(15000)
                );

                case "refresh" -> page.reload(
                        new Page.ReloadOptions().setTimeout(30000)
                );

                default -> {
                    return "ERROR: Unsupported navigation operation.";
                }
            }

            return "Successfully performed " + operation
                    + ".\nCurrent page: " + page.title()
                    + "\nURL: " + page.url();

        } catch (Exception e) {
            e.printStackTrace();
            return "ERROR during " + operation + ": " + e.getMessage();
        }
    }

    public synchronized String scrollPage(int amount) {

        if (amount == 0) {
            return "ERROR: Scroll amount cannot be zero.";
        }

        if (amount < -20 || amount > 20) {
            return "ERROR: Scroll amount must be between -20 and 20.";
        }

        if (!ensureChromeRunning()) {
            return "ERROR: Could not connect to JARVIS Chrome.";
        }

        try (Playwright playwright = Playwright.create()) {

            Browser browser = playwright.chromium()
                    .connectOverCDP(CDP_URL);

            if (browser.contexts().isEmpty()) {
                return "ERROR: No Chrome browser context available.";
            }

            Page page = getLatestPage(browser.contexts().get(0));

            if (page == null) {
                return "ERROR: No open Chrome tabs found.";
            }

            page.evaluate(
                    "(amount) => window.scrollBy(0, amount * 300)",
                    amount
            );

            return "Successfully scrolled the webpage.";

        } catch (Exception e) {
            e.printStackTrace();
            return "ERROR scrolling webpage: " + e.getMessage();
        }
    }


    // --------------------------------------------------
    // WEBPAGE INTERACTION
    // --------------------------------------------------

    /*
     * Returns the currently active JARVIS Chrome page.
     */
    private Page getCurrentBrowserPage(Browser browser) {

        if (browser.contexts().isEmpty()) {
            return null;
        }

        BrowserContext context = browser.contexts().get(0);
        List<Page> pages = context.pages();

        if (pages.isEmpty()) {
            return null;
        }

        return getLatestPage(context);
    }

    /*
     * Clicks an element using its visible text.
     * Example: clickElement("Sign in")
     */
    public synchronized String clickElement(String text) {

        if (text == null || text.isBlank()) {
            return "ERROR: Element text cannot be empty.";
        }

        return performBrowserAction((page) -> {

            Locator element = page.getByText(
                    text.trim(),
                    new Page.GetByTextOptions().setExact(true)
            ).first();

            if (element.count() == 0) {
                return "ERROR: Could not find element: " + text;
            }

            element.click(
                    new Locator.ClickOptions().setTimeout(10000)
            );

            return "Successfully clicked: " + text;
        });
    }

    /*
     * Fills an input field using a CSS selector.
     * Example: fillInput("#email", "abc@gmail.com")
     */
    public synchronized String fillInput(
            String selector,
            String value
    ) {

        if (selector == null || selector.isBlank()
                || value == null) {
            return "ERROR: Selector and value are required.";
        }

        return performBrowserAction((page) -> {

            Locator element = page.locator(selector).first();

            if (element.count() == 0) {
                return "ERROR: Input element not found: " + selector;
            }

            element.fill(
                    value,
                    new Locator.FillOptions().setTimeout(10000)
            );

            return "Successfully filled input field.";
        });
    }

    /*
     * Types text into an input field without clearing existing text.
     */
    public synchronized String typeInto(
            String selector,
            String text
    ) {

        if (selector == null || selector.isBlank()
                || text == null) {
            return "ERROR: Selector and text are required.";
        }

        return performBrowserAction((page) -> {

            Locator element = page.locator(selector).first();

            if (element.count() == 0) {
                return "ERROR: Element not found: " + selector;
            }

            element.pressSequentially(
                    text,
                    new Locator.PressSequentiallyOptions()
                            .setTimeout(10000)
            );

            return "Successfully typed text.";
        });
    }

    /*
     * Selects an option from a dropdown using its visible label.
     */
    public synchronized String selectDropdownOption(
            String selector,
            String option
    ) {

        if (selector == null || selector.isBlank()
                || option == null || option.isBlank()) {
            return "ERROR: Selector and option are required.";
        }

        return performBrowserAction((page) -> {

            Locator element = page.locator(selector).first();

            if (element.count() == 0) {
                return "ERROR: Dropdown not found: " + selector;
            }

            element.selectOption(
                    new com.microsoft.playwright.options.SelectOption()
                            .setLabel(option),
                    new Locator.SelectOptionOptions()
                            .setTimeout(10000)
            );

            return "Successfully selected: " + option;
        });
    }

    /*
     * Reads visible text from the current webpage.
     */
    public synchronized String readPageText() {

        return performBrowserAction((page) -> {

            String content = page.locator("body").innerText();

            if (content == null || content.isBlank()) {
                return "The current webpage contains no readable text.";
            }

            int maxLength = 12000;

            if (content.length() > maxLength) {
                content = content.substring(0, maxLength)
                        + "\n\n[Content truncated]";
            }

            return "Webpage content:\n\n" + content;
        });
    }

    /*
     * Inspects interactive elements on the current webpage.
     */
    public synchronized String inspectPageElements() {

        return performBrowserAction((page) -> {

            Object elements = page.locator(
                    "button, a, input, textarea, select, [role='button']"
            ).evaluateAll(
                    """
                    elements => elements.slice(0, 100).map(el => ({
                        tag: el.tagName,
                        text: (el.innerText || el.getAttribute('aria-label')
                            || el.getAttribute('placeholder') || '').trim(),
                        type: el.getAttribute('type'),
                        placeholder: el.getAttribute('placeholder'),
                        name: el.getAttribute('name'),
                        id: el.id,
                        disabled: !!el.disabled
                    }))
                    """
            );

            return new com.fasterxml.jackson.databind.ObjectMapper()
                    .valueToTree(elements)
                    .toPrettyString();
        });
    }

    /*
     * Shared execution method for browser interactions.
     */
    private String performBrowserAction(
            BrowserPageAction action
    ) {

        if (!ensureChromeRunning()) {
            return "ERROR: Could not connect to JARVIS Chrome.";
        }

        try (Playwright playwright = Playwright.create()) {

            Browser browser = playwright.chromium()
                    .connectOverCDP(CDP_URL);

            Page page = getCurrentBrowserPage(browser);

            if (page == null) {
                return "ERROR: No open Chrome tabs found.";
            }

            return action.execute(page);

        } catch (Exception e) {

            e.printStackTrace();

            return "ERROR: " + e.getMessage();
        }
    }

    @FunctionalInterface
    private interface BrowserPageAction {
        String execute(Page page);
    }


}
