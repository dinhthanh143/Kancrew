package com.kancrew.project;

import com.kancrew.admin.SecurityAuditService;
import com.kancrew.auth.User;
import com.kancrew.auth.UserRepository;
import com.kancrew.common.exception.ConflictException;
import com.kancrew.project.dto.UpdateMemberRoleRequest;
import com.kancrew.security.ProjectAccessGuard;
import org.junit.jupiter.api.Test;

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
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class ProjectMemberConcurrencyIntegrationTest {

    @Test
    void concurrentDemoteAndConcurrentRemoveThroughProjectMemberServiceNeverLeaveZeroOwners() throws Exception {
        UUID projectId = UUID.randomUUID();
        UUID ownerA = UUID.randomUUID();
        UUID ownerB = UUID.randomUUID();

        List<ProjectMember> state = new ArrayList<>(List.of(
                member(projectId, ownerA, ProjectRole.OWNER),
                member(projectId, ownerB, ProjectRole.OWNER)
        ));
        ReentrantLock rowLock = new ReentrantLock(true);

        ProjectMemberRepository repo = mock(ProjectMemberRepository.class);
        when(repo.findAllByProjectIdForUpdate(projectId)).thenAnswer(inv -> {
            rowLock.lock();
            return state.stream().map(pm -> member(pm.getProjectId(), pm.getUserId(), pm.getRole())).toList();
        });
        when(repo.save(any(ProjectMember.class))).thenAnswer(inv -> {
            ProjectMember updated = inv.getArgument(0);
            state.stream().filter(m -> m.getUserId().equals(updated.getUserId()))
                    .findFirst()
                    .ifPresent(m -> m.setRole(updated.getRole()));
            return updated;
        });
        doAnswer(inv -> {
            ProjectMember deleted = inv.getArgument(0);
            state.removeIf(m -> m.getUserId().equals(deleted.getUserId()));
            return null;
        }).when(repo).delete(any(ProjectMember.class));

        UserRepository userRepo = mock(UserRepository.class);
        when(userRepo.findById(any(UUID.class))).thenAnswer(inv -> {
            User u = new User();
            u.setId(inv.getArgument(0));
            u.setUsername("owner");
            return Optional.of(u);
        });

        ProjectAccessGuard accessGuard = mock(ProjectAccessGuard.class);
        SecurityAuditService auditService = mock(SecurityAuditService.class);
        LastOwnerGuard lastOwnerGuard = new LastOwnerGuard(repo);
        ProjectMemberService service = new ProjectMemberService(repo, userRepo, accessGuard, lastOwnerGuard, auditService);

        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch go = new CountDownLatch(1);
        AtomicInteger successes = new AtomicInteger();
        AtomicInteger conflicts = new AtomicInteger();

        Callable<Void> taskA = () -> runRace(ready, go, rowLock, () ->
                service.updateMemberRole(projectId, ownerB, ownerA, new UpdateMemberRoleRequest(ProjectRole.MEMBER)),
                successes, conflicts);
        Callable<Void> taskB = () -> runRace(ready, go, rowLock, () ->
                service.removeMember(projectId, ownerA, ownerB),
                successes, conflicts);

        ExecutorService pool = Executors.newFixedThreadPool(2);
        try {
            Future<Void> f1 = pool.submit(taskA);
            Future<Void> f2 = pool.submit(taskB);
            assertThat(ready.await(5, TimeUnit.SECONDS)).isTrue();
            go.countDown();
            f1.get(5, TimeUnit.SECONDS);
            f2.get(5, TimeUnit.SECONDS);
        } finally {
            pool.shutdownNow();
        }

        // Exactly 1 succeeded; 1 rejected 409 Conflict; at least 1 OWNER remains in project
        assertThat(successes.get()).isEqualTo(1);
        assertThat(conflicts.get()).isEqualTo(1);
        long ownersLeft = state.stream().filter(m -> m.getRole() == ProjectRole.OWNER).count();
        assertThat(ownersLeft).isEqualTo(1L);
    }

    private static Void runRace(
            CountDownLatch ready,
            CountDownLatch go,
            ReentrantLock lock,
            Runnable op,
            AtomicInteger successes,
            AtomicInteger conflicts
    ) throws Exception {
        ready.countDown();
        go.await(5, TimeUnit.SECONDS);
        try {
            op.run();
            successes.incrementAndGet();
        } catch (ConflictException ex) {
            conflicts.incrementAndGet();
        } finally {
            if (lock.isHeldByCurrentThread()) {
                lock.unlock();
            }
        }
        return null;
    }

    private static ProjectMember member(UUID projectId, UUID userId, ProjectRole role) {
        ProjectMember pm = new ProjectMember();
        pm.setId(UUID.randomUUID());
        pm.setProjectId(projectId);
        pm.setUserId(userId);
        pm.setRole(role);
        return pm;
    }
}
