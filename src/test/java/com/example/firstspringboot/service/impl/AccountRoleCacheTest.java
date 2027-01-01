package com.example.firstspringboot.service.impl;

import com.example.firstspringboot.service.AccountRoleCache;
import com.example.firstspringboot.enums.UserRole;
import com.example.firstspringboot.exception.BusinessException;
import com.example.firstspringboot.mapper.UserMapper;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.data.redis.RedisConnectionFailureException;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.data.redis.core.ValueOperations;
import org.springframework.data.redis.core.script.RedisScript;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.time.Duration;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@SuppressWarnings({"unchecked", "rawtypes"})
class AccountRoleCacheTest {
    private static final long USER_ID = 42L;
    private static final String KEY = "auth:role:" + USER_ID;
    private final UserMapper users = mock(UserMapper.class);
    private final ValueOperations<String, String> values = mock(ValueOperations.class);
    private final RedisTemplate<String, String> redis = mock(RedisTemplate.class);
    private final AccountRoleCache cache = new AccountRoleCacheImpl(users, redis, true, 23);

    @Test
    void cacheHitAvoidsDatabaseAndAnExpiredEntryReadsTheCurrentRole() {
        simulateRedis("USER");
        when(users.selectActiveRole(USER_ID)).thenReturn(UserRole.CREATOR);
        assertThat(cache.resolve(USER_ID, false)).isEqualTo(UserRole.USER);
        verifyNoInteractions(users);

        when(values.get(KEY)).thenReturn(null);
        when(values.setIfAbsent(eq(KEY), anyString(), eq(Duration.ofSeconds(5)))).thenReturn(true);
        assertThat(cache.resolve(USER_ID, false)).isEqualTo(UserRole.CREATOR);
        verify(redis).execute(any(RedisScript.class), eq(List.of(KEY)),
                anyString(), eq("CREATOR"), eq("23"));
    }

    @Test
    void disabledCacheAndFreshPermissionChecksAlwaysReadFromDatabase() {
        when(users.selectActiveRole(USER_ID)).thenReturn(UserRole.USER, UserRole.CREATOR, null);
        var baseline = new AccountRoleCacheImpl(users, redis, false, 23);
        assertThat(baseline.resolve(USER_ID, false)).isEqualTo(UserRole.USER);
        assertThat(cache.resolve(USER_ID, true)).isEqualTo(UserRole.CREATOR);
        assertThat(cache.resolve(USER_ID, true)).isNull();
        verifyNoInteractions(redis, values);
    }

    @Test
    void redisOutageUsesCurrentDatabaseStateForEveryRead() {
        when(redis.opsForValue()).thenReturn(values);
        when(values.get(KEY)).thenThrow(new RedisConnectionFailureException("offline"));
        when(users.selectActiveRole(USER_ID)).thenReturn(UserRole.CREATOR, UserRole.USER, null);
        assertThat(cache.resolve(USER_ID, false)).isEqualTo(UserRole.CREATOR);
        assertThat(cache.resolve(USER_ID, false)).isEqualTo(UserRole.USER);
        assertThat(cache.resolve(USER_ID, false)).isNull();
        verify(users, times(3)).selectActiveRole(USER_ID);
    }

    @ParameterizedTest
    @ValueSource(ints = {TransactionSynchronization.STATUS_COMMITTED, TransactionSynchronization.STATUS_ROLLED_BACK})
    void transactionCompletionReleasesOnlyItsOwnMarker(int status) {
        var entry = simulateRedis("CREATOR");
        beginTransaction();
        try {
            cache.fenceUntilTransactionEnds(USER_ID);
            assertThat(entry.get()).startsWith("w:");
            completeTransaction(status);
            assertThat(entry.get()).isNull();
        } finally {
            clearTransaction();
        }

        beginTransaction();
        try {
            cache.fenceUntilTransactionEnds(USER_ID);
            entry.set("w:newer-operation");
            completeTransaction(status);
            assertThat(entry.get()).isEqualTo("w:newer-operation");
        } finally {
            clearTransaction();
        }
    }

    @Test
    void delayedDatabaseSnapshotCannotRefillAfterRoleChangeAndCommit() throws Exception {
        var entry = simulateRedis(null);
        var databaseRole = new AtomicReference<>(UserRole.CREATOR);
        var snapshotRead = new CountDownLatch(1);
        var resumeLoad = new CountDownLatch(1);
        when(users.selectActiveRole(USER_ID)).thenAnswer(invocation -> {
            UserRole snapshot = databaseRole.get();
            if (snapshot == UserRole.CREATOR) {
                snapshotRead.countDown();
                assertThat(resumeLoad.await(5, TimeUnit.SECONDS)).isTrue();
            }
            return snapshot;
        });

        var pool = Executors.newSingleThreadExecutor();
        try {
            var pendingLoad = pool.submit(() -> cache.resolve(USER_ID, false));
            assertThat(snapshotRead.await(5, TimeUnit.SECONDS)).isTrue();
            assertThat(entry.get()).startsWith("l:");
            beginTransaction();
            try {
                cache.fenceUntilTransactionEnds(USER_ID);
                databaseRole.set(UserRole.USER);
                assertThat(cache.resolve(USER_ID, false)).isEqualTo(UserRole.USER);
                assertThat(entry.get()).startsWith("w:");
                completeTransaction(TransactionSynchronization.STATUS_COMMITTED);
            } finally {
                clearTransaction();
            }
            resumeLoad.countDown();
            assertThat(pendingLoad.get(5, TimeUnit.SECONDS)).isEqualTo(UserRole.CREATOR);
            assertThat(entry.get()).isNull();
            assertThat(cache.resolve(USER_ID, false)).isEqualTo(UserRole.USER);
            assertThat(entry.get()).isEqualTo("USER");
        } finally {
            resumeLoad.countDown();
            pool.shutdownNow();
        }
    }

    @Test
    void writeFenceFailureAbortsRoleMutation() {
        var entry = simulateRedis("CREATOR");
        doThrow(new RedisConnectionFailureException("offline")).when(values).set(eq(KEY), anyString());
        beginTransaction();
        try {
            assertThatThrownBy(() -> cache.fenceUntilTransactionEnds(USER_ID)).isInstanceOf(BusinessException.class);
            completeTransaction(TransactionSynchronization.STATUS_ROLLED_BACK);
            assertThat(entry.get()).isEqualTo("CREATOR");
        } finally {
            clearTransaction();
        }
    }

    @Test
    void commitInvalidatesRoleRefilledIfTheWriteMarkerWasLost() {
        var entry = simulateRedis("CREATOR");
        beginTransaction();
        try {
            cache.fenceUntilTransactionEnds(USER_ID);
            entry.set("CREATOR");
            completeTransaction(TransactionSynchronization.STATUS_COMMITTED);
            assertThat(entry.get()).isNull();
        } finally {
            clearTransaction();
        }
    }

    @Test
    void failedPostCommitCleanupLeavesAWriteMarkerThatForcesDatabaseReads() {
        var entry = simulateRedis("CREATOR");
        doThrow(new RedisConnectionFailureException("offline"))
                .when(redis).execute(any(RedisScript.class), eq(List.of(KEY)), anyString());
        beginTransaction();
        try {
            cache.fenceUntilTransactionEnds(USER_ID);
            assertThat(entry.get()).startsWith("w:");
            completeTransaction(TransactionSynchronization.STATUS_COMMITTED);
        } finally {
            clearTransaction();
        }
        when(users.selectActiveRole(USER_ID)).thenReturn(null);
        assertThat(cache.resolve(USER_ID, false)).isNull();
        assertThat(entry.get()).startsWith("w:");
    }

    private AtomicReference<String> simulateRedis(String initial) {
        var entry = new AtomicReference<>(initial);
        when(redis.opsForValue()).thenReturn(values);
        when(values.get(KEY)).thenAnswer(invocation -> entry.get());
        when(values.setIfAbsent(eq(KEY), anyString(), eq(Duration.ofSeconds(5))))
                .thenAnswer(invocation -> entry.compareAndSet(null, invocation.getArgument(1)));
        doAnswer(invocation -> {
            entry.set(invocation.getArgument(1));
            return null;
        }).when(values).set(eq(KEY), anyString());
        when(redis.execute(any(RedisScript.class), eq(List.of(KEY)), any(Object[].class)))
                .thenAnswer(invocation -> {
                    Object[] args = (Object[]) invocation.getRawArguments()[2];
                    String before = entry.get();
                    RedisScript<?> script = invocation.getArgument(0);
                    boolean staleRefill = script.getScriptAsString().contains("string.sub(current")
                            && before != null && !before.startsWith("w:");
                    if (!args[0].equals(before) && !staleRefill) {
                        return 0L;
                    }
                    String replacement = args.length == 1 ? null : (String) args[1];
                    return entry.compareAndSet(before, replacement) ? 1L : 0L;
                });
        return entry;
    }

    private static void beginTransaction() {
        TransactionSynchronizationManager.setActualTransactionActive(true);
        TransactionSynchronizationManager.initSynchronization();
    }

    private static void completeTransaction(int status) {
        TransactionSynchronizationManager.getSynchronizations().forEach(sync -> sync.afterCompletion(status));
    }

    private static void clearTransaction() {
        TransactionSynchronizationManager.clear();
    }
}
