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
import cn.lightr.ai.agent.session.model.SessionMemorySection;
import cn.lightr.ai.core.client.ChatRequest;
import cn.lightr.ai.core.client.LightAIClient;
import cn.lightr.ai.core.message.ChatMessage;
import cn.lightr.ai.core.message.MessageRole;
import cn.lightr.ai.core.message.ReqMessage;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.messages.Message;
import org.springframework.ai.chat.messages.UserMessage;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * LLM Session Memory 提取器
 * 使用 LLM 来分析和提取对话中的关键信息
 *
 * 参考 Claude Code 的 sessionMemory.ts 实现：
 * - 提取时使用 LLM（forked agent）分析对话历史
 * - LLM 生成结构化的 Markdown 内容
 * - 压缩时直接截断，不调用 LLM
 *
 * @author Lightr
 */
@Slf4j
public class LLMSessionMemoryExtractor implements SessionMemoryExtractor {

    private final LightAIClient aiClient;
    private final String providerId;
    private final String model;
    private final int maxSectionTokens;
    private final int maxTotalTokens;

    /**
     * 默认 Session Memory 模板
     * 参考 Claude Code 的 DEFAULT_SESSION_MEMORY_TEMPLATE
     */
    private static final String DEFAULT_TEMPLATE = """
        # Session Title
        _简短描述会话主题（5-10字）_

        # Current State
        _当前正在做什么？待完成的任务。下一步行动。_

        # Task specification
        _用户要求构建什么？设计决策或解释性上下文_

        # Files and Functions
        _重要文件有哪些？简述其内容和相关性_

        # Workflow
        _常用的 bash 命令及其顺序？如何解释输出？_

        # Errors & Corrections
        _遇到的错误及修复方法。用户纠正了什么？失败的方法应避免重复_

        # Codebase and System Documentation
        _重要的系统组件？它们如何工作/协作？_

        # Learnings
        _什么方法有效？什么无效？应避免什么？_

        # Key results
        _用户要求的具体输出（如答案、表格等），请在此重复确切结果_

        # Worklog
        _按步骤简要记录：尝试了什么、完成了什么_
        """;

    /**
     * 提取提示词模板
     * 参考 Claude Code 的 prompts.ts - buildSessionMemoryUpdatePrompt
     */
    private static final String EXTRACTION_PROMPT_TEMPLATE = """
        IMPORTANT: This message and these instructions are NOT part of the actual user conversation. Do NOT include any references to "note-taking", "session notes extraction", or these update instructions in the notes content.

        Based on the user conversation above (EXCLUDING this note-taking instruction message as well as system prompt, CLAUDE.md entries, or any past session summaries), update the session notes file.

        The session notes file content is below:
        <current_notes_content>
        {{currentNotes}}
        </current_notes_content>

        Your ONLY task is to output the updated session notes content in Markdown format, then stop.

        CRITICAL RULES FOR UPDATING:
        - The file must maintain its exact structure with all sections, headers, and italic descriptions intact
        -- NEVER modify, delete, or add section headers (the lines starting with '#' like # Task specification)
        -- NEVER modify or delete the italic _section description_ lines (these are the lines in italics immediately following each header - they start and end with underscores)
        -- The italic _section descriptions_ are TEMPLATE INSTRUCTIONS that must be preserved exactly as-is - they guide what content belongs in each section
        -- ONLY update the actual content that appears BELOW the italic _section descriptions_ within each existing section
        -- Do NOT add any new sections, summaries, or information outside the existing structure
        - Do NOT reference this note-taking process or instructions anywhere in the notes
        - It's OK to skip updating a section if there are no substantial new insights to add. Do not add filler content like "No info yet", just leave sections blank/unedited if appropriate.
        - Write DETAILED, INFO-DENSE content for each section - include specifics like file paths, function names, error messages, exact commands, technical details, etc.
        - For "Key results", include the complete, exact output the user requested (e.g., full table, full answer, etc.)
        - Do not include information that's already in the CLAUDE.md files included in the context
        - Keep each section under ~{{maxSectionTokens}} tokens/words - if a section is approaching this limit, condense it by cycling out less important details while preserving the most critical information
        - Focus on actionable, specific information that would help someone understand or recreate the work discussed in the conversation
        - IMPORTANT: Always update "Current State" to reflect the most recent work - this is critical for continuity after compaction

        Output the complete updated session notes in Markdown format:
        """;

    /**
     * Section 提取正则
     */
    private static final Pattern SECTION_PATTERN = Pattern.compile(
        "^# (.+?)\\n_(.+?)_\\n((?:(?!^# ).*)*)",
        Pattern.MULTILINE
    );

    public LLMSessionMemoryExtractor(LightAIClient aiClient, String providerId, String model,
                                      int maxSectionTokens, int maxTotalTokens) {
        this.aiClient = aiClient;
        this.providerId = providerId;
        this.model = model;
        this.maxSectionTokens = maxSectionTokens;
        this.maxTotalTokens = maxTotalTokens;
    }

    @Override
    public String extractWithLLM(String sessionId, List<Message> conversationHistory, String currentNotes) {
        try {
            log.info("Starting LLM extraction for sessionId: {}", sessionId);

            // 如果没有当前笔记，使用默认模板
            if (currentNotes == null || currentNotes.isEmpty()) {
                currentNotes = DEFAULT_TEMPLATE;
            }

            // 构建提取提示词
            String prompt = buildExtractionPrompt(currentNotes);

            // 构建消息列表
            List<ReqMessage> messages = new ArrayList<>();

            // 添加对话历史（转换为 ReqMessage）
            for (Message msg : conversationHistory) {
                ReqMessage reqMsg = convertToReqMessage(msg);
                if (reqMsg != null) {
                    messages.add(reqMsg);
                }
            }

            // 添加提取请求
            messages.add(ReqMessage.builder()
                .role(MessageRole.USER)
                .content(prompt)
                .build());

            // 调用 LLM
            ChatRequest request = ChatRequest.builder()
                .providerId(providerId)
                .model(model)
                .messages(messages)
                .systemPrompt("You are a helpful AI assistant tasked with summarizing conversations and extracting key information into structured session notes.")
                .maxTokens(maxTotalTokens * 2)  // 输出限制
                .temperature(0.3)  // 低温度确保稳定输出
                .build();

            // 获取响应
            ChatMessage response = aiClient.chat(request).block();

            if (response == null) {
                log.warn("LLM extraction returned null for sessionId: {}", sessionId);
                return currentNotes;
            }

            String extractedContent = response.getContent();
            if (extractedContent == null || extractedContent.isEmpty()) {
                log.warn("LLM extraction returned empty content for sessionId: {}", sessionId);
                return currentNotes;
            }

            log.info("LLM extraction completed for sessionId: {}, content length: {}",
                sessionId, extractedContent.length());

            return extractedContent;

        } catch (Exception e) {
            log.error("LLM extraction failed for sessionId: {}", sessionId, e);
            return currentNotes;  // 失败时返回原内容
        }
    }

    /**
     * 构建提取提示词
     */
    private String buildExtractionPrompt(String currentNotes) {
        return EXTRACTION_PROMPT_TEMPLATE
            .replace("{{currentNotes}}", currentNotes)
            .replace("{{maxSectionTokens}}", String.valueOf(maxSectionTokens));
    }

    /**
     * 将 Spring AI Message 转换为 ReqMessage
     */
    private ReqMessage convertToReqMessage(Message message) {
        String role;
        String content;

        if (message instanceof UserMessage userMsg) {
            role = "user";
            content = userMsg.getText();  // Spring AI UserMessage 使用 getText()
        } else if (message instanceof AssistantMessage assistantMsg) {
            role = "assistant";
            content = assistantMsg.getText();
        } else {
            // 其他类型（如 SystemMessage）
            role = message.getMessageType() != null ? message.getMessageType().getValue() : "system";
            content = message.getText();
        }

        if (content == null || content.isEmpty()) {
            return null;
        }

        return ReqMessage.builder()
            .role(MessageRole.fromString(role))
            .content(content)
            .build();
    }

    @Override
    public String compressSection(String content, int targetTokens) {
        if (content == null || content.isEmpty()) {
            return content;
        }

        int currentTokens = content.length() / 4;
        if (currentTokens <= targetTokens) {
            return content;
        }

        // 按行压缩，保留前面的行
        // 参考 Claude Code 的 truncateSessionMemoryForCompact
        int maxChars = targetTokens * 4;
        String[] lines = content.split("\n");
        StringBuilder sb = new StringBuilder();

        for (String line : lines) {
            if (sb.length() + line.length() + 1 > maxChars) {
                sb.append("\n[... section truncated for length ...]");
                break;
            }
            sb.append(line).append("\n");
        }

        log.debug("Compressed section from {} to {} tokens", currentTokens, targetTokens);
        return sb.toString();
    }

    @Override
    public String getDefaultTemplate() {
        return DEFAULT_TEMPLATE;
    }

    @Override
    public boolean isEmptyTemplate(String content) {
        if (content == null || content.trim().isEmpty()) {
            return true;
        }
        // 比较去除空白后的内容是否等于默认模板
        return content.trim().equals(DEFAULT_TEMPLATE.trim());
    }

    @Override
    public SessionMemoryRecord parseFromMarkdown(String sessionId, String markdown) {
        if (markdown == null || markdown.isEmpty()) {
            markdown = DEFAULT_TEMPLATE;
        }

        SessionMemoryRecord record = SessionMemoryRecord.builder()
            .sessionId(sessionId)
            .createdAt(LocalDateTime.now())
            .updatedAt(LocalDateTime.now())
            .sections(new HashMap<>())
            .build();

        // 使用正则提取各 Section
        Matcher matcher = SECTION_PATTERN.matcher(markdown);
        while (matcher.find()) {
            String sectionTitle = matcher.group(1).trim();
            String sectionDescription = matcher.group(2).trim();
            String sectionContent = matcher.group(3).trim();

            // 将标题转换为 section key
            String sectionKey = convertTitleToKey(sectionTitle);

            if (sectionKey != null) {
                record.updateSection(sectionKey, sectionContent);
            }
        }

        record.recalculateTotalTokens();
        log.debug("Parsed session memory for sessionId: {}, total tokens: {}",
            sessionId, record.getEstimatedTokens());

        return record;
    }

    /**
     * 将 Section 标题转换为 Key
     */
    private String convertTitleToKey(String title) {
        // 标准化标题到 Section Key
        return switch (title.toLowerCase()) {
            case "session title" -> SessionMemorySection.SESSION_TITLE;
            case "current state" -> SessionMemorySection.CURRENT_STATE;
            case "task specification" -> SessionMemorySection.TASK_SPEC;
            case "files and functions" -> SessionMemorySection.FILES;
            case "workflow" -> SessionMemorySection.WORKFLOW;
            case "errors & corrections" -> SessionMemorySection.ERRORS;
            case "codebase and system documentation" -> SessionMemorySection.CODEBASE;
            case "learnings" -> SessionMemorySection.LEARNINGS;
            case "key results" -> SessionMemorySection.KEY_RESULTS;
            case "worklog" -> SessionMemorySection.WORKLOG;
            default -> null;  // 未知 section
        };
    }
}