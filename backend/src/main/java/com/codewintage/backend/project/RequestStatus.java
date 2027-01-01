package com.codewintage.backend.project;

public enum RequestStatus {
    SUBMITTED, UNDER_REVIEW, ACCEPTED, DECLINED;

    public boolean permits(RequestStatus next) {
        return switch (this) {
            case SUBMITTED -> next == UNDER_REVIEW;
            case UNDER_REVIEW -> next == ACCEPTED || next == DECLINED;
            case ACCEPTED, DECLINED -> false;
        };
    }
}
