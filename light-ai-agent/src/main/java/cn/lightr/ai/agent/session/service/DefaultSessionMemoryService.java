/*
 * Copyright 2025 the original author or authors.
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *      https://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */
package cn.lightr.ai.agent.session.service;

import cn.lightr.ai.agent.session.config.SessionMemoryProperties;
import cn.lightr.ai.agent.session.extractor.SessionMemoryExtractor;
import cn.lightr.ai.agent.session.model.SessionMemoryRecord;
import cn.lightr.ai.agent.session.model.SessionMemorySection;
import cn.lightr.ai.agent.session.storage.SessionMemoryStorage;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.chat.messages.Message;
import reactor.core.publisher.Mono;
import reactor.core.scheduler.Schedulers;

import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Session Memory 服务默认实现
 *
 * 参考 Claude Code 的 sessionMemory.ts 设计：
 * - 提取时：使用 LLM 分析对话历史（异步后台）
 * - 压缩时：直接使用已提取内容（不调用 LLM）
 *
 * 关键特性：
 * - 异步提取不阻塞主流程
 * - Token 阈值触发提取
 * - 安全提取点（最后一步无工具调用时）
 *
 * @author Lightr
 */
@Slf4j
public class DefaultSessionMemoryService implements SessionMemoryService {

    private final SessionMemoryStorage storage;
    private final SessionMemoryExtractor extractor;
    private final SessionMemoryProperties properties;
    private final ExecutorService extractionExecutor;

    // 计数器
    private final AtomicInteger tokenCounter = new AtomicInteger(0);
    private final AtomicInteger toolCallCounter = new AtomicInteger(0);
    private final AtomicInteger stepCounter = new AtomicInteger(0);

    // 最后提取的上下文大小
    private volatile int lastExtractionTokenCount = 0;

    // 是否已初始化
    private volatile boolean initialized = false;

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
            // 创建初始记录
            String template = extractor.getDefaultTemplate();

            SessionMemoryRecord record = SessionMemoryRecord.builder()
                .sessionId(sessionId)
                .userRequest(userRequest)
                .rawMarkdown(template)
                .createdAt(LocalDateTime.now())
                .updatedAt(LocalDateTime.now())
                .sections(new HashMap<>())
                .estimatedTokens(0)
                .build();

            // 添加初始 Section
            record.updateSection(SessionMemorySection.CURRENT_STATE, "任务初始化: " + userRequest);
            record.updateSection(SessionMemorySection.TASK_SPEC, userRequest);
            record.updateSection(SessionMemorySection.WORKLOG, "1. 任务开始\n");

            return record;
        })
        .flatMap(record -> storage.save(sessionId, record).thenReturn(record))
        .doOnSuccess(record -> {
            // 重置计数器
            tokenCounter.set(0);
            toolCallCounter.set(0);
            stepCounter.set(0);
            lastExtractionTokenCount = 0;
            initialized = true;

            log.info("Initialized session memory for sessionId: {}", sessionId);
        })
        .subscribeOn(Schedulers.boundedElastic());
    }

    @Override
    public void triggerExtractionAsync(String sessionId, java.util.List<Message> conversationHistory) {
        extractionExecutor.submit(() -> {
            try {
                // 延迟执行，等待状态稳定
                Thread.sleep(properties.getExtractionDelayMs());

                // 获取当前笔记
                String currentNotes = storage.getMarkdown(sessionId).block();

                // 使用 LLM 提取
                log.info("Starting async LLM extraction for sessionId: {}", sessionId);
                String extractedMarkdown = extractor.extractWithLLM(sessionId, conversationHistory, currentNotes);

                if (extractedMarkdown != null && !extractedMarkdown.isEmpty()) {
                    // 保存提取结果
                    storage.saveMarkdown(sessionId, extractedMarkdown).block();

                    // 更新计数器
                    lastExtractionTokenCount = tokenCounter.get();
                    tokenCounter.set(0);
                    toolCallCounter.set(0);

                    log.info("Async LLM extraction completed for sessionId: {}", sessionId);
                }

            } catch (Exception e) {
                log.error("Async LLM extraction failed for sessionId: {}", sessionId, e);
            }
        });
    }

    @Override
    public Mono<SessionMemoryRecord> forceExtraction(String sessionId, java.util.List<Message> conversationHistory) {
        return Mono.fromCallable(() -> {
            // 获取当前笔记
            String currentNotes = storage.getMarkdown(sessionId).block();

            // 使用 LLM 提取
            log.info("Starting force LLM extraction for sessionId: {}", sessionId);
            String extractedMarkdown = extractor.extractWithLLM(sessionId, conversationHistory, currentNotes);

            return extractedMarkdown;
        })
        .flatMap(markdown -> {
            if (markdown == null || markdown.isEmpty()) {
                return storage.get(sessionId);
            }
            return storage.saveMarkdown(sessionId, markdown)
                .then(storage.get(sessionId));
        })
        .doOnSuccess(record -> {
            log.info("Force LLM extraction completed for sessionId: {}", sessionId);
        })
        .subscribeOn(Schedulers.boundedElastic());
    }

    @Override
    public Mono<SessionMemoryRecord> get(String sessionId) {
        return storage.get(sessionId);
    }

    @Override
    public Mono<String> getMarkdown(String sessionId) {
        return storage.getMarkdown(sessionId);
    }

    @Override
    public Mono<String> getCompressedSummary(String sessionId, int targetTokens) {
        // 参考 Claude Code 的 trySessionMemoryCompaction：
        // - 直接使用已提取的内容
        // - 截断超长 Section
        // - 不调用 LLM

        return storage.get(sessionId)
            .map(record -> {
                if (record == null || !record.hasContent()) {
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
            .doOnSuccess(v -> {
                tokenCounter.set(0);
                toolCallCounter.set(0);
                stepCounter.set(0);
                log.info("Cleared session memory for sessionId: {}", sessionId);
            });
    }

    @Override
    public boolean shouldTriggerExtraction(int currentTokenCount, int toolCallCount, boolean lastTurnHasToolCalls) {
        // 步数检查
        stepCounter.incrementAndGet();
        if (stepCounter.get() % properties.getExtractionIntervalSteps() != 0) {
            return false;
        }

        // Token 阈值检查（必须满足）
        int tokenGrowth = currentTokenCount - lastExtractionTokenCount;
        boolean tokenThresholdMet = tokenGrowth >= properties.getMinTokensBetweenExtraction();

        // 工具调用阈值检查
        boolean toolCallThresholdMet = toolCallCount >= properties.getMinToolCallsBetweenExtraction();

        // 参考 Claude Code 的触发条件：
        // 1. Token 和工具调用阈值都满足，或
        // 2. Token 阈值满足且最后一步无工具调用（安全提取点）
        boolean shouldExtract =
            (tokenThresholdMet && toolCallThresholdMet) ||
            (tokenThresholdMet && !lastTurnHasToolCalls);

        if (shouldExtract) {
            log.debug("Extraction triggered: tokenGrowth={}, toolCallCount={}, lastTurnHasToolCalls={}",
                tokenGrowth, toolCallCount, lastTurnHasToolCalls);
        }

        return shouldExtract;
    }

    @Override
    public Mono<Void> saveMarkdown(String sessionId, String markdown) {
        return storage.saveMarkdown(sessionId, markdown)
            .doOnSuccess(v -> log.debug("Saved markdown for sessionId: {}", sessionId));
    }

    @Override
    public SessionMemoryProperties getProperties() {
        return properties;
    }

    @Override
    public Mono<Boolean> isInitialized(String sessionId) {
        return storage.exists(sessionId);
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
}