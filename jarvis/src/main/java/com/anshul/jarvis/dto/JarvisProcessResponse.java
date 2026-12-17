
package com.anshul.jarvis.dto;

import java.util.List;

public class JarvisProcessResponse {

    private String type;
    private String response;
    private List<DesktopAction> actions;

    public String getType() {
        return type;
    }

    public void setType(String type) {
        this.type = type;
    }

    public String getResponse() {
        return response;
    }

    public void setResponse(String response) {
        this.response = response;
    }

    public List<DesktopAction> getActions() {
        return actions;
    }

    public void setActions(List<DesktopAction> actions) {
        this.actions = actions;
    }
}
