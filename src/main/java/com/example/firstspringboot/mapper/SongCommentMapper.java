package com.example.firstspringboot.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.example.firstspringboot.entity.SongComment;
import com.example.firstspringboot.vo.SongCommentVO;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import java.util.List;

@Mapper
public interface SongCommentMapper extends BaseMapper<SongComment> {
    /** 可见评论与回复总数，不统计已删除正文或已删除主评论下的回复。 */
    Long countVisible(@Param("songId") Long songId);

    /** 联表查询用户信息、点赞数和回复数，最多获取 pageSize + 1 条。 */
    List<SongCommentVO> selectCommentPage(@Param("songId") Long songId,
                                          @Param("viewerId") Long viewerId,
                                          @Param("parentId") Long parentId,
                                          @Param("before") Long before,
                                          @Param("limit") int limit);
}
