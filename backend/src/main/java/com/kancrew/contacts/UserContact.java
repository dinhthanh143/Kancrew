package com.kancrew.contacts;

import com.kancrew.common.BaseCreatedEntity;
import com.kancrew.project.ProjectRole;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.util.UUID;

@Getter
@Setter
@NoArgsConstructor
@Entity
@Table(name = "user_contacts")
public class UserContact extends BaseCreatedEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "owner_user_id", nullable = false)
    private UUID ownerUserId;

    @Column(name = "contact_user_id")
    private UUID contactUserId;

    @Column(name = "alias_name", nullable = false, length = 120)
    private String aliasName;

    @Column(name = "email", nullable = false, length = 255)
    private String email;

    @Column(name = "username", length = 30)
    private String username;

    @Enumerated(EnumType.STRING)
    @Column(name = "default_role", nullable = false, length = 20)
    private ProjectRole defaultRole = ProjectRole.MEMBER;

    @Column(name = "group_name", length = 80)
    private String groupName;
}
