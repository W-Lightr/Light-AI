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
package cn.lightr.ai.agent.service;

import lombok.extern.slf4j.Slf4j;

import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Agent interruption helper (JManus-aligned)
 * Manages task interruption signals for agents
 *
 * @author Lightr
 */
@Slf4j
public class AgentInterruptionHelper {

    /**
     * Interruption flags by root plan ID
     */
    private final ConcurrentHashMap<String, AtomicBoolean> interruptionFlags = new ConcurrentHashMap<>();

    /**
     * Request interruption for a specific plan
     *
     * @param rootPlanId Root plan ID
     */
    public void requestInterruption(String rootPlanId) {
        if (rootPlanId == null) {
            return;
        }

        AtomicBoolean flag = interruptionFlags.computeIfAbsent(rootPlanId, k -> new AtomicBoolean(false));
        flag.set(true);
        log.info("Interruption requested for rootPlanId: {}", rootPlanId);
    }

    /**
     * Check if execution should be interrupted and continue
     *
     * @param rootPlanId Root plan ID
     * @return true if should continue, false if should interrupt
     */
    public boolean checkInterruptionAndContinue(String rootPlanId) {
        if (rootPlanId == null) {
            return true;
        }

        AtomicBoolean flag = interruptionFlags.get(rootPlanId);
        boolean shouldInterrupt = flag != null && flag.get();

        if (shouldInterrupt) {
            log.info("Interruption detected for rootPlanId: {}", rootPlanId);
        }

        return !shouldInterrupt;
    }

    /**
     * Check and throw if interrupted
     *
     * @param rootPlanId Root plan ID
     * @throws InterruptedException if interrupted
     */
    public void checkAndThrowIfInterrupted(String rootPlanId) throws InterruptedException {
        if (!checkInterruptionAndContinue(rootPlanId)) {
            throw new InterruptedException("Agent execution interrupted for rootPlanId: " + rootPlanId);
        }
    }

    /**
     * Clear interruption flag
     *
     * @param rootPlanId Root plan ID
     */
    public void clearInterruption(String rootPlanId) {
        if (rootPlanId == null) {
            return;
        }

        interruptionFlags.remove(rootPlanId);
        log.debug("Interruption cleared for rootPlanId: {}", rootPlanId);
    }

    /**
     * Check if tool result indicates interruption
     *
     * @param result Tool execution result
     * @return true if result indicates interruption
     */
    public boolean isInterruptedResult(cn.lightr.ai.agent.tool.ToolExecuteResult result) {
        return result != null && result.isInterrupted();
    }

    /**
     * Get number of active interruptions
     *
     * @return Count of active interruptions
     */
    public int getActiveInterruptionCount() {
        return (int) interruptionFlags.values().stream()
            .filter(AtomicBoolean::get)
            .count();
    }
}