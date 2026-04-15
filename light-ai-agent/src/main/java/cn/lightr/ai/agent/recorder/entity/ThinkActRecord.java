package cn.lightr.ai.agent.recorder.entity;

import lombok.Data;

import java.util.ArrayList;
import java.util.List;

/**
* 思考-行动记录
* 在单个执行步骤中记录代理的思维和行动过程
*
* 数据结构：
* 1.基本信息-thinkActId，stepNumber，roundNumber
* 2。思考阶段-thinkInput，thinkOutput，thinkStartTime，thinkEndTime
* 3。Act阶段-actionneed、actToolInfoList、actionResult
* 4。令牌统计信息-inputTokenCount，outputTokenCount
*
 * @author Lightr
 */
@Data
public class ThinkActRecord {

    /**
     * Unique identifier
     */
    private String thinkActId;

    /**
     * Step number (which agent step this belongs to)
     */
    private int stepNumber;

    /**
     * Round number within the step
     */
    private int roundNumber;

    /**
     * Think start time (milliseconds)
     */
    private Long thinkStartTime;

    /**
     * Think end time (milliseconds)
     */
    private Long thinkEndTime;

    /**
     * Act start time (milliseconds)
     */
    private Long actStartTime;

    /**
     * Act end time (milliseconds)
     */
    private Long actEndTime;

    /**
     * LLM thinking input (prompt sent to LLM)
     */
    private String thinkInput;

    /**
     * LLM thinking output (response from LLM)
     */
    private String thinkOutput;

    /**
     * Whether action was needed after thinking
     */
    private boolean actionNeeded;

    /**
     * List of tool calls from this think-act cycle
     */
    private List<ActToolInfo> actToolInfoList;

    /**
     * Combined action result summary
     */
    private String actionResult;

    /**
     * Execution status
     */
    private ExecutionStatus status;

    /**
     * Error message if any
     */
    private String errorMessage;

    /**
     * Input token count (total tokens sent to LLM)
     */
    private Integer inputTokenCount;

    /**
     * Output token count (total tokens in LLM response)
     */
    private Integer outputTokenCount;

    /**
     * Model name used for this think-act cycle
     */
    private String modelName;

    /**
     * Default constructor
     */
    public ThinkActRecord() {
        this.actToolInfoList = new ArrayList<>();
        this.status = ExecutionStatus.IDLE;
    }

    /**
     * Constructor with thinkActId
     *
     * @param thinkActId Unique identifier
     */
    public ThinkActRecord(String thinkActId) {
        this.thinkActId = thinkActId;
        this.thinkStartTime = System.currentTimeMillis();
        this.actToolInfoList = new ArrayList<>();
        this.status = ExecutionStatus.RUNNING;
    }

    /**
     * Constructor with step number and round number
     *
     * @param thinkActId Unique identifier
     * @param stepNumber Step number
     * @param roundNumber Round number
     */
    public ThinkActRecord(String thinkActId, int stepNumber, int roundNumber) {
        this.thinkActId = thinkActId;
        this.stepNumber = stepNumber;
        this.roundNumber = roundNumber;
        this.thinkStartTime = System.currentTimeMillis();
        this.actToolInfoList = new ArrayList<>();
        this.status = ExecutionStatus.RUNNING;
    }

    /**
     * Record the start of thinking phase
     *
     * @param thinkInput The input prompt
     */
    public void startThinking(String thinkInput) {
        this.thinkStartTime = System.currentTimeMillis();
        this.thinkInput = thinkInput;
        this.status = ExecutionStatus.RUNNING;
    }

    /**
     * Record the end of thinking phase
     *
     * @param thinkOutput The LLM response
     * @param hasToolCalls Whether tool calls were requested
     */
    public void finishThinking(String thinkOutput, boolean hasToolCalls) {
        this.thinkEndTime = System.currentTimeMillis();
        this.thinkOutput = thinkOutput;
        this.actionNeeded = hasToolCalls;
    }

    /**
     * Record the start of action phase
     */
    public void startAction() {
        this.actStartTime = System.currentTimeMillis();
    }

    /**
     * Record the end of action phase
     *
     * @param actionResult The combined action result
     * @param status Execution status
     */
    public void finishAction(String actionResult, ExecutionStatus status) {
        this.actEndTime = System.currentTimeMillis();
        this.actionResult = actionResult;
        this.status = status;
    }

    /**
     * Add a tool call to the list
     *
     * @param toolInfo Tool call information
     */
    public void addToolCall(ActToolInfo toolInfo) {
        if (this.actToolInfoList == null) {
            this.actToolInfoList = new ArrayList<>();
        }
        this.actToolInfoList.add(toolInfo);
    }

    /**
     * Record error information
     *
     * @param errorMessage Error message
     */
    public void recordError(String errorMessage) {
        this.errorMessage = errorMessage;
        this.status = ExecutionStatus.FINISHED;
    }

    /**
     * Get total token count
     *
     * @return Total tokens or null if not set
     */
    public Integer getTotalTokenCount() {
        if (inputTokenCount != null && outputTokenCount != null) {
            return inputTokenCount + outputTokenCount;
        }
        return null;
    }

    /**
     * Get think duration in milliseconds
     *
     * @return Duration or null if times not set
     */
    public Long getThinkDuration() {
        if (thinkStartTime != null && thinkEndTime != null) {
            return thinkEndTime - thinkStartTime;
        }
        return null;
    }

    /**
     * Get act duration in milliseconds
     *
     * @return Duration or null if times not set
     */
    public Long getActDuration() {
        if (actStartTime != null && actEndTime != null) {
            return actEndTime - actStartTime;
        }
        return null;
    }

    /**
     * Get total duration (think + act) in milliseconds
     *
     * @return Total duration or null if times not set
     */
    public Long getTotalDuration() {
        Long thinkDur = getThinkDuration();
        Long actDur = getActDuration();
        if (thinkDur != null && actDur != null) {
            return thinkDur + actDur;
        }
        return null;
    }

    /**
     * Check if this record has tool calls
     *
     * @return true if has tool calls
     */
    public boolean hasToolCalls() {
        return actToolInfoList != null && !actToolInfoList.isEmpty();
    }

    /**
     * Get number of tool calls
     *
     * @return Number of tool calls
     */
    public int getToolCallCount() {
        return actToolInfoList != null ? actToolInfoList.size() : 0;
    }

    @Override
    public String toString() {
        return "ThinkActRecord{" +
            "thinkActId='" + thinkActId + '\'' +
            ", stepNumber=" + stepNumber +
            ", roundNumber=" + roundNumber +
            ", actionNeeded=" + actionNeeded +
            ", toolCallCount=" + getToolCallCount() +
            ", status=" + status +
            '}';
    }
}
