package com.anshul.jarvis.dto;

import java.util.Map;

public class DesktopAction {

    private String tool;
    private Map<String,String> arguments;

    public String getTool(){
        return tool;
    }

    public void setTool(String tool){
        this.tool = tool;
    }

    public Map<String,String> getArguments(){
        return arguments;
    }

    public void setArguments(Map<String,String> arguments){
        this.arguments= arguments;
    }
}
