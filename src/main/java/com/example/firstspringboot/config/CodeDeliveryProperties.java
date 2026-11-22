package com.example.firstspringboot.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

/**
 * 验证码投递配置。项目当前没有真实短信/邮件通道，短信、手机绑定、邮箱绑定
 * 的验证码通过日志“模拟投递”，属于开发期方案。
 *
 * <p>公开部署时必须将 {@code code-delivery.log-codes} 设为 {@code false}
 * （环境变量 {@code CODE_DELIVERY_LOGCODES=false}），否则任何能读取日志的人
 * 都可以用验证码接管任意手机号/邮箱；或接入真实投递通道后彻底移除日志输出。
 */
@Data
@Component
@ConfigurationProperties(prefix = "code-delivery")
public class CodeDeliveryProperties {

    /** 是否把验证码明文写入日志（开发模拟投递）。生产环境必须为 false。 */
    private boolean logCodes = true;
}
