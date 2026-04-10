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
package cn.lightr.ai.agent.tool;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Abstract base tool (JManus-aligned)
 * Base implementation of ToolCallBiFunctionDef
 *
 * @param <I> Input type
 * @author Lightr
 */
public abstract class AbstractBaseTool<I> implements ToolCallBiFunctionDef<I> {

    protected final Logger log = LoggerFactory.getLogger(getClass());

    /**
     * Current plan ID
     */
    protected String currentPlanId;

    /**
     * Root plan ID
     */
    protected String rootPlanId;

    /**
     * Service group (default: "default")
     */
    protected String serviceGroup = "default";

    /**
     * Tool name
     */
    protected final String name;

    /**
     * Tool description
     */
    protected final String description;

    /**
     * Input type
     */
    protected final Class<I> inputType;

    /**
     * Constructor with required fields
     *
     * @param name Tool name
     * @param description Tool description
     * @param inputType Input type class
     */
    protected AbstractBaseTool(String name, String description, Class<I> inputType) {
        this.name = name;
        this.description = description;
        this.inputType = inputType;
    }

    @Override
    public String getServiceGroup() {
        return serviceGroup;
    }

    /**
     * Set service group
     *
     * @param serviceGroup Service group
     */
    public void setServiceGroup(String serviceGroup) {
        this.serviceGroup = serviceGroup;
    }

    @Override
    public String getName() {
        return name;
    }

    @Override
    public String getDescription() {
        return description;
    }

    @Override
    public Class<I> getInputType() {
        return inputType;
    }

    @Override
    public void setCurrentPlanId(String planId) {
        this.currentPlanId = planId;
    }

    @Override
    public void setRootPlanId(String rootPlanId) {
        this.rootPlanId = rootPlanId;
    }

    @Override
    public ToolExecuteResult apply(I input, ToolContext context) {
        return run(input);
    }

    /**
     * Execute the tool with given input
     * Subclasses should implement this method
     *
     * @param input Tool input
     * @return Execution result
     */
    public abstract ToolExecuteResult run(I input);

    @Override
    public ToolStateInfo getCurrentToolStateStringWithErrorHandler() {
        try {
            return getCurrentToolStateString();
        } catch (Exception e) {
            log.error("Error getting tool state: {}", e.getMessage(), e);
            return ToolStateInfo.error(name, serviceGroup, e.getMessage());
        }
    }

    /**
     * Get current tool state
     * Subclasses should implement this method
     *
     * @return Tool state info
     */
    public abstract ToolStateInfo getCurrentToolStateString();

    @Override
    public void cleanup(String planId) {
        // Default: no cleanup
        log.debug("Cleanup called for tool {} with planId {}", name, planId);
    }
}