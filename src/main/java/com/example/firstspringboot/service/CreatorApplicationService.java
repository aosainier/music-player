package com.example.firstspringboot.service;

import com.example.firstspringboot.dto.CreatorApplyDTO;
import com.example.firstspringboot.dto.CreatorReviewDTO;
import com.example.firstspringboot.enums.CreatorApplicationStatus;
import com.example.firstspringboot.vo.AdminCreatorApplicationVO;
import com.example.firstspringboot.vo.CreatorApplicationVO;
import com.example.firstspringboot.vo.PageVO;

public interface CreatorApplicationService {

    CreatorApplicationVO apply(CreatorApplyDTO request);

    CreatorApplicationVO status();

    PageVO<AdminCreatorApplicationVO> listApplications(CreatorApplicationStatus status, int page, int pageSize);

    void review(CreatorReviewDTO request);
}
