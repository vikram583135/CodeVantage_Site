package com.codewintage.backend.project;

public enum MilestoneStatus {
    TODO, IN_PROGRESS, COMPLETED;

    public boolean permits(MilestoneStatus next) {
        return switch (this) {
            case TODO -> next == IN_PROGRESS;
            case IN_PROGRESS -> next == COMPLETED;
            case COMPLETED -> false;
        };
    }
}
