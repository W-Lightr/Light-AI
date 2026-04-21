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
package cn.lightr.ai.agent.session.extractor;

import cn.lightr.ai.agent.session.model.SessionMemoryRecord;
import org.springframework.ai.chat.messages.Message;

import java.util.List;

/**
 * Session Memory 提取器接口
 *
 * 设计参考 Claude Code 的 sessionMemory.ts：
 * - 提取时使用 LLM 分析对话并生成结构化内容
 * - 压缩时直接使用已提取的内容，不调用 LLM
 *
 * @author Lightr
 */
public interface SessionMemoryExtractor {

    /**
     * 使用 LLM 提取会话记忆（异步后台执行）
     *
     * 参考 Claude Code 的 extractSessionMemory 函数：
     * - 调用 LLM（forked agent）分析对话
     * - LLM 使用 Edit 工具更新各 Section
     * - 不阻塞主流程
     *
     * @param sessionId Session ID
     * @param conversationHistory 对话历史
     * @param currentNotes 当前笔记内容（Markdown）
     * @return 提取后的完整 Markdown 内容
     */
    String extractWithLLM(String sessionId, List<Message> conversationHistory, String currentNotes);

    /**
     * 压缩 Section 内容
     *
     * 参考 Claude Code 的 truncateSessionMemoryForCompact：
     * - 压缩时不调用 LLM
     * - 按行截断，保留前面的内容
     * - 添加截断标记
     *
     * @param content 原始内容
     * @param targetTokens 目标 Token 数量
     * @return 压缩后的内容
     */
    String compressSection(String content, int targetTokens);

    /**
     * 获取默认模板
     *
     * @return 默认 Markdown 模板
     */
    String getDefaultTemplate();

    /**
     * 检查内容是否为空模板
     *
     * @param content Session Memory 内容
     * @return 是否为空模板
     */
    boolean isEmptyTemplate(String content);

    /**
     * 解析 Markdown 内容为 SessionMemoryRecord
     *
     * @param sessionId Session ID
     * @param markdown Markdown 内容
     * @return SessionMemoryRecord
     */
    SessionMemoryRecord parseFromMarkdown(String sessionId, String markdown);
}