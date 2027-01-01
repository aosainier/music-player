package com.example.firstspringboot.service.impl;

import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import com.example.firstspringboot.entity.Song;
import com.example.firstspringboot.entity.SongLike;
import com.example.firstspringboot.enums.SongAuditStatus;
import com.example.firstspringboot.enums.SongModerationStatus;
import com.example.firstspringboot.enums.SongPublishStatus;
import com.example.firstspringboot.exception.BusinessException;
import com.example.firstspringboot.mapper.SongLikeMapper;
import com.example.firstspringboot.mapper.SongMapper;
import org.apache.ibatis.builder.MapperBuilderAssistant;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Captor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class SongServicePublicFilterTest {

    @Mock
    private SongMapper songMapper;
    @Mock
    private SongLikeMapper songLikeMapper;
    @Captor
    private ArgumentCaptor<LambdaQueryWrapper<Song>> queryCaptor;

    private SongServiceImpl service;

    @BeforeAll
    static void initMetadata() {
        MapperBuilderAssistant assistant = new MapperBuilderAssistant(new MybatisConfiguration(), "song-filter");
        TableInfoHelper.initTableInfo(assistant, Song.class);
        TableInfoHelper.initTableInfo(assistant, SongLike.class);
    }

    @BeforeEach
    void setUp() {
        service = new SongServiceImpl();
        ReflectionTestUtils.setField(service, "songMapper", songMapper);
        ReflectionTestUtils.setField(service, "songLikeMapper", songLikeMapper);
        SecurityContextHolder.clearContext();
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void listSearchAndRankingFilterByApprovedAndOnline() {
        when(songMapper.selectList(org.mockito.ArgumentMatchers.any())).thenReturn(List.of());

        service.list();
        verify(songMapper).selectList(queryCaptor.capture());
        assertPublicFilter(queryCaptor.getValue());

        org.mockito.Mockito.reset(songMapper);
        when(songMapper.selectList(org.mockito.ArgumentMatchers.any())).thenReturn(List.of());
        service.search("夜航");
        verify(songMapper).selectList(queryCaptor.capture());
        assertPublicFilter(queryCaptor.getValue());

        org.mockito.Mockito.reset(songMapper);
        when(songMapper.selectList(org.mockito.ArgumentMatchers.any())).thenReturn(List.of());
        new SongRankServiceImpl(null, songMapper).ranking();
        verify(songMapper).selectList(queryCaptor.capture());
        assertPublicFilter(queryCaptor.getValue());
    }

    @Test
    void detailHidesUnpublishedSongFromPublicButAllowsOwnerAndAdmin() {
        Song pending = new Song();
        pending.setId(88L);
        pending.setName("未上架歌曲");
        pending.setCreatorId(42L);
        pending.setAuditStatus(SongAuditStatus.PENDING);
        pending.setPublishStatus(SongPublishStatus.OFFLINE);
        when(songMapper.selectById(88L)).thenReturn(pending);

        // 匿名访问被拒绝
        assertThatThrownBy(() -> service.detail(88L))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("不存在");

        // 其他普通用户被拒绝
        SecurityContextHolder.getContext().setAuthentication(UsernamePasswordAuthenticationToken.authenticated(
                7L, null, List.of(new SimpleGrantedAuthority("ROLE_USER"))));
        assertThatThrownBy(() -> service.detail(88L))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("不存在");

        // 创作者本人可见
        SecurityContextHolder.getContext().setAuthentication(UsernamePasswordAuthenticationToken.authenticated(
                42L, null, List.of(new SimpleGrantedAuthority("ROLE_CREATOR"))));
        assertThat(service.detail(88L).getName()).isEqualTo("未上架歌曲");

        // 管理员可见
        SecurityContextHolder.getContext().setAuthentication(UsernamePasswordAuthenticationToken.authenticated(
                1L, null, List.of(new SimpleGrantedAuthority("ROLE_ADMIN"))));
        assertThat(service.detail(88L).getName()).isEqualTo("未上架歌曲");
    }

    @Test
    void detailAndLikesHideBannedSongsFromPublic() {
        Song banned = new Song();
        banned.setId(90L);
        banned.setName("违规歌曲");
        banned.setCreatorId(42L);
        banned.setAuditStatus(SongAuditStatus.APPROVED);
        banned.setPublishStatus(SongPublishStatus.ONLINE);
        banned.setModerationStatus(SongModerationStatus.BANNED);

        Song ok = new Song();
        ok.setId(91L);
        ok.setName("正常歌曲");
        ok.setAuditStatus(SongAuditStatus.APPROVED);
        ok.setPublishStatus(SongPublishStatus.ONLINE);
        ok.setModerationStatus(SongModerationStatus.NORMAL);

        when(songMapper.selectById(90L)).thenReturn(banned);
        assertThatThrownBy(() -> service.detail(90L))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("不存在");

        SecurityContextHolder.getContext().setAuthentication(UsernamePasswordAuthenticationToken.authenticated(
                7L, null, List.of(new SimpleGrantedAuthority("ROLE_USER"))));
        SongLike l1 = new SongLike();
        l1.setSongId(90L);
        SongLike l2 = new SongLike();
        l2.setSongId(91L);
        when(songLikeMapper.selectList(org.mockito.ArgumentMatchers.any())).thenReturn(List.of(l1, l2));
        when(songMapper.selectBatchIds(List.of(90L, 91L))).thenReturn(List.of(banned, ok));

        assertThat(service.myLikes()).extracting(vo -> vo.getId()).containsExactly(91L);
    }

    private static void assertPublicFilter(LambdaQueryWrapper<Song> wrapper) {
        assertThat(wrapper.getSqlSegment()).contains("audit_status").contains("publish_status").contains("moderation_status");
        assertThat(wrapper.getParamNameValuePairs().values())
                .contains(SongAuditStatus.APPROVED, SongPublishStatus.ONLINE, SongModerationStatus.NORMAL);
    }
}
