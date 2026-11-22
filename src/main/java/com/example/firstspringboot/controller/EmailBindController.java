package com.example.firstspringboot.controller;

import com.example.firstspringboot.common.Result;
import com.example.firstspringboot.dto.EmailBindRequestDTO;
import com.example.firstspringboot.dto.EmailBindConfirmDTO;
import com.example.firstspringboot.service.EmailBindService;
import com.example.firstspringboot.vo.EmailBindRequestVO;
import jakarta.annotation.Resource;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/user/email-bind")
public class EmailBindController {
    @Resource
    private EmailBindService emailBindService;

    @PostMapping("/request")
    public Result<EmailBindRequestVO> request(@RequestBody EmailBindRequestDTO body) {
        String requestId = emailBindService.request(body.getCurrentPassword(), body.getEmail());
        EmailBindRequestVO vo = new EmailBindRequestVO();
        vo.setRequestId(requestId);
        vo.setExpiresInSeconds(300);
        return Result.success(vo);
    }

    @PostMapping("/confirm")
    public Result<?> confirm(@RequestBody EmailBindConfirmDTO body) {
        emailBindService.confirm(body.getRequestId(), body.getCode());
        return Result.success();
    }
}
