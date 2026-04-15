package cn.lightr.ai.agent.recorder.entity;

import lombok.Data;

import java.util.ArrayList;
import java.util.List;

/**
 * 代理执行记录
 * 记录有关代理执行进程的详细信息
 *
* 数据结构:
* 1.基本信息-agentId、agentName、agentDescription、agentRequest
* 2。执行配置-maxSteps、currentStep、status
* 3。执行过程-thinkActSteps (ThinkActRecord列表)
* 4。执行结果-Result，errorMessage，startTime，endTime
 *
 * @author Lightr
 */
@Data
public class AgentExecutionRecord {

    /**
     * Unique identifier for this record
     */
    private String recordId;

    /**
     * Agent ID
     */
    private String agentId;

    /**
     * Agent name
     */
    private String agentName;

    /**
     * Agent description
     */
    private String agentDescription;

    /**
     * Agent request (the task/prompt)
     */
    private String agentRequest;

    /**
     * Maximum allowed execution steps
     */
    private int maxSteps;

    /**
     * Current execution step number
     */
    private int currentStep;

    /**
     * Execution status
     */
    private ExecutionStatus status;

    /**
     * Execution start time (milliseconds)
     */
    private Long startTime;

    /**
     * Execution end time (milliseconds)
     */
    private Long endTime;

    /**
     * List of ThinkActRecord for detailed execution process
     */
    private List<ThinkActRecord> thinkActSteps;

    /**
     * Final execution result
     */
    private String result;

    /**
     * Error message if any
     */
    private String errorMessage;

    /**
     * Model name used
     */
    private String modelName;

    /**
     * Total input tokens
     */
    private Integer totalInputTokens;

    /**
     * Total output tokens
     */
    private Integer totalOutputTokens;

    /**
     * Default constructor
     */
    public AgentExecutionRecord() {
        this.thinkActSteps = new ArrayList<>();
        this.status = ExecutionStatus.IDLE;
        this.currentStep = 0;
    }

    /**
     * Constructor with agent info
     *
     * @param agentId Agent ID
     * @param agentName Agent name
     * @param agentDescription Agent description
     */
    public AgentExecutionRecord(String agentId, String agentName, String agentDescription) {
        this.recordId = generateRecordId();
        this.agentId = agentId;
        this.agentName = agentName;
        this.agentDescription = agentDescription;
        this.startTime = System.currentTimeMillis();
        this.thinkActSteps = new ArrayList<>();
        this.status = ExecutionStatus.IDLE;
        this.currentStep = 0;
    }

    /**
     * Generate unique record ID
     *
     * @return Unique ID
     */
    private String generateRecordId() {
        return "agent-" + System.currentTimeMillis() + "-" + (int)(Math.random() * 10000);
    }

    /**
     * Start execution
     *
     * @param agentRequest The task request
     * @param maxSteps Maximum steps
     */
    public void startExecution(String agentRequest, int maxSteps) {
        this.agentRequest = agentRequest;
        this.maxSteps = maxSteps;
        this.startTime = System.currentTimeMillis();
        this.status = ExecutionStatus.RUNNING;
        this.currentStep = 0;
    }

    /**
     * Add a ThinkActRecord
     *
     * @param record ThinkActRecord to add
     */
    public void addThinkActStep(ThinkActRecord record) {
        if (this.thinkActSteps == null) {
            this.thinkActSteps = new ArrayList<>();
        }
        this.thinkActSteps.add(record);
        this.currentStep = thinkActSteps.size();
    }

    /**
     * Update current step number
     *
     * @param stepNumber Current step number
     */
    public void updateCurrentStep(int stepNumber) {
        this.currentStep = stepNumber;
    }

    /**
     * Complete execution successfully
     *
     * @param result Final result
     */
    public void completeExecution(String result) {
        this.endTime = System.currentTimeMillis();
        this.result = result;
        this.status = ExecutionStatus.FINISHED;
        calculateTotalTokens();
    }

    /**
     * Complete execution with error
     *
     * @param errorMessage Error message
     * @param partialResult Partial result if any
     */
    public void completeExecutionWithError(String errorMessage, String partialResult) {
        this.endTime = System.currentTimeMillis();
        this.errorMessage = errorMessage;
        this.result = partialResult;
        this.status = ExecutionStatus.FINISHED;
        calculateTotalTokens();
    }

    /**
     * Calculate total tokens from all ThinkAct steps
     */
    private void calculateTotalTokens() {
        if (thinkActSteps != null && !thinkActSteps.isEmpty()) {
            int inputTotal = 0;
            int outputTotal = 0;
            for (ThinkActRecord step : thinkActSteps) {
                if (step.getInputTokenCount() != null) {
                    inputTotal += step.getInputTokenCount();
                }
                if (step.getOutputTokenCount() != null) {
                    outputTotal += step.getOutputTokenCount();
                }
            }
            this.totalInputTokens = inputTotal;
            this.totalOutputTokens = outputTotal;
        }
    }

    /**
     * Get execution duration in milliseconds
     *
     * @return Duration or null if not complete
     */
    public Long getDuration() {
        if (startTime != null && endTime != null) {
            return endTime - startTime;
        }
        return null;
    }

    /**
     * Check if execution is completed
     *
     * @return true if completed
     */
    public boolean isCompleted() {
        return status == ExecutionStatus.FINISHED;
    }

    /**
     * Check if execution is running
     *
     * @return true if running
     */
    public boolean isRunning() {
        return status == ExecutionStatus.RUNNING;
    }

    /**
     * Get number of ThinkAct steps
     *
     * @return Number of steps
     */
    public int getThinkActStepCount() {
        return thinkActSteps != null ? thinkActSteps.size() : 0;
    }

    /**
     * Get the latest ThinkAct record
     *
     * @return Latest ThinkActRecord or null
     */
    public ThinkActRecord getLatestThinkActStep() {
        if (thinkActSteps != null && !thinkActSteps.isEmpty()) {
            return thinkActSteps.get(thinkActSteps.size() - 1);
        }
        return null;
    }

    /**
     * Get total token count
     *
     * @return Total tokens or null
     */
    public Integer getTotalTokenCount() {
        if (totalInputTokens != null && totalOutputTokens != null) {
            return totalInputTokens + totalOutputTokens;
        }
        return null;
    }

    @Override
    public String toString() {
        return "AgentExecutionRecord{" +
            "recordId='" + recordId + '\'' +
            ", agentName='" + agentName + '\'' +
            ", status=" + status +
            ", currentStep=" + currentStep +
            ", thinkActStepCount=" + getThinkActStepCount() +
            '}';
    }
}
