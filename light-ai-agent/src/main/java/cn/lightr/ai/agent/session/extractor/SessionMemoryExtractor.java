package cn.lightr.ai.agent.session.extractor;

import cn.lightr.ai.agent.recorder.entity.AgentExecutionRecord;
import cn.lightr.ai.agent.recorder.entity.ThinkActRecord;
import cn.lightr.ai.agent.session.model.SessionMemoryRecord;

import java.util.List;

/**
 * Session Memory 提取器接口
 * 从执行记录中提取结构化状态信息
 *
 * @author Lightr
 */
public interface SessionMemoryExtractor {

    /**
     * 提取当前状态
     * 包含：正在做什么、下一步行动
     *
     * @param agent Agent 执行记录
     * @return Markdown 内容
     */
    String extractCurrentState(AgentExecutionRecord agent);

    /**
     * 提取文件信息
     * 包含：创建/修改/读取的文件及说明
     *
     * @param records ThinkAct 记录列表
     * @return Markdown 内容
     */
    String extractFiles(List<ThinkActRecord> records);

    /**
     * 提取错误信息
     * 包含：遇到的错误及修复方法
     *
     * @param records ThinkAct 记录列表
     * @return Markdown 内容
     */
    String extractErrors(List<ThinkActRecord> records);

    /**
     * 提取工作日志
     * 包含：按步骤的操作记录
     *
     * @param records ThinkAct 记录列表
     * @return Markdown 内容
     */
    String extractWorklog(List<ThinkActRecord> records);

    /**
     * 提取决策信息
     * 包含：关键决策和推理过程
     *
     * @param records ThinkAct 记录列表
     * @return Markdown 内容
     */
    String extractDecisions(List<ThinkActRecord> records);

    /**
     * 提取关键结果
     * 包含：重要的输出结果
     *
     * @param records ThinkAct 记录列表
     * @return Markdown 内容
     */
    String extractKeyResults(List<ThinkActRecord> records);

    /**
     * 构建完整的 Session Memory 记录
     *
     * @param sessionId Session ID
     * @param userRequest 用户请求
     * @param agent Agent 执行记录
     * @return SessionMemoryRecord
     */
    SessionMemoryRecord build(String sessionId, String userRequest, AgentExecutionRecord agent);

    /**
     * 压缩 Section 内容
     *
     * @param content 原始内容
     * @param targetTokens 目标 Token 数量
     * @return 压缩后的内容
     */
    String compressSection(String content, int targetTokens);
}