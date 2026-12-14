package com.kancrew.common;

import com.kancrew.config.JpaAuditingConfig;
import jakarta.persistence.Entity;
import jakarta.persistence.EntityListeners;
import jakarta.persistence.Id;
import jakarta.persistence.MappedSuperclass;
import org.junit.jupiter.api.Test;
import org.springframework.data.annotation.CreatedDate;
import org.springframework.data.annotation.LastModifiedDate;
import org.springframework.data.jpa.domain.support.AuditingEntityListener;
import org.springframework.data.jpa.repository.config.EnableJpaAuditing;

import java.lang.reflect.Field;
import java.time.Instant;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

class BaseEntityAuditingTest {

    @Entity
    static class SampleAuditedEntity extends BaseEntity {
        @Id
        private UUID id = UUID.randomUUID();
    }

    @Test
    void jpaAuditingConfigHasEnableJpaAuditing() {
        assertThat(JpaAuditingConfig.class.isAnnotationPresent(EnableJpaAuditing.class)).isTrue();
    }

    @Test
    void baseEntitiesDeclareMappedSuperclassAndAuditingAnnotations() throws NoSuchFieldException {
        assertThat(BaseCreatedEntity.class.isAnnotationPresent(MappedSuperclass.class)).isTrue();
        assertThat(BaseCreatedEntity.class.isAnnotationPresent(EntityListeners.class)).isTrue();
        EntityListeners listeners = BaseCreatedEntity.class.getAnnotation(EntityListeners.class);
        assertThat(listeners.value()).contains(AuditingEntityListener.class);

        assertThat(BaseEntity.class.isAnnotationPresent(MappedSuperclass.class)).isTrue();

        Field createdAt = BaseCreatedEntity.class.getDeclaredField("createdAt");
        assertThat(createdAt.isAnnotationPresent(CreatedDate.class)).isTrue();

        Field updatedAt = BaseEntity.class.getDeclaredField("updatedAt");
        assertThat(updatedAt.isAnnotationPresent(LastModifiedDate.class)).isTrue();
    }

    @Test
    void prePersistAndPreUpdateFallbackPopulateTimestampsWhenAuditorNotActive() throws InterruptedException {
        SampleAuditedEntity entity = new SampleAuditedEntity();
        entity.ensureCreatedAt();
        entity.ensureUpdatedAt();

        Instant initialCreated = entity.getCreatedAt();
        Instant initialUpdated = entity.getUpdatedAt();
        assertThat(initialCreated).isNotNull();
        assertThat(initialUpdated).isNotNull();

        Thread.sleep(5);
        entity.touchUpdatedAt();

        assertThat(entity.getCreatedAt()).isEqualTo(initialCreated);
        assertThat(entity.getUpdatedAt()).isAfterOrEqualTo(initialUpdated);
    }
}
