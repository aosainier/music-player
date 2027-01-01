package com.example.firstspringboot.service.impl;

import com.example.firstspringboot.vo.AccountAccessVO;
import com.example.firstspringboot.service.AccountRoleCache;
import com.example.firstspringboot.service.AccountAccessService;
import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import com.example.firstspringboot.entity.User;
import com.example.firstspringboot.enums.UserRole;
import com.example.firstspringboot.exception.BusinessException;
import com.example.firstspringboot.mapper.UserMapper;
import org.apache.ibatis.builder.MapperBuilderAssistant;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class AccountAccessServiceTest {
    private static final long USER_ID = 42L;
    private final UserMapper users = mock(UserMapper.class);
    private final AccountRoleCache cache = mock(AccountRoleCache.class);
    private final AccountAccessService service = new AccountAccessServiceImpl(users, cache);

    @BeforeAll
    static void initializeMapperMetadata() {
        var assistant = new MapperBuilderAssistant(new MybatisConfiguration(), "account-access-test");
        TableInfoHelper.initTableInfo(assistant, User.class);
    }

    @Test
    void locksAndFencesBeforeDowngradeAndDisable() {
        when(users.selectForSessionUpdate(USER_ID)).thenReturn(account(UserRole.CREATOR));
        when(users.update(isNull(), any())).thenReturn(1);

        assertThat(service.change(USER_ID, UserRole.USER, false))
                .isEqualTo(new AccountAccessVO(USER_ID, UserRole.USER, false));

        var ordered = inOrder(users, cache);
        ArgumentCaptor<LambdaUpdateWrapper<User>> update = ArgumentCaptor.captor();
        ordered.verify(users).selectForSessionUpdate(USER_ID);
        ordered.verify(cache).fenceUntilTransactionEnds(USER_ID);
        ordered.verify(users).update(isNull(), update.capture());
        assertThat(update.getValue().getSqlSet()).contains("role=", "status=");
        assertThat(update.getValue().getSqlSegment()).contains("id");
        assertThat(update.getValue().getParamNameValuePairs()).containsValue(UserRole.USER).containsValue(0);
    }

    @Test
    void keepsNoOpChangesAndAdministratorAccountsOutOfTheCacheMutationPath() {
        when(users.selectForSessionUpdate(USER_ID)).thenReturn(account(UserRole.USER), account(UserRole.ADMIN));

        assertThat(service.change(USER_ID, UserRole.USER, true))
                .isEqualTo(new AccountAccessVO(USER_ID, UserRole.USER, true));
        assertThatThrownBy(() -> service.change(USER_ID, null, false)).isInstanceOf(BusinessException.class);
        verifyNoInteractions(cache);
    }

    private static User account(UserRole role) {
        var user = new User();
        user.setId(USER_ID);
        user.setRole(role);
        user.setStatus(1);
        return user;
    }
}
