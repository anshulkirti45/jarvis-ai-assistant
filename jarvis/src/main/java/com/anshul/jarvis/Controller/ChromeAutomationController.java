
package com.anshul.jarvis.Controller;

import com.anshul.jarvis.tools.ChromeAutomationService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/jarvis/chrome")
public class ChromeAutomationController {

    private final ChromeAutomationService chromeAutomationService;

    public ChromeAutomationController(
            ChromeAutomationService chromeAutomationService) {
        this.chromeAutomationService = chromeAutomationService;
    }

    @GetMapping("/tabs")
    public String inspectTabs() {
        return chromeAutomationService.inspectTabs();
    }

    @GetMapping("/open")
    public String openUrl(@RequestParam String url) {
        return chromeAutomationService.openUrl(url);
    }
}
