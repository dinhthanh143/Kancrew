package com.kancrew.project;

import com.kancrew.common.exception.ConflictException;
import com.kancrew.common.exception.ResourceNotFoundException;
import jakarta.persistence.LockModeType;
import org.junit.jupiter.api.Test;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.http.HttpStatus;
import org.springframework.transaction.annotation.Transactional;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.locks.ReentrantLock;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class LastOwnerGuardTest {

    @Test
    void blocksDemotingSoleOwnerWith409Conflict() {
        UUID projectId = UUID.randomUUID();
        UUID ownerId = UUID.randomUUID();
        UUID memberId = UUID.randomUUID();

        ProjectMemberRepository repo = mock(ProjectMemberRepository.class);
        when(repo.findAllByProjectIdForUpdate(projectId)).thenReturn(List.of(
                member(projectId, ownerId, ProjectRole.OWNER),
                member(projectId, memberId, ProjectRole.MEMBER)
        ));

        LastOwnerGuard guard = new LastOwnerGuard(repo);

        assertThatThrownBy(() -> guard.assertCanChangeRole(projectId, ownerId, ProjectRole.MEMBER))
                .isInstanceOf(ConflictException.class)
                .satisfies(ex -> {
                    ConflictException ce = (ConflictException) ex;
                    assertThat(ce.getStatus()).isEqualTo(HttpStatus.CONFLICT);
                    assertThat(ce.getCode()).isEqualTo("LAST_OWNER_CANNOT_BE_DEMOTED");
                });

        verify(repo).findAllByProjectIdForUpdate(projectId);
    }

    @Test
    void allowsDemotingOwnerWhenSecondOwnerExistsAndAllowsChangingNonOwnerRoles() {
        UUID projectId = UUID.randomUUID();
        UUID owner1 = UUID.randomUUID();
        UUID owner2 = UUID.randomUUID();
        UUID memberId = UUID.randomUUID();

        ProjectMemberRepository repo = mock(ProjectMemberRepository.class);
        when(repo.findAllByProjectIdForUpdate(projectId)).thenReturn(List.of(
                member(projectId, owner1, ProjectRole.OWNER),
                member(projectId, owner2, ProjectRole.OWNER),
                member(projectId, memberId, ProjectRole.MEMBER)
        ));

        LastOwnerGuard guard = new LastOwnerGuard(repo);

        ProjectMember demoted = guard.assertCanChangeRole(projectId, owner1, ProjectRole.MEMBER);
        assertThat(demoted.getUserId()).isEqualTo(owner1);

        ProjectMember viewerPromo = guard.assertCanChangeRole(projectId, memberId, ProjectRole.VIEWER);
        assertThat(viewerPromo.getUserId()).isEqualTo(memberId);
    }

    @Test
    void blocksRemovingOrSelfLeavingSoleOwnerWith409Conflict() {
        UUID projectId = UUID.randomUUID();
        UUID ownerId = UUID.randomUUID();

        ProjectMemberRepository repo = mock(ProjectMemberRepository.class);
        when(repo.findAllByProjectIdForUpdate(projectId)).thenReturn(List.of(
                member(projectId, ownerId, ProjectRole.OWNER)
        ));

        LastOwnerGuard guard = new LastOwnerGuard(repo);

        assertThatThrownBy(() -> guard.assertCanRemoveMember(projectId, ownerId, false))
                .isInstanceOf(ConflictException.class)
                .satisfies(ex -> assertThat(((ConflictException) ex).getCode()).isEqualTo("LAST_OWNER_CANNOT_BE_REMOVED"));

        assertThatThrownBy(() -> guard.assertCanRemoveMember(projectId, ownerId, true))
                .isInstanceOf(ConflictException.class)
                .satisfies(ex -> {
                    ConflictException ce = (ConflictException) ex;
                    assertThat(ce.getCode()).isEqualTo("LAST_OWNER_CANNOT_BE_REMOVED");
                    assertThat(ce.getMessage()).contains("leave");
                });
    }

    @Test
    void throwsResourceNotFoundWhenTargetUserIsNotMember() {
        UUID projectId = UUID.randomUUID();
        UUID strangerId = UUID.randomUUID();

        ProjectMemberRepository repo = mock(ProjectMemberRepository.class);
        when(repo.findAllByProjectIdForUpdate(projectId)).thenReturn(List.of(
                member(projectId, UUID.randomUUID(), ProjectRole.OWNER)
        ));

        LastOwnerGuard guard = new LastOwnerGuard(repo);

        assertThatThrownBy(() -> guard.assertCanChangeRole(projectId, strangerId, ProjectRole.VIEWER))
                .isInstanceOf(ResourceNotFoundException.class);
        assertThatThrownBy(() -> guard.assertCanRemoveMember(projectId, strangerId))
                .isInstanceOf(ResourceNotFoundException.class);
    }

    @Test
    void repositoryMethodUsesPessimisticWriteLockAndGuardIsTransactional() throws NoSuchMethodException {
        Method lockQuery = ProjectMemberRepository.class.getMethod("findAllByProjectIdForUpdate", UUID.class);
        Lock lockAnnotation = lockQuery.getAnnotation(Lock.class);
        assertThat(lockAnnotation).isNotNull();
        assertThat(lockAnnotation.value()).isEqualTo(LockModeType.PESSIMISTIC_WRITE);

        Method roleGuard = LastOwnerGuard.class.getMethod("assertCanChangeRole", UUID.class, UUID.class, ProjectRole.class);
        assertThat(roleGuard.getAnnotation(Transactional.class)).isNotNull();

        Method removeGuard = LastOwnerGuard.class.getMethod("assertCanRemoveMember", UUID.class, UUID.class, boolean.class);
        assertThat(removeGuard.getAnnotation(Transactional.class)).isNotNull();
    }

    @Test
    void concurrentDemotionOfTwoLastOwnersAllowsOnlyOneAndRejectsSecondWith409() throws Exception {
        UUID projectId = UUID.randomUUID();
        UUID ownerA = UUID.randomUUID();
        UUID ownerB = UUID.randomUUID();

        List<ProjectMember> tableState = new ArrayList<>(List.of(
                member(projectId, ownerA, ProjectRole.OWNER),
                member(projectId, ownerB, ProjectRole.OWNER)
        ));
        ReentrantLock rowLock = new ReentrantLock(true);

        ProjectMemberRepository lockingRepo = mock(ProjectMemberRepository.class);
        when(lockingRepo.findAllByProjectIdForUpdate(projectId)).thenAnswer(inv -> {
            rowLock.lock();
            return tableState.stream()
                    .map(pm -> member(pm.getProjectId(), pm.getUserId(), pm.getRole()))
                    .toList();
        });

        LastOwnerGuard guard = new LastOwnerGuard(lockingRepo);

        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch go = new CountDownLatch(1);
        AtomicInteger successes = new AtomicInteger();
        AtomicInteger conflicts = new AtomicInteger();

        Callable<Void> demoteA = () -> runSimulatedTx(ready, go, rowLock, () -> {
            ProjectMember target = guard.assertCanChangeRole(projectId, ownerA, ProjectRole.MEMBER);
            updateRoleInState(tableState, target.getUserId(), ProjectRole.MEMBER);
        }, successes, conflicts);

        Callable<Void> demoteB = () -> runSimulatedTx(ready, go, rowLock, () -> {
            ProjectMember target = guard.assertCanChangeRole(projectId, ownerB, ProjectRole.MEMBER);
            updateRoleInState(tableState, target.getUserId(), ProjectRole.MEMBER);
        }, successes, conflicts);

        ExecutorService pool = Executors.newFixedThreadPool(2);
        try {
            Future<Void> f1 = pool.submit(demoteA);
            Future<Void> f2 = pool.submit(demoteB);
            assertThat(ready.await(5, TimeUnit.SECONDS)).isTrue();
            go.countDown();
            f1.get(5, TimeUnit.SECONDS);
            f2.get(5, TimeUnit.SECONDS);
        } finally {
            pool.shutdownNow();
        }

        assertThat(successes.get()).isEqualTo(1);
        assertThat(conflicts.get()).isEqualTo(1);
        long remainingOwners = tableState.stream().filter(m -> m.getRole() == ProjectRole.OWNER).count();
        assertThat(remainingOwners).isEqualTo(1);
    }

    private Void runSimulatedTx(
            CountDownLatch ready,
            CountDownLatch go,
            ReentrantLock rowLock,
            Runnable action,
            AtomicInteger successes,
            AtomicInteger conflicts
    ) throws Exception {
        ready.countDown();
        go.await(5, TimeUnit.SECONDS);
        try {
            action.run();
            successes.incrementAndGet();
        } catch (ConflictException ex) {
            conflicts.incrementAndGet();
        } finally {
            if (rowLock.isHeldByCurrentThread()) {
                rowLock.unlock();
            }
        }
        return null;
    }

    private void updateRoleInState(List<ProjectMember> state, UUID userId, ProjectRole newRole) {
        Optional<ProjectMember> found = state.stream().filter(m -> m.getUserId().equals(userId)).findFirst();
        found.ifPresent(pm -> pm.setRole(newRole));
    }

    private ProjectMember member(UUID projectId, UUID userId, ProjectRole role) {
        ProjectMember pm = new ProjectMember();
        pm.setId(UUID.randomUUID());
        pm.setProjectId(projectId);
        pm.setUserId(userId);
        pm.setRole(role);
        return pm;
    }
}
