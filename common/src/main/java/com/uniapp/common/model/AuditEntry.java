package com.uniapp.common.model;

import java.io.Serializable;

// One line of the audit log, as the manager sees it.
public class AuditEntry implements Serializable {

    private static final long serialVersionUID = 1L;

    private final long time;
    private final String actor;
    private final String action;
    private final String target;
    private final String detail;

    public AuditEntry(long time, String actor, String action, String target, String detail) {
        this.time = time;
        this.actor = actor;
        this.action = action;
        this.target = target;
        this.detail = detail;
    }

    public long getTime() {return time;}

    public String getActor() {return actor;}

    public String getAction() {return action;}

    public String getTarget() {return target;}

    public String getDetail() {return detail;}
}