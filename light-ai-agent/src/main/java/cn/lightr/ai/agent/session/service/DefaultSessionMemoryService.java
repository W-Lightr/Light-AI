package cn.lightr.ai.agent.session.service;

import cn.lightr.ai.agent.recorder.entity.AgentExecutionRecord;
import cn.lightr.ai.agent.session.config.SessionMemoryProperties;
import cn.lightr.ai.agent.session.extractor.SessionMemoryExtractor;
import cn.lightr.ai.agent.session.model.SessionMemoryRecord;
import cn.lightr.ai.agent.session.model.SessionMemorySection;
import cn.lightr.ai.agent.session.storage.SessionMemoryStorage;
import lombok.extern.slf4j.Slf4j;
import reactor.core.publisher.Mono;
import reactor.core.scheduler.Schedulers;

import java.time.LocalDateTime;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Session Memory 服务默认实现
 *
 * @author Lightr
 */
@Slf4j
public class DefaultSessionMemoryService implements SessionMemoryService {

    private final SessionMemoryStorage storage;
    private final SessionMemoryExtractor extractor;
    private final SessionMemoryProperties properties;
    private final ExecutorService extractionExecutor;

    // Token 和工具调用计数器
    private final AtomicInteger tokenCounter = new AtomicInteger(0);
    private final AtomicInteger toolCallCounter = new AtomicInteger(0);
    private final AtomicInteger stepCounter = new AtomicInteger(0);

    public DefaultSessionMemoryService(
            SessionMemoryStorage storage,
            SessionMemoryExtractor extractor,
            SessionMemoryProperties properties) {
        this.storage = storage;
        this.extractor = extractor;
        this.properties = properties;
        this.extractionExecutor = Executors.newFixedThreadPool(properties.getExtractionThreadPoolSize());
    }

    @Override
    public Mono<SessionMemoryRecord> initialize(String sessionId, String userRequest) {
        return Mono.fromCallable(() -> {
            SessionMemoryRecord record = SessionMemoryRecord.builder()
                .sessionId(sessionId)
                .userRequest(userRequest)
                .createdAt(LocalDateTime.now())
                .updatedAt(LocalDateTime.now())
                .sections(new java.util.HashMap<>())
                .estimatedTokens(0)
                .build();

            // 初始化默认 Section
            record.updateSection(SessionMemorySection.CURRENT_STATE, "任务初始化: " + userRequest);
            record.updateSection(SessionMemorySection.WORKLOG, "1. 任务开始\n");

            return record;
        })
        .flatMap(record -> storage.save(sessionId, record).thenReturn(record))
        .doOnSuccess(record -> {
            // 重置计数器
            tokenCounter.set(0);
            toolCallCounter.set(0);
            stepCounter.set(0);
            log.info("Initialized session memory for sessionId: {}", sessionId);
        })
        .subscribeOn(Schedulers.boundedElastic());
    }

    @Override
    public void triggerExtractionAsync(String sessionId, String userRequest, AgentExecutionRecord agent) {
        extractionExecutor.submit(() -> {
            try {
                // 延迟执行，等待状态稳定
                Thread.sleep(properties.getExtractionDelayMs());

                // 执行提取
                SessionMemoryRecord record = extractor.build(sessionId, userRequest, agent);

                // 压缩各 Section
                compressRecord(record);

                // 保存
                storage.save(sessionId, record).block();

                // 重置计数器
                tokenCounter.set(0);
                toolCallCounter.set(0);

                log.info("Async extraction completed for sessionId: {}, tokens: {}",
                    sessionId, record.getEstimatedTokens());

            } catch (Exception e) {
                log.error("Async extraction failed for sessionId: {}", sessionId, e);
            }
        });
    }

    @Override
    public Mono<SessionMemoryRecord> forceExtraction(String sessionId, String userRequest, AgentExecutionRecord agent) {
        return Mono.fromCallable(() -> {
            SessionMemoryRecord record = extractor.build(sessionId, userRequest, agent);
            compressRecord(record);
            return record;
        })
        .flatMap(record -> storage.save(sessionId, record).thenReturn(record))
        .doOnSuccess(record -> log.info("Force extraction completed for sessionId: {}", sessionId))
        .subscribeOn(Schedulers.boundedElastic());
    }

    @Override
    public Mono<SessionMemoryRecord> get(String sessionId) {
        return storage.get(sessionId);
    }

    @Override
    public Mono<String> getCompressedSummary(String sessionId, int targetTokens) {
        return storage.get(sessionId)
            .map(record -> {
                if (record == null) {
                    return "";
                }

                // 计算当前 Token 数
                int currentTokens = record.getEstimatedTokens();

                // 如果不需要压缩
                if (currentTokens <= targetTokens) {
                    return record.toSummaryMarkdown();
                }

                // 压缩各 Section
                for (SessionMemorySection section : record.getSections().values()) {
                    if (section.getEstimatedTokens() > properties.getMaxSectionTokens()) {
                        String compressed = extractor.compressSection(
                            section.getContent(),
                            properties.getMaxSectionTokens());
                        section.setContent(compressed);
                        section.setEstimatedTokens(section.calculateTokens());
                    }
                }

                record.recalculateTotalTokens();
                return record.toSummaryMarkdown();
            });
    }

    @Override
    public Mono<Void> clear(String sessionId) {
        return storage.clear(sessionId)
            .doOnSuccess(v -> log.info("Cleared session memory for sessionId: {}", sessionId));
    }

    @Override
    public boolean shouldTriggerExtraction(int currentTokenCount, int toolCallCount) {
        // 步数检查
        stepCounter.incrementAndGet();
        if (stepCounter.get() % properties.getExtractionIntervalSteps() != 0) {
            return false;
        }

        // Token 阈值检查
        boolean tokenThresholdMet = currentTokenCount >= properties.getMinTokensBetweenExtraction();

        // 工具调用阈值检查
        boolean toolCallThresholdMet = toolCallCount >= properties.getMinToolCallsBetweenExtraction();

        // 任一阈值满足即可触发
        return tokenThresholdMet || toolCallThresholdMet;
    }

    @Override
    public Mono<Void> updateSection(String sessionId, String sectionName, String content) {
        return storage.updateSection(sessionId, sectionName, content)
            .doOnSuccess(v -> log.debug("Updated section '{}' for sessionId: {}", sectionName, sessionId));
    }

    /**
     * 压缩 Record 中的各 Section
     */
    private void compressRecord(SessionMemoryRecord record) {
        for (SessionMemorySection section : record.getSections().values()) {
            if (section.getEstimatedTokens() > properties.getMaxSectionTokens()) {
                String compressed = extractor.compressSection(
                    section.getContent(),
                    properties.getMaxSectionTokens());
                section.setContent(compressed);
                section.setEstimatedTokens(section.calculateTokens());
            }
        }
        record.recalculateTotalTokens();

        // 如果总 Token 超限，进一步压缩
        if (record.getEstimatedTokens() > properties.getMaxTotalTokens()) {
            log.warn("Session memory exceeds max tokens: {}, compressing...",
                record.getEstimatedTokens());
            // 优先保留 CURRENT_STATE 和 ERRORS
            String currentState = record.getSections().get(SessionMemorySection.CURRENT_STATE) != null
                ? record.getSections().get(SessionMemorySection.CURRENT_STATE).getContent() : "";
            String errors = record.getSections().get(SessionMemorySection.ERRORS) != null
                ? record.getSections().get(SessionMemorySection.ERRORS).getContent() : "";

            // 清空其他 Section 或压缩
            for (String key : record.getSections().keySet()) {
                if (!key.equals(SessionMemorySection.CURRENT_STATE) &&
                    !key.equals(SessionMemorySection.ERRORS)) {
                    SessionMemorySection section = record.getSections().get(key);
                    if (section != null) {
                        String compressed = extractor.compressSection(section.getContent(), 500);
                        section.setContent(compressed);
                        section.setEstimatedTokens(section.calculateTokens());
                    }
                }
            }
            record.recalculateTotalTokens();
        }
    }

    /**
     * 增加工具调用计数
     */
    public void incrementToolCallCount(int count) {
        toolCallCounter.addAndGet(count);
    }

    /**
     * 增加 Token 计数
     */
    public void incrementTokenCount(int count) {
        tokenCounter.addAndGet(count);
    }

    /**
     * 关闭线程池
     */
    public void shutdown() {
        extractionExecutor.shutdown();
        log.info("Session memory extraction executor shutdown");
    }

    @Override
    public SessionMemoryProperties getProperties() {
        return properties;
    }
}