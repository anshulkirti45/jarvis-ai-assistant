package com.anshul.jarvis.dto;

import java.util.List;

public class DesktopPlan {

    List<DesktopAction> actions;

    public void setActions(List<DesktopAction> actions){
        this.actions = actions;
    }

    public List<DesktopAction> getActions(){
        return actions;
    }
}
