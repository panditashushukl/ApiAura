package com.shuklaji.apiaura.ai.graph;

import com.shuklaji.apiaura.ai.graph.node.LoadContextNode;
import com.shuklaji.apiaura.ai.graph.node.PlannerAgentNode;
import com.shuklaji.apiaura.ai.graph.node.PolicyRiskGateNode;
import com.shuklaji.apiaura.ai.graph.node.ToolExecutionNode;
import lombok.RequiredArgsConstructor;
import org.bsc.langgraph4j.CompileConfig;
import org.bsc.langgraph4j.CompiledGraph;
import org.bsc.langgraph4j.GraphStateException;
import org.bsc.langgraph4j.StateGraph;
import org.bsc.langgraph4j.action.AsyncNodeAction;
import org.bsc.langgraph4j.checkpoint.BaseCheckpointSaver;
import org.bsc.langgraph4j.langchain4j.serializer.jackson.LC4jJacksonStateSerializer;
import org.springframework.stereotype.Component;

import java.util.Map;

import static org.bsc.langgraph4j.StateGraph.END;
import static org.bsc.langgraph4j.StateGraph.START;
import static org.bsc.langgraph4j.action.AsyncEdgeAction.edge_async;
import static org.bsc.langgraph4j.action.AsyncNodeAction.node_async;

/**
 * Constructs and compiles the LangGraph4j state machine with PostgreSQL checkpointing
 * and Human-in-the-Loop interruption before mutating/live execution tools.
 */
@Component
@RequiredArgsConstructor
public class AuraGraphFactory {

    public static final String NODE_LOAD_CONTEXT = "load_context";
    public static final String NODE_PLANNER_AGENT = "planner_agent";
    public static final String NODE_POLICY_GATE = "policy_and_risk_gate";
    public static final String NODE_EXEC_LOW_TOOLS = "execute_low_risk_tools";
    public static final String NODE_AWAIT_APPROVAL = "await_human_approval";
    public static final String NODE_EXEC_APPROVED_TOOLS = "execute_approved_tools";

    private final LoadContextNode loadContextNode;
    private final PlannerAgentNode plannerAgentNode;
    private final PolicyRiskGateNode policyRiskGateNode;
    private final ToolExecutionNode toolExecutionNode;
    private final LC4jJacksonStateSerializer<AuraAgentState> stateSerializer;
    private final BaseCheckpointSaver checkpointSaver;

    private volatile CompiledGraph<AuraAgentState> compiledGraph;

    public CompiledGraph<AuraAgentState> getCompiledGraph() {
        CompiledGraph<AuraAgentState> existing = this.compiledGraph;
        if (existing != null) {
            return existing;
        }
        synchronized (this) {
            if (this.compiledGraph == null) {
                this.compiledGraph = buildAndCompile(this.checkpointSaver);
            }
            return this.compiledGraph;
        }
    }

    public CompiledGraph<AuraAgentState> buildAndCompile(BaseCheckpointSaver saver) {
        try {
            StateGraph<AuraAgentState> graph = new StateGraph<>(AuraAgentState.SCHEMA, stateSerializer)
                    .addNode(NODE_LOAD_CONTEXT, node_async(loadContextNode))
                    .addNode(NODE_PLANNER_AGENT, plannerAgentNode)
                    .addNode(NODE_POLICY_GATE, node_async(policyRiskGateNode))
                    .addNode(NODE_EXEC_LOW_TOOLS, node_async(toolExecutionNode))
                    .addNode(NODE_AWAIT_APPROVAL, AsyncNodeAction.node_async(state -> Map.of()))
                    .addNode(NODE_EXEC_APPROVED_TOOLS, node_async(toolExecutionNode))

                    .addEdge(START, NODE_LOAD_CONTEXT)
                    .addEdge(NODE_LOAD_CONTEXT, NODE_PLANNER_AGENT)

                    .addConditionalEdges(
                            NODE_PLANNER_AGENT,
                            edge_async(state -> "DONE".equals(state.gateDecision()) ? "done" : "tools"),
                            Map.of(
                                    "done", END,
                                    "tools", NODE_POLICY_GATE
                            )
                    )

                    .addConditionalEdges(
                            NODE_POLICY_GATE,
                            edge_async(state -> switch (state.gateDecision()) {
                                case "AWAIT_APPROVAL" -> "await";
                                case "DONE" -> "done";
                                default -> "low";
                            }),
                            Map.of(
                                    "low", NODE_EXEC_LOW_TOOLS,
                                    "await", NODE_AWAIT_APPROVAL,
                                    "done", END
                            )
                    )

                    .addEdge(NODE_EXEC_LOW_TOOLS, NODE_PLANNER_AGENT)
                    .addEdge(NODE_AWAIT_APPROVAL, NODE_EXEC_APPROVED_TOOLS)
                    .addEdge(NODE_EXEC_APPROVED_TOOLS, NODE_PLANNER_AGENT);

            CompileConfig config = CompileConfig.builder()
                    .checkpointSaver(saver)
                    .interruptBefore(NODE_AWAIT_APPROVAL)
                    .releaseThread(false)
                    .recursionLimit(30)
                    .build();

            return graph.compile(config);
        } catch (GraphStateException ex) {
            throw new IllegalStateException("Failed to build LangGraph4j ApiAura agent graph", ex);
        }
    }
}
