package com.example.firstspringboot.service;

import com.example.firstspringboot.vo.SongVO;
import com.example.firstspringboot.vo.SongCoverVO;
import com.example.firstspringboot.vo.SongLikeVO;
import com.example.firstspringboot.vo.SongPlayUrlVO;
import java.io.IOException;
import java.util.List;

/** 歌曲查询、排行榜、喜欢和封面提取缓存。 */
public interface SongService {
    List<SongVO> list();
    List<SongVO> search(String keyword);
    SongVO detail(Long id);
    SongPlayUrlVO getPlayUrl(Long id);
    List<SongVO> ranking();
    SongCoverVO getCover(Long id) throws IOException;
    SongLikeVO getLike(Long songId);
    SongLikeVO setLiked(Long songId, boolean liked);
    List<SongVO> myLikes();
}
