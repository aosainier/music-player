package com.example.firstspringboot.service;

import com.example.firstspringboot.vo.PlaylistDetailVO;
import com.example.firstspringboot.vo.PlaylistVO;
import java.util.List;

/** 系统歌单查询和歌曲列表组装。 */
public interface PlaylistService {
    List<PlaylistVO> list();
    PlaylistDetailVO detail(Long id);
}
