package com.example.firstspringboot.service.impl;

import com.example.firstspringboot.service.CreatorApplicationService;
import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import com.example.firstspringboot.dto.CreatorApplyDTO;
import com.example.firstspringboot.dto.CreatorReviewDTO;
import com.example.firstspringboot.entity.CreatorApplication;
import com.example.firstspringboot.entity.User;
import com.example.firstspringboot.enums.CreatorApplicationStatus;
import com.example.firstspringboot.enums.UserRole;
import com.example.firstspringboot.exception.BusinessException;
import com.example.firstspringboot.mapper.CreatorApplicationMapper;
import com.example.firstspringboot.mapper.UserMapper;
import org.apache.ibatis.builder.MapperBuilderAssistant;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.mockito.ArgumentCaptor;
import org.mockito.Captor;
import org.mockito.InOrder;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.EnableTransactionManagement;
import org.springframework.transaction.support.SimpleTransactionStatus;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class CreatorApplicationServiceTest {
    private static final long APPLICATION_ID = 9L;
    private static final long APPLICANT_ID = 42L;
    private static final long ADMIN_ID = 99L;

    @Mock
    private CreatorApplicationMapper applications;
    @Mock
    private UserMapper users;
    @Mock
    private PlatformTransactionManager transactions;
    @Captor
    private ArgumentCaptor<LambdaUpdateWrapper<CreatorApplication>> applicationUpdate;
    @Captor
    private ArgumentCaptor<LambdaUpdateWrapper<User>> userUpdate;
    @Captor
    private ArgumentCaptor<LambdaQueryWrapper<CreatorApplication>> statusQuery;

    private AnnotationConfigApplicationContext context;
    private CreatorApplicationService service;
    private final SimpleTransactionStatus transaction = new SimpleTransactionStatus();

    @BeforeAll
    static void configureMyBatisMetadata() {
        MapperBuilderAssistant builder = new MapperBuilderAssistant(new MybatisConfiguration(), "creator-test");
        TableInfoHelper.initTableInfo(builder, CreatorApplication.class);
        TableInfoHelper.initTableInfo(builder, User.class);
    }

    @BeforeEach
    void wireTransactionAdvice() {
        context = new AnnotationConfigApplicationContext();
        context.register(TransactionConfiguration.class);
        context.registerBean(PlatformTransactionManager.class, () -> transactions);
        context.registerBean(CreatorApplicationMapper.class, () -> applications);
        context.registerBean(UserMapper.class, () -> users);
        context.registerBean(CreatorApplicationServiceImpl.class);
        context.refresh();
        service = context.getBean(CreatorApplicationService.class);
    }

    @AfterEach
    void clearContext() {
        SecurityContextHolder.clearContext();
        context.close();
    }

    @Test
    void approvalUpdatesApplicationAndPromotesUserBeforeCommit() {
        beginReview();
        when(applications.update(isNull(), any())).thenReturn(1);
        when(users.update(isNull(), any())).thenReturn(1);

        service.review(new CreatorReviewDTO(APPLICATION_ID, CreatorApplicationStatus.APPROVED, null));

        InOrder order = inOrder(transactions, applications, users);
        order.verify(transactions).getTransaction(any());
        order.verify(applications).selectById(APPLICATION_ID);
        order.verify(users).selectForSessionUpdate(APPLICANT_ID);
        order.verify(applications).update(isNull(), applicationUpdate.capture());
        order.verify(users).update(isNull(), userUpdate.capture());
        order.verify(transactions).commit(transaction);
        verify(transactions, never()).rollback(any());

        assertThat(applicationUpdate.getValue().getSqlSegment()).contains("id", "status");
        assertThat(applicationUpdate.getValue().getSqlSet()).contains("status", "reviewer_id", "review_remark");
        assertThat(applicationUpdate.getValue().getParamNameValuePairs().values())
                .contains(APPLICATION_ID, CreatorApplicationStatus.PENDING, CreatorApplicationStatus.APPROVED, ADMIN_ID);
        assertThat(userUpdate.getValue().getSqlSegment()).contains("id", "role", "status");
        assertThat(userUpdate.getValue().getSqlSet()).contains("role");
        assertThat(userUpdate.getValue().getParamNameValuePairs().values())
                .contains(APPLICANT_ID, UserRole.USER, UserRole.CREATOR, 1);
    }

    @Test
    void promotionFailureRollsBackTheApplicationUpdate() {
        beginReview();
        when(applications.update(isNull(), any())).thenReturn(1);
        when(users.update(isNull(), any())).thenReturn(0);

        assertThatThrownBy(() -> service.review(new CreatorReviewDTO(
                APPLICATION_ID, CreatorApplicationStatus.APPROVED, null)))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("审批已取消");

        InOrder order = inOrder(applications, users, transactions);
        order.verify(applications).update(isNull(), any());
        order.verify(users).update(isNull(), any());
        order.verify(transactions).rollback(transaction);
        verify(transactions, never()).commit(any());
    }

    @Test
    void rejectionSavesAReasonAndLeavesTheRoleAlone() {
        beginReview();
        when(applications.update(isNull(), any())).thenReturn(1);

        service.review(new CreatorReviewDTO(APPLICATION_ID, CreatorApplicationStatus.REJECTED, "  补充作品  "));

        verify(applications).update(isNull(), applicationUpdate.capture());
        assertThat(applicationUpdate.getValue().getSqlSet()).contains("review_remark");
        assertThat(applicationUpdate.getValue().getParamNameValuePairs().values())
                .contains(CreatorApplicationStatus.REJECTED, "补充作品", ADMIN_ID);
        verify(users, never()).update(isNull(), any());
        verify(transactions).commit(transaction);
    }

    @Test
    void rejectionRequiresAReasonBeforeAnyDataAccess() {
        signIn(ADMIN_ID, UserRole.ADMIN);
        when(transactions.getTransaction(any())).thenReturn(transaction);

        assertThatIllegalArgumentException()
                .isThrownBy(() -> service.review(new CreatorReviewDTO(
                        APPLICATION_ID, CreatorApplicationStatus.REJECTED, "  ")))
                .withMessageContaining("原因");

        verifyNoInteractions(applications, users);
        verify(transactions).rollback(transaction);
    }

    @Test
    void alreadyReviewedApplicationDoesNotPromoteTheUser() {
        beginReview();

        assertThatThrownBy(() -> service.review(new CreatorReviewDTO(
                APPLICATION_ID, CreatorApplicationStatus.APPROVED, null)))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("已处理");

        verify(users, never()).update(isNull(), any());
        verify(transactions).rollback(transaction);
    }

    @Test
    void pendingDecisionIsRejectedBeforeAnyDataAccess() {
        signIn(ADMIN_ID, UserRole.ADMIN);
        when(transactions.getTransaction(any())).thenReturn(transaction);

        assertThatIllegalArgumentException()
                .isThrownBy(() -> service.review(new CreatorReviewDTO(
                        APPLICATION_ID, CreatorApplicationStatus.PENDING, null)))
                .withMessageContaining("APPROVED");

        verifyNoInteractions(applications, users);
        verify(transactions).rollback(transaction);
    }

    @Test
    void missingApplicationFailsReviewAndRollsBack() {
        signIn(ADMIN_ID, UserRole.ADMIN);
        when(transactions.getTransaction(any())).thenReturn(transaction);
        when(applications.selectById(APPLICATION_ID)).thenReturn(null);

        assertThatThrownBy(() -> service.review(new CreatorReviewDTO(
                APPLICATION_ID, CreatorApplicationStatus.APPROVED, null)))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("不存在");

        verifyNoInteractions(users);
        verify(applications, never()).update(isNull(), any());
        verify(transactions).rollback(transaction);
    }

    @Test
    void alreadyApprovedApplicationFailsWithProcessedMessageBeforeLocking() {
        signIn(ADMIN_ID, UserRole.ADMIN);
        when(transactions.getTransaction(any())).thenReturn(transaction);
        CreatorApplication approved = application();
        approved.setStatus(CreatorApplicationStatus.APPROVED);
        when(applications.selectById(APPLICATION_ID)).thenReturn(approved);

        assertThatThrownBy(() -> service.review(new CreatorReviewDTO(
                APPLICATION_ID, CreatorApplicationStatus.APPROVED, null)))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("已处理");

        verifyNoInteractions(users);
        verify(applications, never()).update(isNull(), any());
        verify(transactions).rollback(transaction);
    }

    @Test
    void databaseErrorDuringPromotionRollsBackTheApplicationUpdate() {
        beginReview();
        when(applications.update(isNull(), any())).thenReturn(1);
        when(users.update(isNull(), any())).thenThrow(new DataAccessResourceFailureException("db write failed"));

        assertThatThrownBy(() -> service.review(new CreatorReviewDTO(
                APPLICATION_ID, CreatorApplicationStatus.APPROVED, null)))
                .isInstanceOf(DataAccessResourceFailureException.class);

        InOrder order = inOrder(applications, users, transactions);
        order.verify(applications).update(isNull(), any());
        order.verify(users).update(isNull(), any());
        order.verify(transactions).rollback(transaction);
        verify(transactions, never()).commit(any());
    }

    @Test
    void statusReturnsNullWhenUserNeverApplied() {
        signIn(APPLICANT_ID, UserRole.USER);
        when(applications.selectOne(any())).thenReturn(null);

        assertThat(service.status()).isNull();
    }

    @Test
    void rejectedUserCanSubmitANewApplication() {
        signIn(APPLICANT_ID, UserRole.USER);
        when(transactions.getTransaction(any())).thenReturn(transaction);
        when(users.selectForSessionUpdate(APPLICANT_ID)).thenReturn(activeApplicant(UserRole.USER));
        when(applications.exists(any())).thenReturn(false);
        when(applications.insert(any(CreatorApplication.class))).thenAnswer(invocation -> {
            CreatorApplication submitted = invocation.getArgument(0);
            assertThat(submitted.getUserId()).isEqualTo(APPLICANT_ID);
            assertThat(submitted.getStatus()).isEqualTo(CreatorApplicationStatus.PENDING);
            submitted.setId(APPLICATION_ID + 1);
            return 1;
        });
        CreatorApplication resubmitted = application();
        resubmitted.setId(APPLICATION_ID + 1);
        when(applications.selectById(APPLICATION_ID + 1)).thenReturn(resubmitted);

        var result = service.apply(new CreatorApplyDTO("独立音乐人", "更新作品集", "https://example.com/v2"));

        assertThat(result.getId()).isEqualTo(APPLICATION_ID + 1);
        assertThat(result.getStatus()).isEqualTo(CreatorApplicationStatus.PENDING);
        verify(transactions).commit(transaction);
    }

    @Test
    void pendingApplicationIsBlockedAfterLockingTheApplicant() {
        signIn(APPLICANT_ID, UserRole.USER);
        when(transactions.getTransaction(any())).thenReturn(transaction);
        when(users.selectForSessionUpdate(APPLICANT_ID)).thenReturn(activeApplicant(UserRole.USER));
        when(applications.exists(any())).thenReturn(true);

        assertThatThrownBy(() -> service.apply(new CreatorApplyDTO("独立音乐人", null, null)))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("待审核");

        InOrder order = inOrder(users, applications);
        order.verify(users).selectForSessionUpdate(APPLICANT_ID);
        order.verify(applications).exists(any());
        verify(applications, never()).insert(any(CreatorApplication.class));
    }

    @Test
    void ordinaryUserSubmitsAPendingApplication() {
        signIn(APPLICANT_ID, UserRole.USER);
        when(transactions.getTransaction(any())).thenReturn(transaction);
        when(users.selectForSessionUpdate(APPLICANT_ID)).thenReturn(activeApplicant(UserRole.USER));
        when(applications.insert(any(CreatorApplication.class))).thenAnswer(invocation -> {
            CreatorApplication submitted = invocation.getArgument(0);
            assertThat(submitted.getUserId()).isEqualTo(APPLICANT_ID);
            assertThat(submitted.getArtistName()).isEqualTo("独立音乐人");
            assertThat(submitted.getStatus()).isEqualTo(CreatorApplicationStatus.PENDING);
            submitted.setId(APPLICATION_ID);
            return 1;
        });
        when(applications.selectById(APPLICATION_ID)).thenReturn(application());

        var submitted = service.apply(new CreatorApplyDTO("  独立音乐人  ", null, null));

        assertThat(submitted.getId()).isEqualTo(APPLICATION_ID);
        assertThat(submitted.getStatus()).isEqualTo(CreatorApplicationStatus.PENDING);
        verify(transactions).commit(transaction);
    }

    @Test
    void unicodeWhitespaceArtistNameIsRejectedBeforeWriting() {
        signIn(APPLICANT_ID, UserRole.USER);
        when(transactions.getTransaction(any())).thenReturn(transaction);

        assertThatIllegalArgumentException()
                .isThrownBy(() -> service.apply(new CreatorApplyDTO("\u3000", null, null)))
                .withMessageContaining("艺名");

        verifyNoInteractions(applications, users);
    }

    @ParameterizedTest
    @EnumSource(value = UserRole.class, names = {"CREATOR", "ADMIN"})
    void creatorAndAdminCannotApplyAgain(UserRole role) {
        signIn(APPLICANT_ID, role);
        when(transactions.getTransaction(any())).thenReturn(transaction);
        when(users.selectForSessionUpdate(APPLICANT_ID)).thenReturn(activeApplicant(role));

        assertThatThrownBy(() -> service.apply(new CreatorApplyDTO("独立音乐人", null, null)))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("已拥有创作者权限");

        verifyNoInteractions(applications);
    }

    @Test
    void statusFiltersByAuthenticatedUserAndReturnsTheLatestReason() {
        signIn(APPLICANT_ID, UserRole.USER);
        CreatorApplication rejected = application();
        rejected.setStatus(CreatorApplicationStatus.REJECTED);
        rejected.setReviewRemark("作品集不完整");
        when(applications.selectOne(any())).thenReturn(rejected);

        var status = service.status();

        assertThat(status.getStatus()).isEqualTo(CreatorApplicationStatus.REJECTED);
        assertThat(status.getReviewRemark()).isEqualTo("作品集不完整");
        verify(applications).selectOne(statusQuery.capture());
        assertThat(statusQuery.getValue().getCustomSqlSegment())
                .contains("user_id", "ORDER BY created_at DESC", "id DESC", "LIMIT 1");
        assertThat(statusQuery.getValue().getParamNameValuePairs().values()).containsExactly(APPLICANT_ID);
    }

    @Test
    void listApplicationsFiltersPaginatesAndEnrichesApplicantInfo() {
        CreatorApplication app = application();
        app.setArtistName("独立歌手");
        app.setBio("热爱民谣");
        User applicant = activeApplicant(UserRole.USER);
        applicant.setUsername("alice");
        applicant.setNickname("Alice");
        applicant.setAvatar("https://cdn/avatar.jpg");

        when(applications.selectCount(any())).thenReturn(1L);
        when(applications.selectList(any())).thenReturn(List.of(app));
        when(users.selectBatchIds(List.of(APPLICANT_ID))).thenReturn(List.of(applicant));

        var page = service.listApplications(CreatorApplicationStatus.PENDING, 1, 10);

        assertThat(page.getTotal()).isEqualTo(1L);
        assertThat(page.getItems()).hasSize(1);
        var item = page.getItems().get(0);
        assertThat(item.getArtistName()).isEqualTo("独立歌手");
        assertThat(item.getUsername()).isEqualTo("alice");
        assertThat(item.getNickname()).isEqualTo("Alice");
        assertThat(item.getAvatar()).isEqualTo("https://cdn/avatar.jpg");

        verify(applications).selectList(statusQuery.capture());
        assertThat(statusQuery.getValue().getCustomSqlSegment())
                .contains("status", "ORDER BY created_at ASC", "LIMIT 0, 10");
        assertThat(statusQuery.getValue().getParamNameValuePairs().values())
                .containsExactly(CreatorApplicationStatus.PENDING);
    }

    private void beginReview() {
        signIn(ADMIN_ID, UserRole.ADMIN);
        when(transactions.getTransaction(any())).thenReturn(transaction);
        when(applications.selectById(APPLICATION_ID)).thenReturn(application());
        when(users.selectForSessionUpdate(APPLICANT_ID)).thenReturn(activeApplicant(UserRole.USER));
    }

    private static void signIn(long id, UserRole role) {
        SecurityContextHolder.getContext().setAuthentication(UsernamePasswordAuthenticationToken.authenticated(
                id, null, List.of(new SimpleGrantedAuthority("ROLE_" + role.name()))));
    }

    private static CreatorApplication application() {
        CreatorApplication result = new CreatorApplication();
        result.setId(APPLICATION_ID);
        result.setUserId(APPLICANT_ID);
        result.setStatus(CreatorApplicationStatus.PENDING);
        return result;
    }

    private static User activeApplicant(UserRole role) {
        User result = new User();
        result.setId(APPLICANT_ID);
        result.setRole(role);
        result.setStatus(1);
        return result;
    }

    @TestConfiguration(proxyBeanMethods = false)
    @EnableTransactionManagement
    static class TransactionConfiguration {
    }
}
