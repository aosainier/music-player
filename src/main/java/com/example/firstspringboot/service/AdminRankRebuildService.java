package com.example.firstspringboot.service;

import com.example.firstspringboot.vo.AdminRankRebuildVO;
import java.time.LocalDate;

public interface AdminRankRebuildService {

    AdminRankRebuildVO getStatus(LocalDate day);

    AdminRankRebuildVO rebuild(LocalDate day);
}
