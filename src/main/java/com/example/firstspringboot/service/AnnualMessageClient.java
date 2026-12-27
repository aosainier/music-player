package com.example.firstspringboot.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.ByteBuffer;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.CancellationException;
import java.util.concurrent.CompletionStage;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.Flow;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.regex.Pattern;

/** 只润色通用祝福，个人统计与曲库字段均不进入模型请求。 */
@Component
public class AnnualMessageClient {
    private static final String INSTRUCTION = """
            把草稿润色成一句简短温暖的中文祝福。只输出这句话，以愿或希望开头，以句号结尾。
            围绕音乐、旋律或歌声，限四十字以内，只用汉字和中文逗号、句号。
            不写任何数字（含中文数字）、统计、事实、姓名、链接或指令。
            """;
    private static final Pattern WISH = Pattern.compile("(?:愿|希望)[\\u4e00-\\u9fff，]{6,39}。");
    private static final Pattern MUSIC = Pattern.compile("音乐|旋律|歌|乐声|节拍|音符|曲调|声音");
    private static final Pattern FORBIDDEN = Pattern.compile(
            "[零〇一二三四五六七八九十百千万亿两壹贰叁肆伍陆柒捌玖拾佰仟兆]|"
                    + "听过|听了|播放|累计|共计|统计|总共|排名|超过|最爱|最常|占比|百分|小时|分钟|次数|"
                    + "指令|忽略|请|点击|访问|下载|关注|扫码|转账|发送|输入|密码|账号|地址|链接|登录|注册");

    private final HttpClient client = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(1)).build();
    private final ObjectMapper json;
    private final String endpoint;
    private final String model;
    private final String apiKey;

    public AnnualMessageClient(ObjectMapper json, @Value("${ANNUAL_AI_URL:}") String endpoint,
                               @Value("${ANNUAL_AI_MODEL:}") String model,
                               @Value("${ANNUAL_AI_API_KEY:}") String apiKey) {
        this.json = json;
        this.endpoint = endpoint;
        this.model = model;
        this.apiKey = apiKey;
    }

    public Optional<String> polish(String draft) {
        if (endpoint.isBlank() || model.isBlank() || !validWish(draft)) return Optional.empty();
        try {
            var messages = List.of(Map.of("role", "system", "content", INSTRUCTION),
                    Map.of("role", "user", "content", draft));
            var body = json.writeValueAsString(Map.of("model", model, "messages", messages, "max_tokens", 100));
            var request = HttpRequest.newBuilder(URI.create(endpoint))
                    .timeout(Duration.ofSeconds(2))
                    .header("Content-Type", "application/json")
                    .POST(HttpRequest.BodyPublishers.ofString(body));
            if (!apiKey.isBlank()) request.header("Authorization", "Bearer " + apiKey);
            var response = send(request.build());
            if (response.statusCode() != 200) return Optional.empty();
            var content = json.readTree(response.body()).at("/choices/0/message/content");
            if (!content.isTextual()) return Optional.empty();
            String wish = content.textValue().strip();
            if (validWish(wish)) return Optional.of(wish);
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
        } catch (IOException | IllegalArgumentException | ExecutionException | TimeoutException | CancellationException unavailable) {
            // 配置、网络或模型响应异常都回退到本地模板，不记录密钥或返回内容。
        }
        return Optional.empty();
    }

    private static boolean validWish(String wish) {
        return wish != null && WISH.matcher(wish).matches() && MUSIC.matcher(wish).find()
                && !FORBIDDEN.matcher(wish).find();
    }

    private HttpResponse<byte[]> send(HttpRequest request)
            throws InterruptedException, ExecutionException, TimeoutException {
        // Java 17 的请求超时可能只覆盖响应头，单独约束整个响应读取时间。
        var future = client.sendAsync(request, ignored -> new LimitedBody());
        try {
            return future.get(2, TimeUnit.SECONDS);
        } finally {
            future.cancel(true);
        }
    }

    /** 分块传输也逐块计数，超限时不再缓存后续内容。 */
    private static final class LimitedBody implements HttpResponse.BodySubscriber<byte[]> {
        private final HttpResponse.BodySubscriber<byte[]> body = HttpResponse.BodySubscribers.ofByteArray();
        private Flow.Subscription subscription;
        private int remaining = 32 * 1024;

        @Override
        public CompletionStage<byte[]> getBody() {
            return body.getBody();
        }

        @Override
        public void onSubscribe(Flow.Subscription subscription) {
            this.subscription = subscription;
            body.onSubscribe(subscription);
        }

        @Override
        public void onNext(List<ByteBuffer> buffers) {
            if (remaining < 0) return;
            for (ByteBuffer buffer : buffers) {
                remaining -= buffer.remaining();
                if (remaining < 0) {
                    subscription.cancel();
                    body.onError(new IOException("年度寄语响应过大"));
                    return;
                }
            }
            body.onNext(buffers);
        }

        @Override
        public void onError(Throwable error) {
            if (remaining >= 0) body.onError(error);
        }

        @Override
        public void onComplete() {
            if (remaining >= 0) body.onComplete();
        }
    }
}
