package com.kancrew.common;

import jakarta.persistence.Column;
import jakarta.persistence.MappedSuperclass;
import jakarta.persistence.PreUpdate;
import lombok.Getter;
import lombok.Setter;
import org.springframework.data.annotation.LastModifiedDate;

import java.time.Instant;

@Getter
@Setter
@MappedSuperclass
public abstract class BaseEntity extends BaseCreatedEntity {

    @LastModifiedDate
    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @Override
    protected void onPrePersist() {
        super.onPrePersist();
        ensureUpdatedAt();
    }

    protected void ensureUpdatedAt() {
        ensureCreatedAt();
        if (this.updatedAt == null) {
            this.updatedAt = getCreatedAt() != null ? getCreatedAt() : Instant.now();
        }
    }

    @PreUpdate
    protected void touchUpdatedAt() {
        this.updatedAt = Instant.now();
    }
}
