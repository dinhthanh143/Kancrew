package com.kancrew.project;

public enum ProjectRole {
    OWNER(3),
    MEMBER(2),
    VIEWER(1);

    private final int rank;

    ProjectRole(int rank) {
        this.rank = rank;
    }

    public boolean isAtLeast(ProjectRole required) {
        if (required == null) {
            return false;
        }
        return this.rank >= required.rank;
    }

    public boolean canEditBoard() {
        return isAtLeast(MEMBER);
    }

    public boolean isOwner() {
        return this == OWNER;
    }
}
